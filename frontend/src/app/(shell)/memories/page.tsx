import Link from "next/link";
import { MemoryBrowser } from "./browser";

export default function MemoriesPage() {
  return (
    <main className="space-y-4 px-5 py-6">
      <div className="flex items-center justify-between">
        <h1 className="text-2xl font-semibold">추억</h1>
        <Link href="/memories/new" className="text-sm text-[var(--accent)]">
          기록하기
        </Link>
      </div>
      <MemoryBrowser />
    </main>
  );
}
