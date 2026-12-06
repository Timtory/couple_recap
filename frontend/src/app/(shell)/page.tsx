import Link from "next/link";
import { Card } from "@/components/ui";
import { fetchHome } from "@/lib/server-api";

const pickLabel: Record<string, string> = {
  RANDOM: "오늘의 사진",
  LAST_YEAR_TODAY: "작년 오늘",
  LAST_YEAR_MONTH: "1년 전 이번 달",
  SAME_SEASON: "같은 계절",
};

export default async function HomePage() {
  const home = await fetchHome();
  const couple = home?.couple;
  const next = home?.nextAnniversary;
  const names = couple?.members.map((member) => member.nickname).join(" · ");
  const stats = home?.monthStats;

  return (
    <main className="space-y-4 px-5 py-6">
      <Card>
        <Link href="/settings" className="block">
          {couple?.hasProfileImage ? (
            // eslint-disable-next-line @next/next/no-img-element
            <img src="/api/v1/couples/current/profile-image" alt="" className="mb-4 h-16 w-16 rounded-full object-cover" />
          ) : null}
          <p className="text-sm text-[var(--muted)]">{couple?.displayName ?? "우리"}</p>
          <h1 className="mt-1 text-2xl font-semibold">{names}</h1>
          {couple?.daysTogether != null ? (
            <p className="mt-4 text-5xl font-semibold tracking-tight text-[var(--accent)]">{couple.daysTogether}</p>
          ) : null}
          {couple?.daysTogether != null ? <p className="text-sm text-[var(--muted)]">함께한 날 · 사귄 당일이 1일</p> : null}
          {couple?.daysUntilStart != null ? <p className="mt-4 text-lg">시작까지 {couple.daysUntilStart}일</p> : null}
          {couple?.relationshipStartedOn == null ? (
            <p className="mt-4">
              사귀기 시작한 날을 입력해 주세요. <span className="text-[var(--accent)]">설정으로 이동</span>
            </p>
          ) : null}
        </Link>
      </Card>
      {next ? (
        <Card>
          <p className="text-sm text-[var(--muted)]">다가오는 기념일</p>
          <h2 className="mt-1 text-xl font-semibold">{next.title}</h2>
          <p className="mt-2 text-sm">
            {next.daysUntil === 0 ? "오늘" : `${next.daysUntil}일 남음`} · {next.occursOn}
          </p>
        </Card>
      ) : null}
      {stats ? (
        <Card>
          <p className="text-sm text-[var(--muted)]">
            {stats.year}년 {stats.month}월
          </p>
          <div className="mt-3 grid grid-cols-3 gap-3 text-center">
            <div>
              <p className="text-2xl font-semibold">{stats.dateCount}</p>
              <p className="text-sm text-[var(--muted)]">데이트</p>
            </div>
            <div>
              <p className="text-2xl font-semibold">{stats.photoCount}</p>
              <p className="text-sm text-[var(--muted)]">사진</p>
            </div>
            <div>
              <p className="text-2xl font-semibold">{stats.placeCount}</p>
              <p className="text-sm text-[var(--muted)]">장소</p>
            </div>
          </div>
          <p className="mt-3 text-sm text-[var(--muted)]">
            지난달 데이트 {stats.previousDateCount} · 사진 {stats.previousPhotoCount}
          </p>
          {stats.coverPhotoId ? (
            <Link href={`/photos/${stats.coverPhotoId}`} className="mt-4 block">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={`/api/v1/photos/${stats.coverPhotoId}/files/preview`}
                alt="이번 달 표지"
                className="h-48 w-full rounded-[16px] object-cover"
              />
              <p className="mt-2 text-sm text-[var(--muted)]">{stats.coverPinned ? "고정한 표지" : "이번 달 표지"}</p>
            </Link>
          ) : null}
        </Card>
      ) : null}
      {home && home.recentPhotos.length > 0 ? (
        <section>
          <div className="mb-2 flex items-center justify-between">
            <h2 className="font-semibold">최근 사진</h2>
            <Link href="/memories" className="text-sm text-[var(--accent)]">
              전체
            </Link>
          </div>
          <div className="flex gap-3 overflow-x-auto pb-1">
            {home.recentPhotos.map((photo) => (
              <Link key={photo.id} href={`/photos/${photo.id}`} className="shrink-0">
                {photo.hasThumbnail ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img
                    src={`/api/v1/photos/${photo.id}/files/thumbnail`}
                    alt={photo.caption ?? "사진"}
                    className="h-28 w-28 rounded-[16px] object-cover"
                  />
                ) : (
                  <span className="flex h-28 w-28 items-center justify-center rounded-[16px] bg-[var(--card)] text-sm">준비 중</span>
                )}
              </Link>
            ))}
          </div>
        </section>
      ) : null}
      {home && home.picks.length > 0 ? (
        <section className="space-y-3">
          {home.picks.map((pick) => (
            <Link key={pick.slot} href={`/photos/${pick.photoId}`} className="block">
              <Card>
                <p className="text-sm text-[var(--muted)]">{pickLabel[pick.slot] ?? pick.slot}</p>
                {pick.takenOn ? <p className="mt-1 text-sm">{pick.takenOn}</p> : null}
                {/* eslint-disable-next-line @next/next/no-img-element */}
                <img
                  src={`/api/v1/photos/${pick.photoId}/files/thumbnail`}
                  alt={pick.caption ?? "추억 사진"}
                  className="mt-3 h-44 w-full rounded-[16px] object-cover"
                />
              </Card>
            </Link>
          ))}
        </section>
      ) : null}
      <Link href="/upload" className="inline-flex text-[var(--accent)]">
        사진 올리기
      </Link>
    </main>
  );
}
