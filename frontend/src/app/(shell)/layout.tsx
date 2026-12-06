import { redirect } from "next/navigation";
import type { ReactNode } from "react";
import { BottomNav } from "@/components/BottomNav";
import { fetchMe } from "@/lib/server-api";

export default async function ShellLayout({ children }: { children: ReactNode }) {
  const me = await fetchMe();
  if (!me) {
    redirect("/login");
  }
  if (!me.coupleId) {
    redirect("/onboarding");
  }
  return (
    <div className="mx-auto min-h-dvh max-w-lg pb-24">
      {children}
      <BottomNav />
    </div>
  );
}
