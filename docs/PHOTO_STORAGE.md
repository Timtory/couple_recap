# 사진 저장과 EXIF

상태: 초안  
최종 수정: 2026-12-06

## 1. 디렉터리

환경 변수 `DATA_ROOT` 아래만 사용한다. 요청서 예시는 연·월 폴더를 두었고, 그 형태를 유지한다. **폴더의 연·월은 업로드일이다.** 촬영일을 나중에 고쳐도 파일을 옮기지 않기 위해서다. 앨범의 날짜는 경로가 아니라 `taken_on`이다.

```text
{DATA_ROOT}/
  couples/
    {coupleId}/
      originals/{yyyy}/{mm}/{photoId}.{ext}
      previews/{yyyy}/{mm}/{photoId}.jpg
      thumbnails/{yyyy}/{mm}/{photoId}.webp
      profile/
      recaps/{recapId}/
  backups/
```

`yyyy/mm`은 Asia/Seoul 기준 업로드 시각이다. ADR-036. 파일명은 UUID다. 사용자가 올린 이름은 `original_filename` 컬럼에만 있다. 경로에 `..`, 원본 파일명, 커플 ID 이외의 상위 폴더를 허용하지 않는다.

DB에는 `originals/2026/12/{photoId}.heic`처럼 루트를 뺀 경로만 저장한다. 절대 경로를 바꾸면 `DATA_ROOT`만 바꾼다.

`backups/`는 서비스 계정이 매일 덮어쓰는 작업 폴더가 아니다. 백업 목적지는 [DEPLOYMENT.md](DEPLOYMENT.md)에서 NAS 작업으로 분리한다. 애플리케이션은 이 폴더에 원본을 복사하지 않는다.

## 2. 형식

ADR-026이 확정되었다. JPEG, PNG, WEBP, HEIC를 받고 장당 40MB다.

| 형식 | EXIF | 브라우저 표시 | 초안 권고 |
| --- | --- | --- | --- |
| JPEG | metadata-extractor로 충분 | 가능 | 포함 |
| PNG | 있는 경우만 | 가능 | 포함 |
| WEBP | 있는 경우만 | 가능 | 포함 |
| HEIC/HEIF | metadata-extractor가 Exif 블록을 읽는다. 아이폰 사진 대부분 가능 | 직접 표시는 불안정 | 원본으로 저장하고 preview JPEG를 만들어 표시 |
| GIF | 불필요 | 가능 | 제외 권고 |
| RAW, DNG | 용량과 디코더 부담 | 불가에 가깝다 | 제외 권고 |

HEIC 한계:

- 일부 파일은 제조사 MakerNote에만 정보가 있고 표준 Exif GPS가 없다. 그 경우 촬영일·위치를 비워 사용자 입력으로 넘긴다.
- iOS는 파일 입력에서 HEIC 대신 JPEG를 넘기는 경우가 있다. 서버는 도착한 바이트 기준으로 처리하며, 반드시 원본 HEIC가 올라온다고 가정하지 않는다.
- Live Photo의 MOV는 받지 않는다. 사진 장만 저장한다.
- 변환에는 libheif가 연결된 libvips가 필요하다. 순수 Java 디코더로 HEIC 썸네일을 만들지 않는다.

매직 바이트로 판별한다. 확장자와 MIME 헤더만 믿지 않는다. JPEG `FF D8 FF`, PNG 시그니처, WEBP의 RIFF/WEBP, HEIC의 `ftyp`와 브랜드 `heic`, `heif`, `mif1`, `msf1`을 허용 후보로 둔다. SVG와 HTML은 거절한다. 이미지로 위장한 폴리글랏은 디코딩에 성공하고 가로·세로가 나올 때만 `READY`가 된다.

장당 용량은 40MB다. 삭제한 사진은 30일간 숨긴 뒤 파일과 행을 지운다.

## 3. 업로드 순서

```mermaid
sequenceDiagram
  participant Client
  participant Api as Spring
  participant Disk as NAS
  participant Db as PostgreSQL
  participant Worker as 단일 워커

  Client->>Api: 파일 1장
  Api->>Api: 크기와 매직 바이트 검사, SHA-256
  Api->>Db: 같은 커플의 해시 조회
  alt 이미 있음
    Api-->>Client: 409 기존 photoId
  else 새 파일
    Api->>Disk: temp에 기록 후 fsync
    Api->>Disk: originals로 이동
    Api->>Db: photos STORED와 작업 행 추가
    Api-->>Client: 201
    Worker->>Disk: preview, thumbnail
    Worker->>Db: 메타데이터와 READY
  end
```

한 요청에 여러 장을 묶지 않는다. 실패 재시도 단위가 파일이어야 하고, 프록시 본문 한도를 지키기 쉽다. 여러 장 업로드는 클라이언트가 큐로 보낸다. 동시 전송 수는 2를 제안한다. 서버 변환 동시성은 1이다.

처리 순서:

1. 인증과 커플 확인
2. 크기 초과면 413, 디스크에 쓰지 않음
3. temp 파일로 스트림하며 SHA-256과 매직 바이트 확인
4. 해시가 있으면 temp 삭제 후 409
5. temp를 최종 원본 경로로 원자적 이동
6. DB에 `STORED`와 `DERIVATIVE` 작업, 좌표가 있으면 `GEOCODE` 작업을 같은 트랜잭션으로 추가
7. DB가 실패하면 방금 이동한 원본을 삭제한다. 삭제에 실패하면 고아 파일로 남기고 정합 작업이 수거한다
8. 응답 후에는 워커가 변환한다

워커:

- `locked_at`이 비어 있고 `available_at`이 지난 작업을 하나 잠근다
- preview와 thumbnail 생성, EXIF 저장, 장소 배정 호출
- 성공하면 `READY`
- 실패하면 attempts를 올리고 지수 간격으로 최대 3회
- 서버 시작 시 `RUNNING`이면서 잠금이 15분을 넘긴 작업을 `PENDING`으로 되돌린다

원본 쓰기와 DB 커밋 사이에 프로세스가 죽으면 파일만 남을 수 있다. 매일 정합 작업이 다음을 점검한다.

- DB 경로가 가리키는 파일이 없는 `READY` 사진: 상태를 `FAILED`로 바꾸고 사용자에게 다시 올리게 한다. 자동으로 빈 파일을 만들지 않는다
- DB에 없는 originals 파일: 24시간이 지난 것만 격리 폴더로 옮긴다. 즉시 삭제하지 않는다
- `STORED`가 하루 넘게 `READY`가 되지 않으면 작업을 다시 연다

정합 작업은 삭제보다 표시를 우선한다.

## 4. EXIF에서 저장하는 값

| 항목 | 출처 | 저장 |
| --- | --- | --- |
| 촬영 시각 | DateTimeOriginal, 없으면 Digitized | `taken_at_local`, `taken_on`, source `EXIF` |
| GPS | GPSLatitude, GPSLongitude, 방위 부호 반영 | 위도 경도, source `EXIF` |
| 고도 | GPSAltitude | 있으면 저장 |
| 기기 | Make, Model | 문자열 |
| 방향 | Orientation | 1–8 |
| 크기 | 픽셀 | width, height |
| 용량 | 파일 길이 | byte_size |

Exif의 시간대 오프셋이 있어도 1차에는 벽시계만 쓴다. ADR-011. 오프셋과 벽시계가 모순되는 파일을 위해 원본 Exif는 `exif_json`에 남기되, GPS 필드는 JSON에 중복 저장하지 않는다. GPS는 컬럼 하나면 충분하다.

사용자가 날짜나 위치를 수정하면 source를 `MANUAL`로 바꾼다. 이후 재처리를 해도 EXIF가 수동 값을 덮지 않는다.

위치만 있고 날짜가 없는 경우, 또는 그 반대도 허용한다.

## 5. 파생 파일

제안값 ADR-012.

- preview: 긴 변 1920, JPEG 품질 82, sRGB, 방향 반영, GPS·Exif 제거
- thumbnail: 긴 변 480, WebP, 방향 반영, 메타데이터 제거
- 원본: 바이트 변경 없음

화면과 OS 공유는 preview만 쓴다. 원본 다운로드만 원본을 준다. 원본에는 GPS가 남아 있을 수 있으므로 다운로드 전에 "위치 정보가 포함될 수 있음"을 한 줄 보여 주는 것을 권한다.

색 공간이 없는 파일은 sRGB로 해석한다. CMYK JPEG는 preview 생성 시 sRGB로 바꾼다.

## 6. 해시 중복

SHA-256이 같으면 같은 커플 안에서 중복이다. 메신저가 다시 압축한 파일은 다른 사진으로 본다. 인지적 해시(pHash)는 1차에 넣지 않는다. 오탐이 추억 누락으로 이어지기 때문이다.

다른 커플의 같은 해시는 중복이 아니다. 파일을 커플 간에 공유하지 않는다.

## 7. 캐시와 Service Worker

썸네일과 preview의 URL은 인증 쿠키가 필요하다. Service Worker precache 목록에 넣지 않는다. API JSON도 캐시하지 않는다. 캐시할 대상은 앱 셸, 글꼴, 아이콘뿐이다. [SECURITY.md](SECURITY.md).

브라우저 HTTP 캐시는 `private`으로 둔다. 공유 캐시와 CDN에 사진을 맡기지 않는다.

## 8. 디스크가 가득 찬 경우

업로드 시작 전에 볼륨 여유를 본다. 제안 임계값은 남은 공간 5GB 미만 또는 사용률 95%면 새 업로드를 거절하고 코드 `STORAGE_FULL`을 반환한다. 기존 조회와 리캡 재생은 유지한다. 정확한 임계값은 운영 설정으로 둔다.
