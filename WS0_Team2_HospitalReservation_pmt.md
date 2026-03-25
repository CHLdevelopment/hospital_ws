# WS0_2조_병원예약 — AI 코드 생성 프롬프트

**팀명:** 2조
**시스템명:** 병원예약
**작성일:** 2026-03-25

---

## AI에게 전달한 프롬프트

아래는 병원 예약 시스템 Problem Description을 바탕으로 AI(Claude)에게 코드 생성을 요청한 프롬프트입니다.

---

### 프롬프트 내용

```
다음 Problem Description을 바탕으로 병원 예약 시스템을 순수 Java로 구현해줘.

[Problem Description]
병원은 여러 외래 진료과 및 분원에 걸쳐 지리적으로 분산된 자가 서비스 키오스크 단말을
WAN으로 중앙 Hospital Server에 연결하여 운영한다.
각 키오스크는 카드 리더, 키보드/디스플레이, 바코드 스캐너, 영수증 프린터를 갖추고 있다.
환자는 키오스크를 통해 예약하기, 예약 취소, 예약 변경, 접수하기, 예약 조회를 수행할 수 있다.
Hospital Server는 환자 인증, 의사 가용성 확인, 스케줄링 규칙 적용, 환자별 예약 제한 적용,
모든 환자/의사/예약/의료 기록 데이터를 유지한다.
예약 요청은 요청 시간대가 이미 만석인 경우, 환자에게 중복 예약이 있는 경우,
미납금이 있는 경우 거부될 수 있다.
환자는 확인 전 언제든지 거래를 취소할 수 있다.
여러 키오스크가 동일한 의사 스케줄 또는 환자 레코드에 동시에 접근할 수 있다.
Hospital Operator는 유지보수를 위해 키오스크를 시작하거나 종료할 수 있다.
키오스크는 Idle, Authenticating, Selecting Service, Processing Request,
Completing 또는 Cancelling 상태를 거친다.

[구현 조건]
- 사용 언어: Java (순수 Java만 사용, 외부 프레임워크 없음)
- UI 없음 (콘솔 출력 수준으로 구현)
- 단일 .java 파일로 작성
- 인메모리 데이터 구조 사용 (DB 없음)
- 키오스크 상태머신 구현
- 동시성 제어 포함 (synchronized)
- 10개 시나리오를 main()에서 자동 실행
```

---

## 프롬프트 작성 시 판단 근거

| 포함한 내용 | Problem Description 근거 |
|------------|--------------------------|
| 키오스크 상태머신 5단계 | "Idle, Authenticating, Selecting Service, Processing Request, Completing or Cancelling" 명시 |
| 미납금 예약 거부 | "outstanding unpaid bills" 조건 명시 |
| 만석 예약 거부 | "time slot is already fully booked" 조건 명시 |
| 중복 예약 거부 | "overlapping appointment" 조건 명시 |
| 확인 전 거래 취소 | "cancel any transaction at any point before confirmation" 명시 |
| 동시성 제어 | "Multiple kiosks may attempt to access simultaneously" 명시 |
| Operator Start Up / Shut Down | "A Hospital Operator may start up and shut down a kiosk" 명시 |

---

## AI 도구 정보

- **사용 AI:** Claude (Anthropic)
- **실행 환경:** Claude Code CLI
- **생성 일시:** 2026-03-25
