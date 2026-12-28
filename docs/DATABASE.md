# 데이터베이스 설계

상태: 초안  
최종 수정: 2026-12-29

ERD는 요구사항을 반영한 초안이다. 미결 정책은 컬럼을 억지로 확정하지 않고 nullable이나 제약 보류로 남겨 두었다. 구현 마이그레이션은 해당 ADR이 확정된 뒤에 작성한다.

## 1. 설계 원칙

- 기본 키는 UUID. 추측 가능한 일련번호보다 식별자 노출에 여유가 있다. 정렬이 필요하면 구현 시 UUID v7 라이브러리를 검토한다.
- 커플 데이터는 `couple_id`를 가진다. 회원, 초대, 전역 지오코딩 캐시, 알림 문구 템플릿만 예외다.
- 시각은 `timestamptz`이고 UTC로 저장한다. 촬영 벽시계만 `timestamp without time zone`이다. ADR-011.
- 기간 집계의 날짜는 `date`다.
- 생성·수정 시각은 모든 주요 테이블에 둔다.
- 사진과 추억 삭제는 soft delete로 시작한다. 파일 파기와 유예는 ADR-026.
- 사진 바이트는 어떤 테이블에도 넣지 않는다.
- 리캡 통계는 생성 시점 JSON 스냅샷이다. 이후 INSERT로는 갱신하지 않는다.

요청서의 `recap_items`는 별도 테이블로 두지 않는 것을 권한다. 슬라이드는 항상 리캡 단위로 읽고, 스냅샷 안의 배열로 충분하다. ADR-017.

`photo_metadata`는 유지한다. 갤러리 목록이 Exif JSON까지 읽지 않게 하려는 목적이다.

## 2. ERD

### 회원과 커플

```mermaid
erDiagram
  users ||--o{ couple_members : joins
  couples ||--|{ couple_members : has
  couples ||--o{ couple_invitations : issues
  users ||--o{ couple_invitations : creates
  users ||--|| notification_settings : configures
  users ||--o{ push_subscriptions : registers

  users {
    uuid id PK
    string login_id UK
    string password_hash
    string display_name
    string status
  }
  couples {
    uuid id PK
    date relationship_started_on
    string timezone
    int place_group_radius_m
    numeric home_latitude
    numeric home_longitude
  }
  couple_members {
    uuid couple_id PK
    uuid user_id PK
    string nickname
  }
```

가입은 초대 전용이고, 한 사용자는 커플 한 곳에만 속한다. ADR-023. `couple_members.user_id` unique를 둔다.

### 사진, 추억, 장소

```mermaid
erDiagram
  couples ||--o{ photos : owns
  couples ||--o{ memories : owns
  couples ||--o{ places : owns
  photos ||--|| photo_metadata : has
  photos ||--o| places : assigned
  photos ||--o| photo_processing_jobs : queues
  memories ||--o{ memory_photos : includes
  photos ||--o{ memory_photos : appears
  memories ||--o{ memory_places : visits
  places ||--o{ memory_places : hosts
  places ||--o{ visits : logged
  memories ||--o{ memory_tags : tagged
  tags ||--o{ memory_tags : used
  photos ||--o{ photo_likes : liked
  memories ||--o{ memory_likes : liked

  photos {
    uuid id PK
    uuid couple_id FK
    date taken_on
    string content_hash
    string status
  }
  memories {
    uuid id PK
    date memory_date
    uuid cover_photo_id
  }
  places {
    uuid id PK
    numeric latitude
    numeric longitude
  }
  visits {
    uuid id PK
    uuid place_id FK
    date visit_date
  }
```

### 하이라이트, 리캡, 알림

```mermaid
erDiagram
  couples ||--o{ monthly_highlights : summarizes
  couples ||--o{ recaps : archives
  couples ||--o{ daily_memory_picks : picks
  couples ||--o{ anniversaries : celebrates
  users ||--o{ notification_logs : receives
  notification_templates ||--o{ notification_logs : uses
  geocode_cache ||--o{ places : resolves

  recaps {
    uuid id PK
    string recap_type
    int year
    int quarter
    int version
    string status
    jsonb snapshot
  }
  monthly_highlights {
    uuid couple_id PK
    int year PK
    int month PK
    uuid cover_photo_id
  }
```

## 3. 테이블

공통 컬럼 `created_at`, `updated_at`는 아래 표에서 반복하지 않는다. 둘 다 `timestamptz not null`이다.

### users

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| login_id | varchar(30) unique | 아이디. 이메일이 아니다. ADR-022 |
| password_hash | text | Argon2id 제안. ADR-022 |
| display_name | varchar(40) | 계정 표시 이름 |
| status | varchar(20) | `ACTIVE`, `DELETED` |
| deleted_at | timestamptz null | |

이메일 재설정 테이블은 만들지 않는다. ADR-022.

### couples

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | 파일 경로의 coupleId와 같다 |
| display_name | varchar(40) null | 커플 이름. 없으면 UI에서 두 닉네임으로 표시 |
| profile_image_path | text null | 데이터 루트 기준 상대 경로 |
| relationship_started_on | date null | 없으면 D-Day 숨김 |
| timezone | varchar(64) | 기본 `Asia/Seoul` |
| place_group_radius_m | int null | 기본 100. null이면 자동 그룹화를 하지 않는다. ADR-030 |
| home_latitude | numeric(10,7) null | 가장 먼 장소의 기준 |
| home_longitude | numeric(10,7) null | |
| home_label | varchar(80) null | |
| yearly_recap_month | smallint | 기본 12. ADR-031 |
| yearly_recap_day | smallint | 기본 25 |
| yearly_recap_next_year | boolean | true면 다음 해의 그 날짜에 공개. 기본 false |
| recap_audio_path | text null | 커플이 등록한 배경음 상대 경로. null이면 기본 자체 연주곡 |
| recap_audio_mime | varchar(64) null | `audio/mpeg` 또는 `audio/mp4` |

분기 공개일을 커플마다 바꾸려면 나중에 컬럼을 더한다. 1차 기본값은 코드의 확정 규칙(다음 분기 첫날)이고, 설정 UI는 Phase 5에서 연다.

### couple_members

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| couple_id | uuid PK, FK | |
| user_id | uuid PK, FK, unique | 한 사람은 한 커플 |
| nickname | varchar(30) | 본인만 수정하는 호칭. ADR-024 |
| joined_at | timestamptz | |

애플리케이션 불변 조건: 활성 구성원은 최대 2명. DB 체크 제약으로 표현하기 어려우므로 서비스에서 보장하고 테스트한다.

### couple_invitations

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| couple_id | uuid FK | |
| code_hash | char(64) | 원문 코드는 저장하지 않는다 |
| expires_at | timestamptz | |
| max_uses | int | 제안값 1 |
| use_count | int | |
| created_by | uuid FK users | |
| revoked_at | timestamptz null | |

### photos

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | 저장 파일명에도 사용 |
| couple_id | uuid FK | 인덱스 |
| uploaded_by | uuid FK users | 소유권은 커플에 있다. 탈퇴 정책 ADR-033 |
| original_filename | varchar(255) | 표시용. 경로에 쓰지 않는다 |
| content_hash | char(64) | SHA-256 hex |
| byte_size | bigint | |
| mime_type | varchar(64) | 실제 바이트로 판별한 값 |
| original_path | text | 상대 경로 |
| preview_path | text null | |
| thumbnail_path | text null | |
| taken_on | date null | 기간 집계 기준 |
| caption | varchar(500) null | 설명과 한 줄 일기 |
| place_id | uuid null FK | 그룹화 결과 |
| status | varchar(20) | `STORED`, `PROCESSING`, `READY`, `FAILED` |
| deleted_at | timestamptz null | |
| deleted_by | uuid null | |

unique `(couple_id, content_hash)`. 숨김 30일 동안은 해시가 남고, 파기 후 행을 지우면 같은 파일을 다시 올릴 수 있다.

### photo_metadata

`photo_id` PK이자 FK.

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| taken_at_local | timestamp null | 시간대 없음 |
| taken_source | varchar(16) | `EXIF`, `MANUAL`, `NONE` |
| gps_latitude | numeric(10,7) null | |
| gps_longitude | numeric(10,7) null | |
| gps_source | varchar(16) | `EXIF`, `MANUAL`, `NONE` |
| altitude_m | numeric(7,2) null | |
| camera_make | varchar(80) null | |
| camera_model | varchar(80) null | |
| orientation | int null | Exif orientation 1–8 |
| width | int null | |
| height | int null | |
| exif_json | jsonb null | API 응답에 그대로 뿌리지 않는다 |

### photo_processing_jobs

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| photo_id | uuid PK FK | |
| job_type | varchar(32) | `DERIVATIVE`, `GEOCODE` |
| status | varchar(20) | `PENDING`, `RUNNING`, `DONE`, `FAILED` |
| attempts | int | |
| available_at | timestamptz | 재시도 시각 |
| locked_at | timestamptz null | 오래된 잠금은 부팅 시 되돌린다 |
| last_error | varchar(300) null | 민감정보 없이 오류 코드 위주 |

한 사진에 작업이 둘이면 PK를 `(photo_id, job_type)`으로 한다. 초안은 그 복합 키를 기준으로 한다.

### memories

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| couple_id | uuid FK | |
| author_user_id | uuid FK | |
| title | varchar(80) | |
| body | text null | |
| memory_date | date | |
| cover_photo_id | uuid null FK photos | 대표 사진 |
| deleted_at | timestamptz null | |

### memory_photos

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| memory_id | uuid FK | |
| photo_id | uuid FK | |
| position | int | |

unique `photo_id`. 사진 한 장은 추억 하나에만 속한다. PK는 `(memory_id, photo_id)`.

### memory_places

하루의 동선. 같은 장소를 한 추억에 두 번 넣을 일은 드물지만 금지하진 않는다.

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| memory_id | uuid FK | |
| place_id | uuid FK | |
| position | int | |
| note | varchar(200) null | |

### tags, memory_tags

`tags`: id, couple_id, name. unique `(couple_id, lower(name))`.  
`memory_tags`: PK `(memory_id, tag_id)`.

사진 전용 태그는 요구사항에 없어 만들지 않는다.

### photo_likes, memory_likes

PK `(photo_id, user_id)`, `(memory_id, user_id)`. `created_at`만 추가한다.

### places

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| couple_id | uuid FK | |
| name | varchar(120) | 장소명 또는 주소 요약 |
| country_code | varchar(2) null | |
| country_name | varchar(80) null | |
| admin1 | varchar(80) null | 시·도 |
| admin2 | varchar(80) null | 시·군·구 |
| address | varchar(200) null | |
| latitude | numeric(10,7) | 대표 좌표 |
| longitude | numeric(10,7) | |
| source | varchar(16) | `AUTO`, `MANUAL` |
| geocode_cache_id | uuid null | |
| merged_into_place_id | uuid null | 병합 이력 |
| deleted_at | timestamptz null | |

### visits

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| couple_id | uuid FK | 조회 필터용. place의 커플과 같아야 한다 |
| place_id | uuid FK | |
| visit_date | date | |
| unique | (place_id, visit_date) | 사진 여러 장도 방문 1회 |

방문 행은 사진 배정이나, 사진 없는 추억의 장소에서 upsert한다. 사진을 지워도 같은 날 다른 근거나 추억이 남아 있으면 방문을 유지한다. 근거가 모두 사라지면 방문 행을 지운다.

### geocode_cache

커플 키가 없다. NAS 안의 전역 캐시다. 같은 좌표를 두 번 외부에 보내지 않기 위한 테이블이다.

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| provider | varchar(32) | |
| latitude_key | numeric(8,4) | 소수 4자리 반올림. 약 11m |
| longitude_key | numeric(8,4) | |
| country_code, country_name, admin1, admin2 | | |
| address | varchar(200) null | |
| place_name | varchar(120) null | |
| raw_json | jsonb | 로그로 출력하지 않는다 |
| fetched_at | timestamptz | |

unique `(provider, latitude_key, longitude_key)`.

### anniversaries

자동 100일·주년은 저장하지 않는다.

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| couple_id | uuid FK | |
| kind | varchar(16) | `BIRTHDAY`, `CUSTOM` |
| title | varchar(40) | |
| recurrence | varchar(16) | `YEARLY`, `ONCE` |
| month | smallint null | 매년 |
| day | smallint null | |
| occurs_on | date null | 일회성 |
| subject_user_id | uuid null | 생일의 주인공 |
| notify_enabled | boolean | |

### monthly_highlights

PK `(couple_id, year, month)`.

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| cover_photo_id | uuid null | 사용자가 고정한 표지 |
| cover_selected_by_user | boolean | true면 자동 갱신하지 않음 |
| cached_stats | jsonb null | 재계산 가능한 캐시 |
| refreshed_at | timestamptz null | |

### daily_memory_picks

PK `(couple_id, pick_date, slot)`.

`slot`: `RANDOM`, `LAST_YEAR_TODAY`, `LAST_YEAR_MONTH`, `SAME_SEASON`.  
`photo_id`, `memory_id`는 둘 중 하나만 채운다. 후보가 없으면 행을 만들지 않고 API가 빈 카드로 응답한다.

### recaps

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| couple_id | uuid FK | |
| recap_type | varchar(16) | `QUARTERLY`, `YEARLY` |
| year | int | |
| quarter | smallint null | 연말은 null |
| period_start | date | |
| period_end | date | |
| cutoff_on | date | 실제 집계에 포함된 마지막 날짜 |
| partial | boolean | 기간 종료 전 공개이면 true |
| publish_on | date | 이 날짜부터 조회 가능 |
| status | varchar(20) | `SCHEDULED`, `GENERATING`, `READY`, `FAILED` |
| version | int | 1부터 |
| is_current | boolean | 보관함이 보여 주는 버전 |
| snapshot | jsonb | 통계와 슬라이드 |
| schema_version | int | 스냅샷 형식 |
| generated_at | timestamptz null | |
| error_message | varchar(300) null | |
| triggered_by | varchar(16) | `SCHEDULER`, `USER` |

unique `(couple_id, recap_type, year, quarter, version)`.  
partial unique: 같은 기간의 `is_current = true`는 하나.

### push_subscriptions

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| user_id | uuid FK | |
| endpoint | text unique | |
| p256dh | text | |
| auth_key | text | |
| user_agent | varchar(200) null | |
| failure_count | int | |
| last_success_at | timestamptz null | |
| expired_at | timestamptz null | HTTP 404 또는 410이면 채운다 |

### notification_settings

`user_id` PK.

| 컬럼 | 기본 제안 | 알림 |
| --- | --- | --- |
| weekend_reminder | true | 토·일 21:00 |
| weekend_skip_if_recorded | false | 생략 옵션. 기준은 ADR-029 |
| anniversary_week_before | true | 7일 전 |
| anniversary_day | true | 당일 |
| recap_published | true | 분기·연말 |
| random_memory | false | 기본은 끄기 제안 |

### notification_templates

id, category, body, enabled. category는 `WEEKEND`, `ANNIVERSARY_WEEK`, `ANNIVERSARY_DAY`, `RECAP`, `RANDOM`. 주말 문구는 Flyway 시드로 요청서의 네 문장을 넣는다.

### notification_logs

| 컬럼 | 타입 | 설명 |
| --- | --- | --- |
| id | uuid PK | |
| user_id | uuid FK | |
| category | varchar(32) | |
| dedupe_key | varchar(160) unique | 예: `weekend:userId:2026-12-06` |
| status | varchar(16) | `PENDING`, `SENT`, `FAILED`, `SKIPPED` |
| scheduled_for | timestamptz | |
| sent_at | timestamptz null | |
| retry_count | int | |
| error_code | varchar(64) null | |

발송 전에 PENDING 행을 unique insert해 중복 실행을 막는다.

## 4. 인덱스

- `photos (couple_id, taken_on desc, id desc)` where `deleted_at is null and status = 'READY'`
- `photos (couple_id, place_id)` where `deleted_at is null`
- `photos (couple_id, uploaded_by, uploaded_at)`
- `memories (couple_id, memory_date desc)` where `deleted_at is null`
- `visits (couple_id, visit_date)`
- `places (couple_id)` 및 좌표. 장소 수가 적으면 `earth_distance` 순차 비교로 시작하고, 느리면 표현식 인덱스를 추가한다
- `recaps (couple_id, year, recap_type, publish_on)`
- `notification_logs (status, scheduled_for)` where `status in ('PENDING','FAILED')`
- `photo_processing_jobs (status, available_at)`

좋아요 정렬은 `photo_likes`를 사진 단위로 count한다. 사진이 많아지면 `photos.like_count` 비정규화 컬럼을 Phase 6에서 검토한다. 1차에는 넣지 않는다.

## 5. 집계 정의

리캡과 하이라이트가 같은 정의를 공유한다.

| 지표 | 정의 |
| --- | --- |
| 사진 수 | `status = READY`, 삭제 아님, `taken_on`이 기간 안 |
| 데이트 일수 | 삭제되지 않은 추억의 `memory_date` distinct 수 |
| 방문 장소 수 | 기간 안 `visits`의 distinct `place_id` |
| 지역 수 | ADR-030. 한국은 국가+시·도+시·군·구, 해외는 국가+admin1 |
| 새 장소 | 그 장소의 가장 이른 `visit_date`가 기간 안 |
| 가장 자주 간 장소 | 기간 안 방문 행 수. 동률이면 최근 방문일 |
| 가장 먼 장소 | 기준 위치와의 대권 거리 최대. 기준 없으면 계산하지 않음 |
| 좋아요가 많은 사진 | 기간 사진 중 like 수. 동률이면 촬영 시각이 늦은 순 |
| 함께 좋아요 | 생성 시점의 활성 구성원 모두가 좋아요한 사진 |
| 작년 비교 | 전년도 같은 지표. 데이터가 없으면 비교 슬라이드를 만들지 않음 |

촬영일이 없는 사진은 업로드일이 속한 기간의 사진 수에 들어간다. 데이트 일수에는 들어가지 않는다. ADR-027.

하이라이트의 "주요 추억" 제안: 그 달 추억을 연결된 사진 수, 좋아요, 날짜 순으로 최대 3개.

## 6. 삭제와 참조

- 사진 soft delete: 앨범, 지도 마커, 하이라이트 캐시에서 제외. 표지로 쓰인 경우 표지를 비우고 자동 규칙으로 다시 고른다. 사용자가 고정한 표지면 비운 뒤 다시 고르게 한다.
- 리캡 스냅샷의 사진 ID는 렌더 시 삭제 여부를 확인한다. 집계 숫자는 유지한다. ADR-028.
- 하드 삭제: 파일 삭제 후 경로를 비우고, 스냅샷의 해당 사진 ID를 제거한다. 집계 숫자 정책이 정해지기 전에는 하드 삭제를 구현하지 않는다.
- 회원 탈퇴는 ADR-033 전에 구현하지 않는다. 스키마는 사진을 커플 소유로 보게 되어 있다.

## 7. Flyway

구현 시 `V1__init.sql`부터 순서대로 추가한다. 이미 적용된 마이그레이션은 수정하지 않는다. 시드 문구는 반복 가능한 별도 마이그레이션으로 넣는다.
