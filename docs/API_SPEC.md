# REST API 명세

상태: 초안  
최종 수정: 2026-12-29

기준 경로는 `/api/v1`이다. 버전 접두사는 10년 동안 응답을 바꿀 때 이전 클라이언트를 남기기 위한 제안이다. ADR-018대로 브라우저는 같은 호스트의 `/api`로 호출한다.

인증은 ADR-022대로 세션 쿠키다. 가입은 ADR-023대로 초대 전용이다.

## 1. 공통 규약

인증이 필요한 요청은 세션 쿠키를 포함한다. 상태 변경에는 CSRF 토큰 헤더가 필요하다. ADR-022.

성공 본문은 JSON이다. 파일 응답만 바이너리다.

목록:

```json
{
  "items": [],
  "nextCursor": null
}
```

오류:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "입력값을 확인해 주세요.",
  "fields": [{ "name": "title", "message": "제목을 입력해 주세요." }]
}
```

| HTTP | code 예 | 상황 |
| --- | --- | --- |
| 400 | VALIDATION_ERROR | 형식, 길이, 날짜 오류 |
| 401 | UNAUTHENTICATED | 로그인 필요 |
| 404 | NOT_FOUND | 없거나 다른 커플의 자원 |
| 409 | DUPLICATE_PHOTO, CONFLICT | 해시 중복, 상태 충돌 |
| 413 | PAYLOAD_TOO_LARGE | 용량 초과. 한도는 ADR-026 |
| 415 | UNSUPPORTED_MEDIA | 허용하지 않은 파일 |
| 429 | TOO_MANY_REQUESTS | 로그인 시도 과다 |

다른 커플의 자원은 403 대신 404다. 날짜·시간은 API에서 ISO-8601로 주고받는다. `takenAtLocal`은 오프셋 없는 `2026-05-02T18:40:00`이다. `memoryDate`와 `takenOn`은 `2026-05-02`다.

OpenAPI 문서는 구현 시 백엔드에서 생성한다. 이 표가 그 계약의 초안이다.

## 2. 인증과 계정

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/auth/signup` | 사용자가 없으면 `loginId`, `password`, `displayName`. 이미 있으면 `invitationCode`가 필수 |
| POST | `/auth/login` | `loginId`, `password`. 성공 시 세션 쿠키 |
| POST | `/auth/logout` | 현재 세션 폐기 |
| GET | `/auth/me` | 사용자, 소속 커플 요약, CSRF 토큰 |
| PATCH | `/users/me` | 표시 이름, 본인 닉네임 |
| PUT | `/users/me/password` | 현재 비밀번호와 새 비밀번호 |

첫 가입에 초대 코드를 요구하지 않는다. 계정이 생긴 뒤의 가입에 코드가 없으면 거절한다. 코드가 유효하면 그 커플의 구성원으로 가입을 마친다. 이미 커플에 속한 계정은 다른 커플을 만들거나 다른 초대에 들어가지 못한다. ADR-023. 이메일 재설정 API는 없다.

## 3. 커플과 초대

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/couples` | 이름, 시작일. 아직 커플이 없는 사용자 |
| GET | `/couples/current` | 프로필, 구성원, 시작일, 기준 위치, 반경 |
| PATCH | `/couples/current` | 위 필드의 수정 |
| POST | `/couples/current/profile-image` | 커플 이미지 multipart |
| POST | `/couples/current/invitations` | 코드 원문을 이 응답에서만 반환 |
| DELETE | `/couples/current/invitations/{id}` | 초대 취소 |

닉네임은 `PATCH /users/me`에서 본인 것만 바꾼다. ADR-024.

`GET /couples/current` 응답 예:

```json
{
  "id": "0d3b1c0e-4d2a-7c1e-9f0a-6b2e4a1c8d90",
  "displayName": null,
  "relationshipStartedOn": "2026-01-01",
  "daysTogether": 340,
  "timezone": "Asia/Seoul",
  "placeGroupRadiusMeters": 100,
  "home": null,
  "members": [
    { "userId": "…", "nickname": "하늘", "displayName": "하늘" }
  ]
}
```

`daysTogether`는 ADR-025대로 시작일 당일을 1로 센다. 위 값은 오늘이 2026-12-06이고 시작일이 2026-01-01일 때의 340일이다. 시작일이 없으면 null이다.

## 4. 기념일

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/anniversaries/upcoming?limit=5` | 자동 기념일과 저장 기념일을 합쳐 가까운 순 |
| GET | `/anniversaries` | 생일·사용자 지정 목록 |
| POST | `/anniversaries` | 생성 |
| PATCH | `/anniversaries/{id}` | 수정 |
| DELETE | `/anniversaries/{id}` | 삭제 |

자동 기념일은 시작일이 있을 때만 계산한다. 응답 항목:

```json
{
  "source": "SYSTEM",
  "kind": "DAY_COUNT",
  "title": "100일",
  "occursOn": "2024-06-09",
  "daysUntil": 12
}
```

저장 기념일은 `source: "CUSTOM"`이다. 자동 주년의 `occursOn`은 ADR-025를 따른다. 2월 29일 시작의 평년 주년은 2월 28일이다.

## 5. 사진

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| POST | `/photos` | multipart 파일 1장. 선택 필드 `takenOn`, `caption`, `latitude`, `longitude` |
| GET | `/photos` | 커서 목록 |
| GET | `/photos/{id}` | 상세, 메타데이터, 좋아요 수, 내가 눌렀는지 |
| PATCH | `/photos/{id}` | 설명, 촬영일, 위치. 위치를 지우면 `placeId`를 비운다 |
| DELETE | `/photos/{id}` | 30일 숨김 |
| POST | `/photos/{id}/restore` | 숨김 30일 안에 복구 |
| GET | `/photos/{id}/files/{variant}` | `thumbnail`, `preview`, `original` |
| POST | `/photos/{id}/likes` | 좋아요 |
| DELETE | `/photos/{id}/likes` | 좋아요 취소 |
| POST | `/photos/{id}/processing/retry` | `FAILED`일 때만 |

`GET /photos` 쿼리: `cursor`, `limit` 기본 30 최대 60, `from`, `to`, `year`, `month`, `quarter`, `placeId`, `tagId`, `uploadedBy`, `liked`, `undated`.

정렬은 `takenOn desc`, 같은 날이면 `takenAtLocal desc`, 날짜가 없으면 맨 뒤다.

업로드 성공 `201`:

```json
{
  "id": "…",
  "status": "STORED",
  "duplicate": false
}
```

같은 해시면 `409`와 기존 `photoId`. 처리가 끝나면 `status`가 `READY`다. 클라이언트는 진행 중 목록을 폴링하거나 업로드 화면에서 `GET /photos/{id}`를 다시 호출한다.

파일 응답 헤더:

- `Cache-Control: private, max-age=31536000, immutable`는 파생 파일에만
- 원본은 `private, no-store`에 가깝게 짧게
- `Content-Disposition`에 사용자가 올린 파일명. 경로 문자는 제거
- `X-Content-Type-Options: nosniff`

## 6. 추억, 태그, 검색

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/memories` | `from`, `to`, `tagId`, `cursor` |
| POST | `/memories` | 제목, 날짜, 본문, 장소 ID 배열, 사진 ID 배열, 표지, 태그 이름 |
| GET | `/memories/{id}` | 상세 |
| PATCH | `/memories/{id}` | 수정 |
| DELETE | `/memories/{id}` | soft delete |
| PUT | `/memories/{id}/photos` | 사진 순서 전체 교체 |
| POST | `/memories/{id}/likes` | 좋아요 |
| DELETE | `/memories/{id}/likes` | 취소 |
| GET | `/tags` | 커플 태그 |
| GET | `/calendar?from&to` | 날짜별 추억 수와 대표 thumbnail |
| GET | `/search?q&limit` | 추억, 사진 설명, 장소, 태그 |

사진이 다른 커플이거나 이미 다른 추억에 연결되어 있으면 404 또는 409다. 한 장당 추억 하나 제약이 제안 ADR이며, 거절 시 코드는 `PHOTO_ALREADY_LINKED`다.

검색은 PostgreSQL `ILIKE`와 태그 완전 일치로 시작한다. 별도 검색 엔진은 두지 않는다. 사진 3만 장 규모에서 제목·설명 검색은 인덱스가 없어도 2명 사용에는 충분하다. 느려지면 `pg_trgm`을 추가한다.

## 7. 홈, 하이라이트, 랜덤

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/home` | 프로필 요약, D-Day, 다음 기념일, 최근 사진, 이번 달 지표, 랜덤 카드, 다음 리캡 공개일 |
| GET | `/highlights/{year}/{month}` | 월간 지표와 표지 |
| PUT | `/highlights/{year}/{month}/cover` | `{ "photoId": "…" }` 또는 null이면 자동 |
| GET | `/picks/today` | 오늘 시드의 랜덤, 작년 오늘, 1년 전 이번 달, 같은 계절 |

홈은 화면 첫 진입용 묶음이다. 숫자가 필요하면 개별 API를 다시 호출하지 않아도 되게 같은 정의를 쓴다. [DATABASE.md](DATABASE.md) 5절.

## 8. 장소와 지도

제공자 키는 서버에만 둔다. 브라우저용 지도 타일 설정이 필요하면 공개 가능한 타일 URL 템플릿만 `GET /map/config`로 준다. 비밀 키는 내려가지 않는다.

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/map/config` | 국내·해외 제공자, 공개 카카오 JS 키 또는 null, MapLibre 스타일 URL, 속성, 타일 안내, 한반도 범위. ADR-021 |
| GET | `/places?from&to&year&quarter&month` | 마커. 사진마다 마커를 만들지 않는다 |
| GET | `/places/{id}` | 방문 횟수, 첫 방문일, 최근 방문일, 주소 |
| GET | `/places/{id}/photos` | 그 장소 사진 커서 |
| PATCH | `/places/{id}` | 이름, 좌표, 주소, 행정구역 수정. 좌표를 고치면 출처는 MANUAL |
| POST | `/places/merge` | `{ "sourceId", "targetId" }` |
| POST | `/places/regroup` | 현재 반경으로 자동 장소를 다시 묶는다. 반경 저장만으로는 실행되지 않는다 |
| GET | `/place-stats?from&to&year&quarter&month` | 장소 수, 방문 수, 지역 수, 최다 장소·지역, 최초 최대 5곳, 최장 거리 |

`GET /places` 항목에는 대표 thumbnail ID, 좌표, 방문 횟수, 최근 방문일만 넣어 목록을 가볍게 한다. 클러스터링은 클라이언트가 한다. 서버가 화면 영역마다 클러스터 API를 제공하지 않는다. 기간 필터는 그 기간에 방문이 있는 장소만 보여 준다. 전체 기간은 방문이 없어도 사진이나 추억이 남은 장소를 포함한다.

통계의 지역 단위와 반경은 ADR-030이다. 기준 위치가 없으면 `farthest`는 null이다. 다른 커플의 장소 ID는 404다.

## 9. 리캡

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/recaps` | 연도별 보관함. 공개일 전 항목은 잠금 메타데이터만 |
| GET | `/recaps/next` | 다음 공개일, 현재 분기 진행 수치 |
| GET | `/recaps/{id}` | 공개일이 지났고 `READY`일 때만 스냅샷 |
| POST | `/recaps/{id}/regenerate` | 새 버전 생성 요청. 이전 버전은 남긴다. ADR-031 |
| GET | `/recaps/{id}/versions` | 같은 기간의 이전 버전 목록 |
| GET | `/recap-policy` | 연말 공개월일. 기본 12월 25일 |
| PUT | `/recap-policy` | 변경. 이미 생성된 스냅샷의 내용은 바꾸지 않는다 |
| GET | `/recap-audio` | 커플이 등록한 배경음. 없으면 기본 자체 연주곡 |
| POST | `/recap-audio` | MP3 또는 AAC. `licenseConfirmed=true` 필요 |
| DELETE | `/recap-audio` | 배경음 삭제 |

잠긴 리캡의 `GET`은 스냅샷 없이 `423`과 코드 `RECAP_LOCKED`, `publishOn`만 준다. 존재하지 않으면 404다.

현재 분기 진행 수치는 스냅샷이 아니라 실시간 집계다. 리캡 본문과 섞이지 않게 `/recaps/next`에만 둔다.

## 10. 알림

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/notification-settings` | 내 설정 |
| PUT | `/notification-settings` | 종류별 on/off |
| POST | `/push-subscriptions` | 브라우저 PushSubscription JSON |
| DELETE | `/push-subscriptions` | 현재 endpoint 해제 |
| POST | `/push-subscriptions/test` | 로그인 사용자에게만 테스트 1회 |

구독 본문의 `endpoint`, `keys.p256dh`, `keys.auth`를 저장한다. 이 값을 로그에 남기지 않는다.

알림 payload는 최소다.

```json
{
  "title": "Our Moments",
  "body": "오늘 함께한 순간을 사진으로 남겨볼까요?",
  "url": "/upload"
}
```

기념일은 `/settings/anniversaries` 또는 홈, 리캡은 `/recaps/{id}`로 연다.

## 11. 저장 공간과 개인정보

정책 ADR-026, ADR-033이 확정된 뒤 구현한다. 경로 초안만 예약한다.

| 메서드 | 경로 | 설명 |
| --- | --- | --- |
| GET | `/storage` | 원본·파생·DB 사용량 |
| DELETE | `/users/me` | 계정 삭제. 동작은 ADR-033 |
| POST | `/privacy/erase-photo/{id}` | 파일까지 지우는 강한 삭제. ADR-028 |

관리자 전용 공개 API는 만들지 않는다. 백업은 NAS 작업이다.

## 12. 헬스

`GET /actuator/health`는 프록시에서 공개하지 않는다. Compose healthcheck만 내부 포트로 호출한다.
