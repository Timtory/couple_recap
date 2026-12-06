# Our Moments

커플이 사진과 데이트 기록을 남기고, 월별 하이라이트·분기 리캡·연말결산으로 함께한 시간을 돌아보는 비공개 서비스의 설계 저장소다.

현재 상태: **설계 초안**. 애플리케이션 코드, Docker Compose 파일, 데이터베이스 마이그레이션은 아직 없다. 구현은 이 문서를 검토하고 승인한 뒤에 시작한다.

가칭은 Our Moments다. 운영 목표는 Synology NAS DS224+에서 5년 이상, 가능하면 10년 이상 유지하는 것이다. 초기 사용자는 커플 2명이다.

## 문서 지도

| 문서 | 내용 |
| --- | --- |
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | 요구사항 분석, 용어, 확정 범위와 비목표 |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | 기술 스택 검토, 시스템 구조, 폴더 구조 |
| [docs/DATABASE.md](docs/DATABASE.md) | ERD, 테이블, 인덱스, 집계 기준 |
| [docs/API_SPEC.md](docs/API_SPEC.md) | REST API 초안 |
| [docs/UI_UX.md](docs/UI_UX.md) | 화면, 라우팅, 인터랙션 |
| [docs/PHOTO_STORAGE.md](docs/PHOTO_STORAGE.md) | 업로드, EXIF, 파일 정합성 |
| [docs/MAP_DESIGN.md](docs/MAP_DESIGN.md) | 지도, 역지오코딩, 장소 그룹화 |
| [docs/RECAP_DESIGN.md](docs/RECAP_DESIGN.md) | 분기 리캡과 연말결산 |
| [docs/NOTIFICATION.md](docs/NOTIFICATION.md) | 푸시와 스케줄 |
| [docs/SECURITY.md](docs/SECURITY.md) | 인증, 권한, 개인정보 |
| [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md) | NAS, Compose, 백업, 용량 |
| [docs/DEVELOPMENT_PLAN.md](docs/DEVELOPMENT_PLAN.md) | 단계별 구현 계획, 기술 위험 |
| [docs/DECISIONS.md](docs/DECISIONS.md) | 확정·제안·미결 의사결정 |

설계를 읽을 때의 기준은 [docs/DECISIONS.md](docs/DECISIONS.md)다.

## 상태 표시

- **확정**: 요청서에서 정해진 요구사항이다.
- **제안**: 환경에 맞춰 설계 초안이 권하는 방식이다. 승인 전에는 구현 확정이 아니다.
- **미결**: 장단점만 정리했다. 구현 전에 선택이 필요하다.

## 초안이 권하는 형태

한 대의 NAS 위에서 Next.js UI, Spring Boot 모듈러 모놀리스, PostgreSQL을 같은 출처(reverse proxy)로 제공한다. 사진 원본은 볼륨에 두고, 화면용 이미지는 GPS를 제거한 파생 파일로 만든다. 일정은 데이터베이스 잠금이 있는 Spring Scheduler가 담당한다. 지도 제공자, 외부 접속 방식, 인증 방식, D-Day 계산법은 아직 고르지 않았다.

## 다음 단계

1. 로그인 아이디, 세션 쿠키, 초대 전용 가입, 본인 닉네임, 사귄 당일 1일, 평년 주년 2월 28일, 한 사람당 커플 하나는 확정되었다.
2. 남은 질문은 [docs/DECISIONS.md](docs/DECISIONS.md)에 있다.
3. Phase 1 구현은 그 구현을 요청한 뒤에 시작한다.
