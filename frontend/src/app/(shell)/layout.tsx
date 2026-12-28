import { redirect } from "next/navigation";
import type { ReactNode } from "react";
import { fetchMe } from "@/lib/server-api";
import { ShellChrome } from "./shell-chrome";

export default async function ShellLayout({ children }: { children: ReactNode }) {
  const me = await fetchMe();
  if (!me) {
    redirect("/login");
  }
  if (!me.coupleId) {
    redirect("/onboarding");
  }
  return <ShellChrome>{children}</ShellChrome>;
}
