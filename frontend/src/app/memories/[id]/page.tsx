"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useEffect, useState } from "react";
import { Button, Card } from "@/components/ui";
import { api } from "@/lib/api";
import type { MemoryDetail } from "@/lib/types";

export default function MemoryDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const [memory, setMemory] = useState<MemoryDetail | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void api<MemoryDetail>(`/api/v1/memories/${id}`)
      .then(setMemory)
      .catch(() => setError("추억을 찾을 수 없습니다."));
  }, [id]);

  async function like() {
    if (!memory) {
      return;
    }
    await api(`/api/v1/memories/${id}/likes`, { method: memory.likedByMe ? "DELETE" : "POST" });
    setMemory({ ...memory, likedByMe: !memory.likedByMe, likeCount: memory.likeCount + (memory.likedByMe ? -1 : 1) });
  }

  async function remove() {
    await api(`/api/v1/memories/${id}`, { method: "DELETE" });
    router.push("/memories");
  }

  if (error) {
    return (
      <main className="mx-auto max-w-lg px-5 py-6">
        <p>{error}</p>
        <Link href="/memories" className="mt-4 inline-flex text-[var(--accent)]">
          추억으로
        </Link>
      </main>
    );
  }
  if (!memory) {
    return <main className="mx-auto max-w-lg px-5 py-6">불러오는 중</main>;
  }

  return (
    <main className="mx-auto min-h-dvh max-w-lg space-y-4 px-5 py-6">
      <Link href="/memories" className="text-sm text-[var(--accent)]">
        추억으로
      </Link>
      <Card>
        <p className="text-sm text-[var(--muted)]">{memory.memoryDate}</p>
        <h1 className="mt-1 text-2xl font-semibold">{memory.title}</h1>
        {memory.body ? <p className="mt-4 whitespace-pre-wrap leading-7">{memory.body}</p> : null}
        {memory.tags.length > 0 ? <p className="mt-3 text-sm text-[var(--muted)]">{memory.tags.join(" · ")}</p> : null}
        {memory.places && memory.places.length > 0 ? (
          <p className="mt-3 text-sm">
            {memory.places.map((place) => (
              <Link key={place.id} href={`/map/places/${place.id}`} className="mr-3 text-[var(--accent)]">
                {place.name}
              </Link>
            ))}
          </p>
        ) : null}
        <p className="mt-4 text-sm">좋아요 {memory.likeCount}</p>
        <div className="mt-4 grid grid-cols-2 gap-3">
          <Button type="button" onClick={() => void like()}>
            {memory.likedByMe ? "좋아요 취소" : "좋아요"}
          </Button>
          <button type="button" className="rounded-[14px] border border-[var(--line)]" onClick={() => void remove()}>
            삭제
          </button>
        </div>
      </Card>
      <div className="grid grid-cols-3 gap-1">
        {memory.photoIds.map((photoId) => (
          <Link key={photoId} href={`/photos/${photoId}`}>
            {/* eslint-disable-next-line @next/next/no-img-element */}
            <img src={`/api/v1/photos/${photoId}/files/thumbnail`} alt="" className="aspect-square w-full object-cover" />
          </Link>
        ))}
      </div>
    </main>
  );
}
