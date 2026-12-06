"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";

const items = [
  { href: "/", label: "홈" },
  { href: "/memories", label: "추억" },
  { href: "/upload", label: "등록" },
  { href: "/map", label: "지도" },
  { href: "/recaps", label: "리캡" },
];

export function BottomNav() {
  const pathname = usePathname();
  return (
    <nav className="fixed inset-x-0 bottom-0 z-10 border-t border-[var(--line)] bg-[var(--card)]">
      <div className="mx-auto grid max-w-lg grid-cols-5">
        {items.map((item) => {
          const active = item.href === "/" ? pathname === "/" : pathname.startsWith(item.href);
          return (
            <Link
              key={item.href}
              href={item.href}
              className={`flex items-center justify-center text-sm ${item.href === "/upload" ? "font-semibold text-[var(--accent)]" : ""} ${active ? "text-[var(--accent)]" : "text-[var(--muted)]"}`}
            >
              {item.label}
            </Link>
          );
        })}
      </div>
    </nav>
  );
}
