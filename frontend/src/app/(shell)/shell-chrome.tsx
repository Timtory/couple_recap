"use client";

import { usePathname } from "next/navigation";
import type { ReactNode } from "react";
import { BottomNav } from "@/components/BottomNav";

export function ShellChrome({ children }: { children: ReactNode }) {
  const pathname = usePathname();
  const hideNav = pathname.startsWith("/map/places") || /^\/recaps\/[^/]+$/.test(pathname);
  return (
    <div className={`mx-auto min-h-dvh max-w-lg ${hideNav ? "" : "pb-24"}`}>
      {children}
      {hideNav ? null : <BottomNav />}
    </div>
  );
}
