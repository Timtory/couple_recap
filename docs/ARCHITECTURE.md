# 시스템 아키텍처

상태: 초안  
최종 수정: 2026-12-06

## 1. 기술 스택 검토

요청한 스택을 기본선으로 둔다. NAS 한 대와 사용자 두 명에 맞지 않는 것만 대안을 적는다.

### 유지하는 선택

| 영역 | 선택 | 이유 |
| --- | --- | --- |
| UI | Next.js App Router, React, TypeScript, pnpm | 요청 스택. 모바일 우선 화면과 PWA에 충분하다 |
| UI 도구 | Tailwind, shadcn/ui, TanStack Query, Jotai, Motion | 서버 상태는 Query, 업로드 큐·테마·리캡 재생 상태만 Jotai |
| API | Java 21, Spring Boot, Spring Data JPA, Security, Scheduler, Flyway | 10년 유지에 유리하고 배치와 웹을 한 프로세스에 두기 좋다 |
| DB | PostgreSQL | 관계와 JSON 스냅샷, 날짜 집계에 맞다 |
| 배포 | Docker Compose, NAS 볼륨 | 요청과 동일 |
| 푸시 | Web Push + VAPID | 무료이고 서버가 직접 보낸다. 1차에서 Firebase는 쓰지 않는다 |

Spring Boot는 Java 21을 지원하는 현재 안정 버전을 구현 시점에 고정한다. 이 문서가 작성된 시점의 메이저 번호를 단정하지 않는다. PostgreSQL도 16 또는 그 이후 안정 버전 중 NAS에서 공식 이미지가 도는 것으로 고정한다.

가상 스레드를 요청 처리에 쓸 수 있다. 이미지 변환은 CPU 작업이라 가상 스레드로 늘리지 않고 동시성 1로 제한한다.

### 바꾸거나 미루는 선택

**Next.js를 UI 전용으로 둔다. 제안 ADR-013.**

API Routes와 Server Actions에 비즈니스 로직을 넣지 않는다. 권한, EXIF, 집계는 Spring에만 있다. Next 이미지 최적화는 NAS에서 원본을 다시 디코딩해 CPU를 두 번 쓴다. 화면은 백엔드가 만든 thumbnail과 preview URL을 일반 이미지로 보여 준다.

Capacitor를 나중에 붙이려면 인증과 라우팅이 브라우저에서도 동작해야 한다. 1차는 PWA다. 정적 export로 미리 제한하지 않고 `output: 'standalone'` 컨테이너로 둔다. 네이티브 래퍼가 필요해지면 그때 정적 빌드 가능성을 다시 본다.

더 가벼운 대안은 Vite SPA다. Node 서버 메모리를 아낄 수 있다. 다만 요청 스택이 Next.js이고, UI 전용으로 쓰면 DS224+에서 메모리 차이가 서비스 성패를 가르지 않는다. Next.js를 유지한다.

**PostGIS는 도입하지 않는다. 제안 ADR-016.**

장소는 커플당 수천 개 수준이다. 반경 검색은 PostgreSQL `cube`와 `earthdistance`로 충분하다. PostGIS는 이미지 크기, 백업, 학습 비용이 더 크고 1차 기능에 필요한 공간 연산이 없다. 반경 검색이 느려지거나 폴리곤이 필요해지면 그때 확장으로 올린다.

**Redis, Kafka, Kubernetes, MSA는 제외한다. 확정.**

스케줄 중복은 ShedLock의 PostgreSQL 잠금으로 막는다. 제안 ADR-015. 이미지 작업 큐도 테이블로 둔다. 제안 ADR-014. 프로세스가 재시작돼도 작업 행이 남는다. 메모리 큐만 쓰면 NAS 재부팅 때 변환이 사라진다.

**FCM은 1차에 넣지 않는다. 제안.**

iOS 16.4 이상에서 홈 화면에 설치한 PWA는 Web Push를 받을 수 있다. 브라우저 탭만 켜 둔 Safari는 푸시가 되지 않는다. 이 제약은 FCM을 넣어도 PWA에서는 같는다. Capacitor 네이티브 앱에서 APNs가 필요해지면 그때 FCM 또는 APNs를 추가한다.

**지도는 국내 카카오맵, 해외와 키 없음은 MapLibre다. 확정 ADR-021.**

카카오 JavaScript 키가 있고 보이는 장소가 한반도 범위 안이면 카카오맵을 쓴다. 그렇지 않으면 MapLibre와 OpenFreeMap 타일을 쓴다. 역지오코딩 제공자는 아직 없고, 키 없이는 좌표를 외부로 보내지 않는다. 비교는 [MAP_DESIGN.md](MAP_DESIGN.md)에 있다.

**EXIF와 이미지 변환을 나눈다. 제안 ADR-012.**

- EXIF: metadata-extractor. HEIC의 Exif, GPS, 방향을 읽는다.
- 파생 파일: libvips와 libheif. Thumbnailator는 HEIC에 약하고 대용량에서 메모리를 더 쓴다.

libvips는 JVM 힙 밖에서 메모리를 쓴다. 컨테이너 메모리 한도는 힙보다 크게 잡는다. [DEPLOYMENT.md](DEPLOYMENT.md).

### 프론트 상태 구분

- TanStack Query: 서버 데이터와 캐시 무효화
- Jotai: 테마, 업로드 진행, 리캡 재생 위치, 음소거
- 서버 데이터를 Jotai에 복사해 두지 않는다

업로드 진행률은 `fetch`로는 받기 어렵다. 사진 전송은 XMLHttpRequest나 이에 준하는 클라이언트를 쓰고, 완료 후 Query 캐시를 갱신한다.

## 2. 논리 구조

하나의 Spring Boot 프로세스 안에 도메인 모듈을 나눈다. 모듈 사이는 공개 서비스 인터페이스로만 호출한다.

```text
auth        로그인, 세션, 현재 사용자
couple      커플, 초대, 설정, 기준 위치
anniversary D-Day와 기념일 계산
photo       업로드, EXIF, 파일, 좋아요
memory      추억, 태그, 캘린더
place       그룹화, 방문, 역지오코딩 캐시
highlight   월별 집계와 표지
recap       스냅샷 생성과 보관
notification 구독, 발송, 스케줄
```

```mermaid
flowchart LR
  browser["브라우저와 PWA"]
  edge["HTTPS 종단"]
  web["Next.js UI"]
  api["Spring Boot"]
  db[("PostgreSQL")]
  disk["NAS 사진 볼륨"]
  push["브라우저 푸시 서비스"]
  geo["역지오코딩"]
  tiles["지도 타일"]

  browser --> edge
  edge --> web
  edge --> api
  api --> db
  api --> disk
  api --> push
  api --> geo
  browser --> tiles
```

지도 타일은 브라우저가 직접 받는다. NAS가 타일을 중계하면 메모리와 지연이 늘고, 브라우저가 직접 받으면 보고 있는 영역이 타일 제공자에게 전달된다. 둘 다 위치정보 유출 경로다. 제공자 선택 문제는 ADR-021이다.

리캡의 애니메이션은 서버가 영상을 인코딩하지 않는다. 서버는 JSON 스냅샷만 만들고, 재생은 각 휴대폰의 Motion이 담당한다. NAS CPU로는 영상 인코딩이 맞지 않다.

## 3. 요청 처리

인증이 필요한 API는 세션에서 사용자와 소속 커플을 꺼낸다. 커플이 없는 계정은 내 정보, 커플 생성, 초대 수락만 호출할 수 있다.

사진 업로드는 HTTP 요청 안에서 변환까지 끝내지 않는다.

1. 검증, 해시, 원본 저장, 행 추가
2. 처리 작업 행을 남기고 응답
3. 단일 스레드 워커가 EXIF와 파생 파일을 만든다
4. 클라이언트는 상태 조회로 완료를 확인한다

리캡과 알림은 Scheduler가 같은 프로세스에서 실행한다. 인스턴스는 1개다. ShedLock은 실수로 컨테이너가 둘 뜰 때의 이중 발송을 막는다.

## 4. 시간 모델

**제안 ADR-011.** EXIF의 촬영 시각은 시간대 없는 현지 벽시계인 경우가 많다. UTC로 추정 변환하면 여행 사진의 날짜가 하루 밀린다.

- `taken_at_local`: 시간대 없는 촬영 벽시계
- `taken_on`: 그 벽시계의 날짜. 앨범과 리캡 기간 필터의 기준
- `uploaded_at`: UTC 시각
- 추억 날짜, 방문 날짜, 기념일: `date`
- 스케줄 벽시계: `Asia/Seoul`
- JVM과 PostgreSQL 세션: UTC
- 커플 표시 시간대 기본값: `Asia/Seoul`

촬영일이 없는 사진을 월 통계에 넣을지는 미결 ADR-027이다. 초안 스키마는 날짜 미지정 사진을 기간 집계에서 빼고 별도 목록으로 보여 줄 수 있게 `taken_on`을 nullable로 둔다.

## 5. 배포 단위

| 컨테이너 | 역할 |
| --- | --- |
| frontend | Next.js standalone |
| backend | API, 스케줄, 이미지 워커 |
| postgres | 서비스 데이터 |

리버스 프록시와 외부 접속은 별도 서비스일 수 있다. 방식은 미결 ADR-020. 사진 볼륨과 DB 볼륨은 분리한다. 자세한 구성은 [DEPLOYMENT.md](DEPLOYMENT.md).

개발은 Windows PC에서 하고, NAS는 운영과 실기기 확인에 쓴다. 테스트와 프론트 빌드를 NAS 위에서 반복하지 않는다.

## 6. 폴더 구조

구현 착수 시의 목표 구조다. 지금은 만들지 않는다.

```text
couple_recap/
  docs/
  frontend/
    src/
      app/
        (auth)/
          login/
          signup/
          join/
        (main)/
          page.tsx
          memories/
          upload/
          map/
          recaps/
          settings/
        layout.tsx
      features/
        auth/
        home/
        memories/
        photos/
        map/
        recaps/
        settings/
      components/
      lib/
        api/
      stores/
    public/
      manifest.webmanifest
      icons/
  backend/
    src/main/java/com/ourmoments/
      common/
      auth/
      couple/
      anniversary/
      photo/
      memory/
      place/
      highlight/
      recap/
      notification/
    src/main/resources/
      db/migration/
      application.yml
    src/test/java/com/ourmoments/
  docker-compose.yml
  docker-compose.dev.yml
  .env.example
```

백엔드는 Gradle Kotlin DSL을 권한다. 빌드 정의가 짧고 Java 21과 맞다. Maven도 장기 유지에는 문제없다. 구현 시작 때 한 번만 정하면 된다.

각 도메인 패키지 안은 `api`, `application`, `domain`, `infra` 정도로만 나눈다. 레이어를 더 쪼개지 않는다.

프론트의 `features`는 화면 단위 유스케이스, `components`는 버튼·카드·하단 내비게이션처럼 도메인에 덜 묶인 UI다. shadcn 생성 컴포넌트는 `components/ui`에 둔다.

## 7. 설정

비밀과 환경값은 환경 변수다. 코드와 Git에 넣지 않는다. 최소 항목:

- DB URL, 계정, 비밀번호
- 세션 또는 토큰 서명 비밀
- VAPID 공개키와 개인키
- 데이터 루트 경로
- 업로드 크기, 변환 동시성, preview·thumbnail 변 길이
- 역지오코딩 제공자 키. 제공자가 확정된 뒤
- 신뢰할 프록시 호스트. 쿠키 Secure 판단용

업로드 한도와 이미지 변 길이는 운영 중 바꿀 수 있는 값으로 둔다. 초안 제안값은 preview 긴 변 1920, thumbnail 긴 변 480, 변환 동시성 1이다.
