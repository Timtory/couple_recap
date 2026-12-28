# Our Moments

커플이 사진과 데이트 기록을 남기고, 월별 하이라이트·분기 리캡·연말결산으로 함께한 시간을 돌아보는 비공개 서비스의 설계 저장소다.

현재 상태: **Phase 3 구현**. 로그인, D-Day, 사진, 추억에 더해 장소 배정, 방문, 지도, 장소 통계가 있다. 푸시와 리캡은 아직 없다. 역지오코딩 제공자 키는 연결하지 않았고, 키가 없으면 장소 이름은 비어 있다.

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

한 대의 NAS 위에서 Next.js UI, Spring Boot 모듈러 모놀리스, PostgreSQL을 같은 출처(reverse proxy)로 제공한다. 사진 원본은 볼륨에 두고, 화면용 이미지는 GPS를 제거한 파생 파일로 만든다. 일정은 데이터베이스 잠금이 있는 Spring Scheduler가 담당한다. 인증은 세션 쿠키이고, D-Day는 사귄 당일을 1일로 센다. 지도는 국내 카카오맵과 해외 MapLibre를 섞고, 역지오코딩 제공자와 외부 접속 방식은 아직 고르지 않았다.

## 로컬 실행

개발 PC에 Docker가 없으면 백엔드는 `dev` 프로필에서 PostgreSQL을 직접 띄웁니다. Docker가 있으면 `docker compose -f docker-compose.dev.yml up -d` 뒤 `dev` 프로필 없이 실행할 수 있습니다.

Gradle은 Java 17 이상으로 실행하고, 컴파일은 Java 21 툴체인을 받습니다. Windows 사용자 폴더에 한글이 있으면 Gradle 워커가 실패하므로 `GRADLE_USER_HOME`을 ASCII 경로로 둡니다. `dev` 프로필의 PostgreSQL 데이터는 `C:\epg`에 둡니다. 사용자 폴더 경로로는 initdb가 UTF-8 초기화에 실패합니다.

프로젝트 루트에서 한 번에 켭니다. `.env`가 있으면 백엔드 환경 변수로 읽습니다.

```text
cd C:\Users\노승찬\Desktop\couple_recap
pnpm dev
```

백엔드와 프론트를 따로 켤 때만 아래를 씁니다.

```text
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17.0.2"
$env:GRADLE_USER_HOME = "C:\gradle-home"
cd backend
.\gradlew.bat bootRun --args="--spring.profiles.active=dev"

cd frontend
pnpm dev
```

브라우저 주소는 `http://localhost:3000` 입니다. API는 같은 주소의 `/api`로 전달됩니다.

첫 계정은 초대 없이 만들고, 커플을 만든 뒤 설정에서 초대 코드를 발급합니다. 두 번째 사람은 `/join`에서 그 코드로 가입합니다.

## 다음 단계

1. 로그인 아이디, 세션 쿠키, 초대 전용 가입, 본인 닉네임, 사귄 당일 1일, 평년 주년 2월 28일, 한 사람당 커플 하나는 확정되었다.
2. 남은 질문은 [docs/DECISIONS.md](docs/DECISIONS.md)에 있다.
3. Phase 3 지도와 장소는 2026-12-29에 구현되었다. 다음 구현은 Phase 4 알림이며, 그 전에 Q1, Q14, Q15, Q16을 정한다.
