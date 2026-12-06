import Link from "next/link";
import { redirect } from "next/navigation";
import type { ReactNode } from "react";
import { fetchMe } from "@/lib/server-api";

export default async function SettingsLayout({ children }: { children: ReactNode }) {
  const me = await fetchMe();
  if (!me) {
    redirect("/login");
  }
  if (!me.coupleId) {
    redirect("/onboarding");
  }
  return (
    <div className="mx-auto min-h-dvh max-w-lg px-5 py-6">
      <Link href="/" className="text-sm text-[var(--muted)]">
        홈으로
      </Link>
      <div className="mt-4">{children}</div>
    </div>
  );
}
