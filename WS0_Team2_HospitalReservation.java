import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

/**
 * WS0 2조 - 병원예약 시스템
 * 순수 Java 표준 라이브러리만 사용
 * 키오스크 단말을 통한 병원 예약/취소/변경/접수/조회 시뮬레이션
 */
public class WS0_Team2_HospitalReservation {

    // ============================
    // 커스텀 예외 클래스
    // ============================

    /** 비즈니스 로직 예외 - 에러 코드와 메시지를 포함 */
    static class AppException extends RuntimeException {
        private final String errorCode;

        public AppException(String errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public String getErrorCode() {
            return errorCode;
        }
    }

    // ============================
    // 도메인 모델 클래스
    // ============================

    /** 환자 정보 */
    static class Patient {
        private final String id;
        private final String name;
        private final String cardNumber;

        public Patient(String id, String name, String cardNumber) {
            this.id = id;
            this.name = name;
            this.cardNumber = cardNumber;
        }

        public String getId()         { return id; }
        public String getName()       { return name; }
        public String getCardNumber() { return cardNumber; }
    }

    /** 의사 정보 */
    static class Doctor {
        private final String id;
        private final String name;
        private final String department;

        public Doctor(String id, String name, String department) {
            this.id = id;
            this.name = name;
            this.department = department;
        }

        public String getId()         { return id; }
        public String getName()       { return name; }
        public String getDepartment() { return department; }
    }

    /** 예약 가능 시간 슬롯 */
    static class TimeSlot {
        private final String id;
        private final String doctorId;
        private final LocalDate date;
        private final LocalTime startTime;
        private final LocalTime endTime;
        private final int maxCapacity;
        private int bookedCount;

        public TimeSlot(String id, String doctorId, LocalDate date,
                        LocalTime startTime, LocalTime endTime, int maxCapacity) {
            this.id = id;
            this.doctorId = doctorId;
            this.date = date;
            this.startTime = startTime;
            this.endTime = endTime;
            this.maxCapacity = maxCapacity;
            this.bookedCount = 0;
        }

        public String getId()          { return id; }
        public String getDoctorId()    { return doctorId; }
        public LocalDate getDate()     { return date; }
        public LocalTime getStartTime(){ return startTime; }
        public LocalTime getEndTime()  { return endTime; }
        public int getMaxCapacity()    { return maxCapacity; }
        public int getBookedCount()    { return bookedCount; }

        /** 예약 가능 여부 확인 */
        public boolean isAvailable() {
            return bookedCount < maxCapacity;
        }

        public void incrementBooked() { bookedCount++; }
        public void decrementBooked() { if (bookedCount > 0) bookedCount--; }

        @Override
        public String toString() {
            return String.format("%s ~ %s (잔여: %d/%d)",
                startTime.toString(), endTime.toString(),
                maxCapacity - bookedCount, maxCapacity);
        }
    }

    /** 예약 상태 열거형 */
    enum AppointmentStatus {
        CONFIRMED,    // 예약 확정
        CANCELLED,    // 취소됨
        CHECKED_IN    // 접수 완료
    }

    /** 예약 정보 */
    static class Appointment {
        private final String id;
        private final String patientId;
        private final String doctorId;
        private String slotId;
        private AppointmentStatus status;

        public Appointment(String id, String patientId, String doctorId, String slotId) {
            this.id = id;
            this.patientId = patientId;
            this.doctorId = doctorId;
            this.slotId = slotId;
            this.status = AppointmentStatus.CONFIRMED;
        }

        public String getId()         { return id; }
        public String getPatientId()  { return patientId; }
        public String getDoctorId()   { return doctorId; }
        public String getSlotId()     { return slotId; }
        public AppointmentStatus getStatus() { return status; }

        public void setSlotId(String slotId)         { this.slotId = slotId; }
        public void setStatus(AppointmentStatus s)   { this.status = s; }
    }

    /** 미납금 상태 열거형 */
    enum BillStatus {
        UNPAID,  // 미납
        PAID     // 납부 완료
    }

    /** 미납금 정보 */
    static class Bill {
        private final String id;
        private final String patientId;
        private final int amount;
        private BillStatus status;

        public Bill(String id, String patientId, int amount, BillStatus status) {
            this.id = id;
            this.patientId = patientId;
            this.amount = amount;
            this.status = status;
        }

        public String getId()       { return id; }
        public String getPatientId(){ return patientId; }
        public int getAmount()      { return amount; }
        public BillStatus getStatus(){ return status; }
    }

    /** 키오스크 단말 상태 열거형 */
    enum TerminalStatus {
        OFFLINE,  // 오프라인(꺼진 상태)
        IDLE,     // 대기 중
        IN_USE    // 사용 중
    }

    /** 키오스크 단말 정보 */
    static class KioskTerminal {
        private final String id;
        private final String name;
        private final String location;
        private TerminalStatus status;

        public KioskTerminal(String id, String name, String location, TerminalStatus status) {
            this.id = id;
            this.name = name;
            this.location = location;
            this.status = status;
        }

        public String getId()           { return id; }
        public String getName()         { return name; }
        public String getLocation()     { return location; }
        public TerminalStatus getStatus(){ return status; }
        public void setStatus(TerminalStatus s){ this.status = s; }
    }

    // ============================
    // 중앙 서버 (비즈니스 로직 + 인메모리 데이터)
    // ============================

    /** 병원 중앙 서버 - 모든 데이터와 비즈니스 로직을 관리 */
    static class HospitalServer {
        // 인메모리 데이터 저장소
        private final Map<String, Patient>      patients     = new HashMap<>();
        private final Map<String, Doctor>       doctors      = new HashMap<>();
        private final Map<String, TimeSlot>     timeSlots    = new HashMap<>();
        private final Map<String, Appointment>  appointments = new HashMap<>();
        private final Map<String, Bill>         bills        = new HashMap<>();
        private final Map<String, KioskTerminal> terminals   = new HashMap<>();

        // ID 자동 생성 카운터
        private int appointmentCounter = 0;

        // 날짜 포매터
        private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

        // ---- 데이터 등록 메서드 ----

        public void addPatient(Patient p)       { patients.put(p.getId(), p); }
        public void addDoctor(Doctor d)         { doctors.put(d.getId(), d); }
        public void addTimeSlot(TimeSlot ts)    { timeSlots.put(ts.getId(), ts); }
        public void addBill(Bill b)             { bills.put(b.getId(), b); }
        public void addTerminal(KioskTerminal t){ terminals.put(t.getId(), t); }

        // ---- 환자 인증 ----

        /**
         * 카드 번호로 환자를 인증한다.
         * @param cardNumber 카드 번호
         * @return 인증된 Patient 객체
         * @throws AppException 인증 실패 시
         */
        public Patient authenticatePatient(String cardNumber) {
            for (Patient p : patients.values()) {
                if (p.getCardNumber().equals(cardNumber)) {
                    return p;
                }
            }
            throw new AppException("AUTH_FAILED", "카드 인증에 실패했습니다. 카드를 확인해 주세요.");
        }

        // ---- 조회 메서드 ----

        /** 전체 의사 목록 반환 */
        public List<Doctor> getDoctors() {
            return new ArrayList<>(doctors.values());
        }

        /**
         * 특정 의사의 특정 날짜 가용 슬롯 조회
         * @param doctorId 의사 ID
         * @param date     조회 날짜
         * @return 예약 가능한 TimeSlot 목록
         */
        public List<TimeSlot> getAvailableSlots(String doctorId, LocalDate date) {
            List<TimeSlot> result = new ArrayList<>();
            for (TimeSlot ts : timeSlots.values()) {
                if (ts.getDoctorId().equals(doctorId)
                        && ts.getDate().equals(date)
                        && ts.isAvailable()) {
                    result.add(ts);
                }
            }
            // 시작 시간 순 정렬
            result.sort(Comparator.comparing(TimeSlot::getStartTime));
            return result;
        }

        /**
         * 환자의 예약 목록 조회 (CONFIRMED, CHECKED_IN 포함)
         * @param patientId 환자 ID
         * @return 예약 목록
         */
        public List<Appointment> queryAppointments(String patientId) {
            List<Appointment> result = new ArrayList<>();
            for (Appointment apt : appointments.values()) {
                if (apt.getPatientId().equals(patientId)
                        && apt.getStatus() != AppointmentStatus.CANCELLED) {
                    result.add(apt);
                }
            }
            return result;
        }

        // ---- 핵심 비즈니스 로직 ----

        /**
         * 예약 생성
         * 동시성 제어: synchronized 블록으로 임계 영역 보호
         * 검증 순서: 미납금 → 슬롯 가용성 → 중복 예약
         * @param patientId 환자 ID
         * @param slotId    예약할 슬롯 ID
         * @return 생성된 Appointment
         */
        public synchronized Appointment makeAppointment(String patientId, String slotId) {
            // 1. 미납금 확인
            for (Bill b : bills.values()) {
                if (b.getPatientId().equals(patientId)
                        && b.getStatus() == BillStatus.UNPAID) {
                    throw new AppException("UNPAID_BILLS", "미납금이 있어 예약이 불가합니다.");
                }
            }

            // 2. 슬롯 존재 및 가용성 확인
            TimeSlot slot = timeSlots.get(slotId);
            if (slot == null) {
                throw new AppException("SLOT_NOT_FOUND", "해당 슬롯을 찾을 수 없습니다.");
            }
            if (!slot.isAvailable()) {
                throw new AppException("SLOT_FULL", "해당 시간대는 만석입니다.");
            }

            // 3. 중복 예약 확인 (같은 날짜+시간에 이미 CONFIRMED 예약 존재 여부)
            for (Appointment apt : appointments.values()) {
                if (!apt.getPatientId().equals(patientId)) continue;
                if (apt.getStatus() != AppointmentStatus.CONFIRMED) continue;

                TimeSlot existingSlot = timeSlots.get(apt.getSlotId());
                if (existingSlot != null
                        && existingSlot.getDate().equals(slot.getDate())
                        && existingSlot.getStartTime().equals(slot.getStartTime())) {
                    throw new AppException("OVERLAPPING", "이미 같은 시간에 예약이 있습니다.");
                }
            }

            // 4. 예약 생성
            slot.incrementBooked();
            String aptId = String.format("APT-%03d", ++appointmentCounter);
            Appointment apt = new Appointment(aptId, patientId, slot.getDoctorId(), slotId);
            appointments.put(aptId, apt);
            return apt;
        }

        /**
         * 예약 취소
         * @param appointmentId 예약 ID
         * @param patientId     요청 환자 ID (소유권 확인용)
         */
        public synchronized void cancelAppointment(String appointmentId, String patientId) {
            Appointment apt = getAppointmentOrThrow(appointmentId);

            // 1. 소유권 확인
            if (!apt.getPatientId().equals(patientId)) {
                throw new AppException("NOT_OWNER", "본인의 예약만 취소할 수 있습니다.");
            }
            // 2. CONFIRMED 상태 확인
            if (apt.getStatus() != AppointmentStatus.CONFIRMED) {
                throw new AppException("INVALID_STATUS", "취소 가능한 상태의 예약이 아닙니다.");
            }

            // 3. 취소 처리
            apt.setStatus(AppointmentStatus.CANCELLED);
            TimeSlot slot = timeSlots.get(apt.getSlotId());
            if (slot != null) slot.decrementBooked();
        }

        /**
         * 예약 변경 (Reschedule)
         * @param appointmentId 기존 예약 ID
         * @param patientId     요청 환자 ID
         * @param newSlotId     새 슬롯 ID
         */
        public synchronized void rescheduleAppointment(String appointmentId,
                                                        String patientId,
                                                        String newSlotId) {
            Appointment apt = getAppointmentOrThrow(appointmentId);

            // 1. 소유권 + 상태 확인
            if (!apt.getPatientId().equals(patientId)) {
                throw new AppException("NOT_OWNER", "본인의 예약만 변경할 수 있습니다.");
            }
            if (apt.getStatus() != AppointmentStatus.CONFIRMED) {
                throw new AppException("INVALID_STATUS", "변경 가능한 상태의 예약이 아닙니다.");
            }

            // 2. 새 슬롯 가용성 확인
            TimeSlot newSlot = timeSlots.get(newSlotId);
            if (newSlot == null) {
                throw new AppException("SLOT_NOT_FOUND", "새 슬롯을 찾을 수 없습니다.");
            }
            if (!newSlot.isAvailable()) {
                throw new AppException("SLOT_FULL", "변경하려는 시간대는 만석입니다.");
            }

            // 3. 중복 예약 확인 (기존 예약 제외)
            for (Appointment other : appointments.values()) {
                if (other.getId().equals(appointmentId)) continue;
                if (!other.getPatientId().equals(patientId)) continue;
                if (other.getStatus() != AppointmentStatus.CONFIRMED) continue;

                TimeSlot existingSlot = timeSlots.get(other.getSlotId());
                if (existingSlot != null
                        && existingSlot.getDate().equals(newSlot.getDate())
                        && existingSlot.getStartTime().equals(newSlot.getStartTime())) {
                    throw new AppException("OVERLAPPING", "이미 같은 시간에 예약이 있습니다.");
                }
            }

            // 4. 기존 슬롯 해제, 새 슬롯 예약
            TimeSlot oldSlot = timeSlots.get(apt.getSlotId());
            if (oldSlot != null) oldSlot.decrementBooked();
            newSlot.incrementBooked();
            apt.setSlotId(newSlotId);
        }

        /**
         * 당일 접수 (Check-In)
         * @param appointmentId 예약 ID
         * @param patientId     요청 환자 ID
         */
        public synchronized void checkIn(String appointmentId, String patientId) {
            Appointment apt = getAppointmentOrThrow(appointmentId);

            // 1. 소유권 + 상태 확인
            if (!apt.getPatientId().equals(patientId)) {
                throw new AppException("NOT_OWNER", "본인의 예약만 접수할 수 있습니다.");
            }
            if (apt.getStatus() != AppointmentStatus.CONFIRMED) {
                throw new AppException("INVALID_STATUS", "접수 가능한 상태의 예약이 아닙니다.");
            }

            // 2. 오늘 날짜 예약인지 확인
            TimeSlot slot = timeSlots.get(apt.getSlotId());
            if (slot == null || !slot.getDate().equals(LocalDate.now())) {
                throw new AppException("NOT_TODAY", "오늘 예약이 아닙니다.");
            }

            // 3. 접수 처리
            apt.setStatus(AppointmentStatus.CHECKED_IN);
        }

        /**
         * 키오스크 단말 시작 (Operator 권한)
         * @param terminalId 단말 ID
         * @param operatorId 운영자 ID (로깅용)
         */
        public synchronized void startUpTerminal(String terminalId, String operatorId) {
            KioskTerminal terminal = getTerminalOrThrow(terminalId);
            if (terminal.getStatus() != TerminalStatus.OFFLINE) {
                throw new AppException("INVALID_STATE", "Offline 상태의 단말만 시작할 수 있습니다.");
            }
            terminal.setStatus(TerminalStatus.IDLE);
        }

        /**
         * 키오스크 단말 종료 (Operator 권한)
         * @param terminalId 단말 ID
         * @param operatorId 운영자 ID (로깅용)
         */
        public synchronized void shutDownTerminal(String terminalId, String operatorId) {
            KioskTerminal terminal = getTerminalOrThrow(terminalId);
            if (terminal.getStatus() != TerminalStatus.IDLE) {
                throw new AppException("INVALID_STATE", "Idle 상태의 단말만 종료할 수 있습니다.");
            }
            terminal.setStatus(TerminalStatus.OFFLINE);
        }

        // ---- 내부 헬퍼 메서드 ----

        public KioskTerminal getTerminal(String terminalId) {
            return terminals.get(terminalId);
        }

        public Doctor getDoctor(String doctorId) {
            return doctors.get(doctorId);
        }

        public TimeSlot getTimeSlot(String slotId) {
            return timeSlots.get(slotId);
        }

        public Appointment getAppointment(String appointmentId) {
            return appointments.get(appointmentId);
        }

        private Appointment getAppointmentOrThrow(String appointmentId) {
            Appointment apt = appointments.get(appointmentId);
            if (apt == null) {
                throw new AppException("APT_NOT_FOUND", "예약을 찾을 수 없습니다: " + appointmentId);
            }
            return apt;
        }

        private KioskTerminal getTerminalOrThrow(String terminalId) {
            KioskTerminal terminal = terminals.get(terminalId);
            if (terminal == null) {
                throw new AppException("TERMINAL_NOT_FOUND", "단말을 찾을 수 없습니다: " + terminalId);
            }
            return terminal;
        }
    }

    // ============================
    // 키오스크 상태머신
    // ============================

    /** 키오스크 상태 열거형 */
    enum KioskState {
        IDLE,               // 대기 중
        AUTHENTICATING,     // 카드 인증 중
        SELECTING_SERVICE,  // 서비스 선택 중
        PROCESSING_REQUEST, // 요청 처리 중
        COMPLETING,         // 처리 완료
        CANCELLING          // 취소 중
    }

    /** 키오스크 컨트롤러 - 상태머신 구현 */
    static class KioskController {
        private final HospitalServer server;
        private final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
        private final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

        public KioskController(HospitalServer server) {
            this.server = server;
        }

        // ---- 출력 헬퍼 ----

        private void printDivider() {
            System.out.println("============================================================");
        }

        private void printStateHeader(String terminalName, KioskState state) {
            printDivider();
            System.out.printf("[%s] 상태: %s%n", terminalName, state.name());
            printDivider();
        }

        private void printTransition(KioskState from, KioskState to) {
            System.out.printf("[상태 전환] %s → %s%n%n", from.name(), to.name());
        }

        private void printServer(String msg) {
            System.out.println("[서버] " + msg);
        }

        private void printSectionHeader(String title) {
            System.out.println();
            System.out.println("=== " + title + " ===");
        }

        // ---- 시나리오 실행 진입점 ----

        /** 전체 시뮬레이션 실행 */
        public void run() {
            printSectionHeader("초기 데이터 설정");
            System.out.println("- 환자 3명: 홍길동(card001, 미납금 없음), 김영희(card002, 미납금 있음), 이철수(card003, 미납금 없음)");
            System.out.println("- 의사 2명: 김내과(내과), 이외과(외과)");
            System.out.println("- 오늘 날짜 기준 슬롯: 각 의사별 09:00~12:00 30분 단위 (capacity=1)");
            System.out.println("- 키오스크 단말 2대: KIOSK-01(OFFLINE), KIOSK-02(IDLE)");

            scenario1_StartTerminal();
            scenario2_MakeAppointment();
            scenario3_UnpaidBillReject();
            scenario4_SlotFullReject();
            scenario5_QueryAppointments();
            scenario6_RescheduleAppointment();
            scenario7_CheckIn();
            scenario8_CancelByWrongOwner();
            scenario9_CancelDuringTransaction();
            scenario10_ShutDownTerminal();
        }

        // ============================
        // 시나리오 1: 운영자 단말 시작
        // ============================
        private void scenario1_StartTerminal() {
            printSectionHeader("시나리오 1: 운영자 단말 시작");

            KioskTerminal terminal = server.getTerminal("KIOSK-01");
            System.out.printf("→ [운영자] %s 시작 시도 (현재 상태: %s)%n",
                terminal.getName(), terminal.getStatus());

            try {
                server.startUpTerminal("KIOSK-01", "OPERATOR-01");
                printServer(terminal.getName() + " 시작 완료. 상태: " + terminal.getStatus());
                System.out.println("결과: 성공");
            } catch (AppException e) {
                System.out.println("결과: 실패 [" + e.getErrorCode() + "] " + e.getMessage());
            }
        }

        // ============================
        // 시나리오 2: 정상 예약 (홍길동)
        // ============================
        private void scenario2_MakeAppointment() {
            printSectionHeader("시나리오 2: 정상 예약 (홍길동)");

            String terminalName = "KIOSK-01";
            KioskTerminal terminal = server.getTerminal(terminalName);
            KioskState state;

            // IDLE
            state = KioskState.IDLE;
            printStateHeader(terminalName, state);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            // AUTHENTICATING
            state = KioskState.AUTHENTICATING;
            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card001");

            Patient patient;
            try {
                patient = server.authenticatePatient("card001");
                printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            } catch (AppException e) {
                System.out.println("결과: 인증 실패 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(state, KioskState.IDLE);
                return;
            }
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            // SELECTING_SERVICE
            state = KioskState.SELECTING_SERVICE;
            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("  1. 예약하기");
            System.out.println("  2. 예약 취소");
            System.out.println("  3. 예약 변경");
            System.out.println("  4. 접수하기");
            System.out.println("  5. 예약 조회");
            System.out.println("→ 선택: 1. 예약하기");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            // PROCESSING_REQUEST - 의사 및 슬롯 선택
            state = KioskState.PROCESSING_REQUEST;
            System.out.println("[PROCESSING_REQUEST] 예약 처리 중...");

            Doctor doctor = server.getDoctor("DOC-01"); // 김내과
            LocalDate today = LocalDate.now();
            List<TimeSlot> slots = server.getAvailableSlots("DOC-01", today);

            // 09:00 슬롯 선택 (첫 번째 슬롯)
            TimeSlot selectedSlot = slots.get(0);
            System.out.printf("  의사: %s (%s)%n", doctor.getName(), doctor.getDepartment());
            System.out.printf("  날짜: %s%n", today.format(DATE_FMT));
            System.out.printf("  시간: %s ~ %s%n",
                selectedSlot.getStartTime().format(TIME_FMT),
                selectedSlot.getEndTime().format(TIME_FMT));

            try {
                Appointment apt = server.makeAppointment(patient.getId(), selectedSlot.getId());
                printServer("예약 완료. 예약번호: " + apt.getId());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);

                // COMPLETING
                System.out.println("[COMPLETING] 예약이 완료되었습니다. ✓");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            } catch (AppException e) {
                printServer("예약 실패 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 오류가 발생했습니다: " + e.getMessage());
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            }
        }

        // ============================
        // 시나리오 3: 미납금으로 예약 거부 (김영희)
        // ============================
        private void scenario3_UnpaidBillReject() {
            printSectionHeader("시나리오 3: 미납금으로 예약 거부 (김영희)");

            String terminalName = "KIOSK-01";
            KioskState state;

            // IDLE → AUTHENTICATING
            state = KioskState.IDLE;
            printStateHeader(terminalName, state);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            state = KioskState.AUTHENTICATING;
            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card002");

            Patient patient;
            try {
                patient = server.authenticatePatient("card002");
                printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            } catch (AppException e) {
                System.out.println("인증 실패: " + e.getMessage());
                printTransition(state, KioskState.IDLE);
                return;
            }
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            // SELECTING_SERVICE → PROCESSING_REQUEST
            state = KioskState.SELECTING_SERVICE;
            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("→ 선택: 1. 예약하기");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            // PROCESSING_REQUEST - 예약 시도
            state = KioskState.PROCESSING_REQUEST;
            System.out.println("[PROCESSING_REQUEST] 예약 처리 중...");

            LocalDate today = LocalDate.now();
            List<TimeSlot> slots = server.getAvailableSlots("DOC-01", today);
            TimeSlot selectedSlot = slots.isEmpty() ? null : slots.get(0);

            if (selectedSlot == null) {
                // 대안: 이외과 슬롯 시도
                slots = server.getAvailableSlots("DOC-02", today);
                selectedSlot = slots.isEmpty() ? null : slots.get(0);
            }

            if (selectedSlot != null) {
                System.out.printf("  슬롯 선택: %s ~ %s%n",
                    selectedSlot.getStartTime().format(TIME_FMT),
                    selectedSlot.getEndTime().format(TIME_FMT));
            }

            try {
                server.makeAppointment(patient.getId(), selectedSlot != null ? selectedSlot.getId() : "NONE");
                printServer("예약 완료 (예상치 못한 성공)");
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 예약 완료");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            } catch (AppException e) {
                printServer("예약 거부 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 예약이 거부되었습니다: " + e.getMessage());
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            }
        }

        // ============================
        // 시나리오 4: 만석으로 예약 거부
        // ============================
        private void scenario4_SlotFullReject() {
            printSectionHeader("시나리오 4: 만석으로 예약 거부 (이철수)");

            String terminalName = "KIOSK-02";

            // IDLE → AUTHENTICATING
            printStateHeader(terminalName, KioskState.IDLE);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card003");

            Patient patient;
            try {
                patient = server.authenticatePatient("card003");
                printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            } catch (AppException e) {
                System.out.println("인증 실패: " + e.getMessage());
                printTransition(KioskState.AUTHENTICATING, KioskState.IDLE);
                return;
            }
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("→ 선택: 1. 예약하기");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            System.out.println("[PROCESSING_REQUEST] 예약 처리 중...");

            // 홍길동이 이미 예약한 09:00 슬롯(SLOT-DOC01-0) 시도
            String targetSlotId = "SLOT-DOC01-0"; // 09:00 슬롯
            TimeSlot targetSlot = server.getTimeSlot(targetSlotId);
            if (targetSlot != null) {
                System.out.printf("  시도 슬롯: 김내과 %s ~ %s (잔여: %d/%d)%n",
                    targetSlot.getStartTime().format(TIME_FMT),
                    targetSlot.getEndTime().format(TIME_FMT),
                    targetSlot.getMaxCapacity() - targetSlot.getBookedCount(),
                    targetSlot.getMaxCapacity());
            }

            try {
                server.makeAppointment(patient.getId(), targetSlotId);
                printServer("예약 완료 (예상치 못한 성공)");
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 예약 완료");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            } catch (AppException e) {
                printServer("예약 거부 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 예약이 거부되었습니다: " + e.getMessage());
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            }
        }

        // ============================
        // 시나리오 5: 예약 조회 (홍길동)
        // ============================
        private void scenario5_QueryAppointments() {
            printSectionHeader("시나리오 5: 예약 조회 (홍길동)");

            String terminalName = "KIOSK-01";

            printStateHeader(terminalName, KioskState.IDLE);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card001");

            Patient patient = server.authenticatePatient("card001");
            printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("→ 선택: 5. 예약 조회");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            System.out.println("[PROCESSING_REQUEST] 예약 조회 중...");
            List<Appointment> apts = server.queryAppointments(patient.getId());

            if (apts.isEmpty()) {
                printServer("조회된 예약이 없습니다.");
            } else {
                printServer(patient.getName() + "의 예약 목록 (" + apts.size() + "건):");
                for (Appointment apt : apts) {
                    TimeSlot slot = server.getTimeSlot(apt.getSlotId());
                    Doctor doc = server.getDoctor(apt.getDoctorId());
                    if (slot != null && doc != null) {
                        System.out.printf("  - [%s] %s %s %s~%s (%s)%n",
                            apt.getId(),
                            doc.getName(),
                            slot.getDate().format(DATE_FMT),
                            slot.getStartTime().format(TIME_FMT),
                            slot.getEndTime().format(TIME_FMT),
                            apt.getStatus());
                    }
                }
            }
            printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
            System.out.println("[COMPLETING] 예약 조회가 완료되었습니다. ✓");
            printTransition(KioskState.COMPLETING, KioskState.IDLE);
        }

        // ============================
        // 시나리오 6: 예약 변경 (09:00 → 10:00)
        // ============================
        private void scenario6_RescheduleAppointment() {
            printSectionHeader("시나리오 6: 예약 변경 (홍길동 09:00 → 10:00)");

            String terminalName = "KIOSK-01";

            printStateHeader(terminalName, KioskState.IDLE);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card001");

            Patient patient = server.authenticatePatient("card001");
            printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("→ 선택: 3. 예약 변경");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            System.out.println("[PROCESSING_REQUEST] 예약 변경 처리 중...");

            // 홍길동의 CONFIRMED 예약 조회
            List<Appointment> apts = server.queryAppointments(patient.getId());
            Appointment targetApt = null;
            for (Appointment a : apts) {
                if (a.getStatus() == AppointmentStatus.CONFIRMED) {
                    targetApt = a;
                    break;
                }
            }

            if (targetApt == null) {
                printServer("변경할 예약이 없습니다.");
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 예약 변경 실패");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
                return;
            }

            TimeSlot currentSlot = server.getTimeSlot(targetApt.getSlotId());
            // 10:00 슬롯 (09:00부터 30분 단위 → index 2 = 10:00)
            String newSlotId = "SLOT-DOC01-2";
            TimeSlot newSlot = server.getTimeSlot(newSlotId);

            if (currentSlot != null) {
                System.out.printf("  현재 예약: [%s] %s ~ %s%n",
                    targetApt.getId(),
                    currentSlot.getStartTime().format(TIME_FMT),
                    currentSlot.getEndTime().format(TIME_FMT));
            }
            if (newSlot != null) {
                System.out.printf("  변경 요청: %s ~ %s%n",
                    newSlot.getStartTime().format(TIME_FMT),
                    newSlot.getEndTime().format(TIME_FMT));
            }

            try {
                server.rescheduleAppointment(targetApt.getId(), patient.getId(), newSlotId);
                TimeSlot updatedSlot = server.getTimeSlot(targetApt.getSlotId());
                printServer("예약 변경 완료. 새 시간: "
                    + (updatedSlot != null ? updatedSlot.getStartTime().format(TIME_FMT)
                                          + " ~ " + updatedSlot.getEndTime().format(TIME_FMT) : ""));
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 예약 변경이 완료되었습니다. ✓");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            } catch (AppException e) {
                printServer("예약 변경 실패 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 오류: " + e.getMessage());
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            }
        }

        // ============================
        // 시나리오 7: 당일 접수 (홍길동 10:00 체크인)
        // ============================
        private void scenario7_CheckIn() {
            printSectionHeader("시나리오 7: 당일 접수 (홍길동 10:00 예약 접수)");

            String terminalName = "KIOSK-01";

            printStateHeader(terminalName, KioskState.IDLE);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card001");

            Patient patient = server.authenticatePatient("card001");
            printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("→ 선택: 4. 접수하기");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            System.out.println("[PROCESSING_REQUEST] 접수 처리 중...");

            // 홍길동의 CONFIRMED 예약 찾기
            List<Appointment> apts = server.queryAppointments(patient.getId());
            Appointment targetApt = null;
            for (Appointment a : apts) {
                if (a.getStatus() == AppointmentStatus.CONFIRMED) {
                    targetApt = a;
                    break;
                }
            }

            if (targetApt == null) {
                printServer("접수할 예약이 없습니다.");
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 접수 실패");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
                return;
            }

            TimeSlot slot = server.getTimeSlot(targetApt.getSlotId());
            if (slot != null) {
                System.out.printf("  예약번호: %s%n", targetApt.getId());
                System.out.printf("  예약시간: %s ~ %s%n",
                    slot.getStartTime().format(TIME_FMT),
                    slot.getEndTime().format(TIME_FMT));
            }

            try {
                server.checkIn(targetApt.getId(), patient.getId());
                printServer("접수 완료. 상태: " + targetApt.getStatus());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 접수가 완료되었습니다. 잠시 후 진료실로 이동해 주세요. ✓");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            } catch (AppException e) {
                printServer("접수 실패 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 오류: " + e.getMessage());
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            }
        }

        // ============================
        // 시나리오 8: 잘못된 소유자가 예약 취소 시도
        // ============================
        private void scenario8_CancelByWrongOwner() {
            printSectionHeader("시나리오 8: 예약 취소 (이철수가 홍길동 예약 취소 시도)");

            String terminalName = "KIOSK-02";

            printStateHeader(terminalName, KioskState.IDLE);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card003 (이철수)");

            Patient patient = server.authenticatePatient("card003");
            printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("→ 선택: 2. 예약 취소");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.PROCESSING_REQUEST);

            System.out.println("[PROCESSING_REQUEST] 예약 취소 처리 중...");
            System.out.println("  취소 시도 예약번호: APT-001 (홍길동 소유)");

            try {
                // 이철수(PAT-03)가 홍길동(APT-001) 예약 취소 시도
                server.cancelAppointment("APT-001", patient.getId());
                printServer("취소 완료 (예상치 못한 성공)");
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 취소 완료");
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            } catch (AppException e) {
                printServer("취소 거부 [" + e.getErrorCode() + "] " + e.getMessage());
                printTransition(KioskState.PROCESSING_REQUEST, KioskState.COMPLETING);
                System.out.println("[COMPLETING] 취소가 거부되었습니다: " + e.getMessage());
                printTransition(KioskState.COMPLETING, KioskState.IDLE);
            }
        }

        // ============================
        // 시나리오 9: 거래 중 취소 (SELECTING_SERVICE에서 취소)
        // ============================
        private void scenario9_CancelDuringTransaction() {
            printSectionHeader("시나리오 9: 거래 중 취소 (김영희 카드인증 후 서비스 선택 중 취소)");

            String terminalName = "KIOSK-01";

            printStateHeader(terminalName, KioskState.IDLE);
            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
            System.out.println("→ 화면 터치 감지");
            printTransition(KioskState.IDLE, KioskState.AUTHENTICATING);

            System.out.println("[AUTHENTICATING] 카드를 삽입해 주세요.");
            System.out.println("→ 카드 번호: card002 (김영희)");

            Patient patient = server.authenticatePatient("card002");
            printServer("환자 인증 중... " + patient.getName() + " 인증 성공");
            printTransition(KioskState.AUTHENTICATING, KioskState.SELECTING_SERVICE);

            System.out.println("[SELECTING_SERVICE] 서비스를 선택하세요.");
            System.out.println("  1. 예약하기");
            System.out.println("  2. 예약 취소");
            System.out.println("  3. 예약 변경");
            System.out.println("  4. 접수하기");
            System.out.println("  5. 예약 조회");
            System.out.println("→ [취소 버튼] 사용자가 거래를 취소했습니다.");
            printTransition(KioskState.SELECTING_SERVICE, KioskState.CANCELLING);

            System.out.println("[CANCELLING] 거래를 취소합니다...");
            printServer("세션 초기화 완료. 단말 IDLE 상태로 복귀.");
            printTransition(KioskState.CANCELLING, KioskState.IDLE);

            System.out.println("[IDLE] 화면을 터치하면 시작합니다...");
        }

        // ============================
        // 시나리오 10: 운영자 단말 종료
        // ============================
        private void scenario10_ShutDownTerminal() {
            printSectionHeader("시나리오 10: 운영자 단말 종료");

            KioskTerminal terminal = server.getTerminal("KIOSK-01");
            System.out.printf("→ [운영자] %s 종료 시도 (현재 상태: %s)%n",
                terminal.getName(), terminal.getStatus());

            try {
                server.shutDownTerminal("KIOSK-01", "OPERATOR-01");
                printServer(terminal.getName() + " 종료 완료. 상태: " + terminal.getStatus());
                System.out.println("결과: 성공");
            } catch (AppException e) {
                System.out.println("결과: 실패 [" + e.getErrorCode() + "] " + e.getMessage());
            }

            printDivider();
            System.out.println("[시뮬레이션 종료]");
            printDivider();
        }
    }

    // ============================
    // main() - 초기 데이터 설정 후 시뮬레이션 실행
    // ============================

    public static void main(String[] args) {
        // 중앙 서버 초기화
        HospitalServer server = new HospitalServer();

        // ---- 환자 등록 ----
        server.addPatient(new Patient("PAT-01", "홍길동", "card001"));
        server.addPatient(new Patient("PAT-02", "김영희", "card002"));
        server.addPatient(new Patient("PAT-03", "이철수", "card003"));

        // ---- 의사 등록 ----
        server.addDoctor(new Doctor("DOC-01", "김내과", "내과"));
        server.addDoctor(new Doctor("DOC-02", "이외과", "외과"));

        // ---- 오늘 날짜 기준 슬롯 생성 (09:00~12:00, 30분 단위, capacity=1) ----
        LocalDate today = LocalDate.now();
        LocalTime startBase = LocalTime.of(9, 0);
        int slotCount = 6; // 09:00, 09:30, 10:00, 10:30, 11:00, 11:30

        for (int i = 0; i < slotCount; i++) {
            LocalTime slotStart = startBase.plusMinutes(30L * i);
            LocalTime slotEnd   = slotStart.plusMinutes(30);

            // 김내과 슬롯
            server.addTimeSlot(new TimeSlot(
                "SLOT-DOC01-" + i, "DOC-01", today, slotStart, slotEnd, 1));

            // 이외과 슬롯
            server.addTimeSlot(new TimeSlot(
                "SLOT-DOC02-" + i, "DOC-02", today, slotStart, slotEnd, 1));
        }

        // ---- 미납금 등록 (김영희만 미납금 있음) ----
        server.addBill(new Bill("BILL-01", "PAT-02", 50000, BillStatus.UNPAID));

        // ---- 키오스크 단말 등록 ----
        server.addTerminal(new KioskTerminal("KIOSK-01", "KIOSK-01", "외래 1층 A구역", TerminalStatus.OFFLINE));
        server.addTerminal(new KioskTerminal("KIOSK-02", "KIOSK-02", "외래 1층 B구역", TerminalStatus.IDLE));

        // ---- 시나리오 실행 ----
        KioskController controller = new KioskController(server);
        controller.run();
    }
}
