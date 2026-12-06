import Link from "next/link";
import { Card } from "@/components/ui";
import { fetchCouple, fetchUpcoming } from "@/lib/server-api";

export default async function HomePage() {
  const couple = await fetchCouple();
  const upcoming = (await fetchUpcoming()) ?? [];
  const next = upcoming[0];
  const names = couple?.members.map((member) => member.nickname).join(" · ");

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
          {couple?.daysUntilStart != null ? (
            <p className="mt-4 text-lg">시작까지 {couple.daysUntilStart}일</p>
          ) : null}
          {couple?.relationshipStartedOn == null ? (
            <p className="mt-4">
              사귀기 시작한 날을 입력해 주세요.{" "}
              <span className="text-[var(--accent)]">설정으로 이동</span>
            </p>
          ) : null}
        </Link>
      </Card>
      {next ? (
        <Card>
          <p className="text-sm text-[var(--muted)]">다가오는 기념일</p>
          <h2 className="mt-1 text-xl font-semibold">{next.title}</h2>
          <p className="mt-2 text-sm">{next.daysUntil === 0 ? "오늘" : `${next.daysUntil}일 남음`} · {next.occursOn}</p>
        </Card>
      ) : null}
      <Card>
        <p className="text-sm leading-6 text-[var(--muted)]">사진과 데이트 기록은 다음 단계에서 이어집니다. 지금은 둘의 연결과 D-Day를 남겨 둡니다.</p>
        <Link href="/upload" className="mt-4 inline-flex text-[var(--accent)]">
          사진 등록은 준비 중
        </Link>
      </Card>
    </main>
  );
}
