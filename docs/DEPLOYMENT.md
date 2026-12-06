# NAS 배포와 용량

상태: 초안  
최종 수정: 2026-12-06

Compose 파일은 구현 단계에서 작성한다. 여기에는 그 파일이 따라야 할 구조만 적는다.

## 1. 하드웨어 가정

- 모델: Synology DS224+
- CPU: Intel Celeron J4125 4코어. 기본 사양으로 가정
- RAM: 18GB. 사용자 환경
- 디스크: 2베이. 실제 용량은 장착 드라이브에 따름
- 컨테이너 런타임: Container Manager

J4125는 사진 3만 장의 보관과 조회에는 충분하고, 동시에 여러 장을 HEIC 변환하거나 지도 타일 서버를 같이 돌리기에는 좁다. 변환 동시성 1과 외부 타일 또는 단일 PMTiles가 그 한계에 맞춘 선택이다.

## 2. 컨테이너

| 서비스 | 역할 | 메모리 상한 제안 | CPU 제안 |
| --- | --- | --- | --- |
| postgres | 데이터 | 1GB | 1코어 상당 |
| backend | API, 스케줄, libvips | 1536MB | 2코어 상당 |
| frontend | Next.js standalone | 384MB | 0.5코어 상당 |

합계 약 3GB다. 나머지 RAM은 DSM, 파일 캐시, 다른 패키지에 남긴다. 백엔드 힙은 `-Xmx768m` 정도로 두고, 나머지 여유는 libvips 네이티브 메모리다. 힙을 컨테이너 한도까지 채우지 않는다.

재시작 정책은 `unless-stopped`다. NAS 재부팅 후 Container Manager가 프로젝트를 자동으로 올리게 한다.

Healthcheck:

- postgres: `pg_isready`
- backend: 내부 `/actuator/health`
- frontend: 자체 루트 HTTP

backend는 postgres가 healthy인 뒤에 시작한다. Flyway는 애플리케이션 시작 시 적용한다.

사진 볼륨과 DB 데이터 디렉터리는 다른 호스트 경로에 마운트한다.

```text
/volume1/our-moments/photos   -> backend /data
/volume1/our-moments/postgres -> postgres /var/lib/postgresql/data
```

실제 볼륨 이름은 사용자의 저장소 구성에 맞춘다. 사진 폴더와 DB 폴더를 하나로 합치지 않는다.

컨테이너가 공유 폴더에 쓰려면 Synology 사용자와 UID/GID를 맞춘다. 권한 불일치는 이 장비에서 업로드 실패의 가장 흔한 원인이다. 구현 시 `.env`의 `PUID`, `PGID`로 맞추는 방식을 문서화한다.

프록시와 터널은 ADR-020 결정 뒤에 서비스를 추가한다. 결정 전에는 backend를 호스트 공개 포트에 바인딩하지 않고, 개발 PC의 localhost 포워딩으로만 확인한다.

같은 출처 배치 ADR-018:

- `/api`는 backend
- 그 외는 frontend
- `/actuator`는 외부로 열지 않음
- 업로드 본문 한도는 장당 사진 한도보다 약간 크게. ADR-026의 용량이 정해진 뒤 숫자로 고정

## 3. 환경 분리

| | 개발 PC | NAS |
| --- | --- | --- |
| UI | `pnpm dev` | frontend 이미지 |
| API | Spring 로컬 실행 | backend 이미지 |
| DB | Compose의 postgres만, 또는 로컬 postgres | 운영 postgres |
| 사진 | 임시 디렉터리 | `/volume1/our-moments/photos` |

운영 DB를 개발 PC에서 직접 바라보지 않는다. 운영 사진 폴더를 개발 컨테이너에 마운트하지 않는다.

이미지 태그는 `latest`로 운영하지 않는다. 빌드 날짜나 Git 리비전을 태그로 고정한다.

## 4. 용량 추정

가정은 계획용이다. 실제 촬영량으로 바꿔야 한다.

- 10년, 주 5장, 약 2,600장/년, 약 26,000장
- 원본 평균 4MB면 약 104GB
- preview 250KB면 약 7GB
- thumbnail 40KB면 약 1GB
- PostgreSQL은 1GB 안쪽
- 여유와 여행 시즌을 포함해 사진 볼륨 300GB 이상을 권한다

장당 원본이 10MB에 가깝고 주 20장이면 10년에 1TB를 넘는다. 드라이브를 고르기 전에 최근 한 달 촬영량을 이 식에 넣어 보면 된다.

```text
10년 원본 GB ≈ 하루 평균 장수 × 365 × 10 × 장당 MB / 1024
```

파생 파일은 원본의 10% 안쪽으로 보는 것이 위 가정과 맞다.

사용률 80%에서 설정 화면에 안내하고, 95% 또는 남은 공간 5GB 미만에서 새 업로드를 거절한다. [PHOTO_STORAGE.md](PHOTO_STORAGE.md). 거절 중에도 열람은 된다.

## 5. 백업

애플리케이션이 백업 완결을 책임지지 않는다. NAS 작업과 덤프 스크립트를 함께 둔다.

매일:

- `pg_dump` 사용자 정의 형식으로 DB 덤프. 사진 볼륨 밖, 또는 덤프 전용 폴더
- 사진 볼륨은 Hyper Backup 또는 동등한 복제로 USB. ADR-035가 미결이므로 USB는 권고안이다

유지 기간 제안값은 덤프 30일, 사진 복제본은 USB 용량이 허용하는 최신본과 주간본이다.

스냅샷은 실수로 지운 파일을 당일에 되돌리는 용도다. 디스크 고장용 백업으로 치지 않는다.

복구 순서:

1. 빈 postgres 볼륨에 덤프 복원
2. 사진 폴더를 `DATA_ROOT`에 복원
3. 애플리케이션 시작 후 정합 작업으로 DB 경로와 파일 차이를 목록화
4. 샘플 사진 열람, 로그인, 최신 리캡 재생을 확인

복구 리허설은 Phase 6의 완료 조건이다. 문서로만 남기지 않는다.

백업에도 원본 GPS와 세션이 들어 있다. USB는 암호화한다. 암호화하지 않은 공유 폴더에 덤프를 두지 않는다.

## 6. 로그와 시간

컨테이너 로그는 json 파일 드라이버로 크기 10MB, 파일 3개를 제안한다. 애플리케이션 로그 레벨 기본은 info이고, 사진 본문과 좌표는 어떤 레벨에도 남기지 않는다. [SECURITY.md](SECURITY.md).

DSM과 컨테이너의 NTP를 켠다. 스케줄은 서울 벽시계를 믿는다. NAS 시계가 몇 시간 어긋나면 주말 알림과 리캡 공개일이 밀린다.

PostgreSQL `shared_buffers`는 256MB를 제안한다. 사진 파일 캐시는 DB가 아니라 DSM 페이지 캐시에 맡긴다.

## 7. 네트워크

ADR-020 선택별 추가 구성:

- Tailscale: NAS 패키지 또는 컨테이너. 사진 포트는 테일넷 안에서만 연다. 공유기 포트포워드는 하지 않는다
- Cloudflare Tunnel: `cloudflared` 컨테이너. 사진 응답 캐시 규칙 없음. 터널 토큰은 env
- 포트포워드: DSM 역방향 프록시와 Let's Encrypt. 443만 열고, DSM 관리 포트는 인터넷에 열지 않는다. 자동 차단과 계정 잠금을 켠다

어떤 방식이든 관리자 DSM 화면과 Our Moments를 같은 공개 호스트에 섞지 않는다.

개발 중 자체 서명 인증서로 쿠키를 시험하지 말고, 로컬은 HTTP와 Secure 쿠키 예외 프로필을 분리한다. 운영 프로필은 Secure 쿠키만 허용한다.
