"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api } from "@/lib/api";
import type { PhotoCard } from "@/lib/types";

export default function NewMemoryPage() {
  const router = useRouter();
  const [photos, setPhotos] = useState<PhotoCard[]>([]);
  const [selected, setSelected] = useState<string[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    void api<{ items: PhotoCard[] }>("/api/v1/photos?limit=60")
      .then((page) => setPhotos(page.items))
      .catch(() => router.push("/login"));
  }, [router]);

  async function onSubmit(formData: FormData) {
    setPending(true);
    setError(null);
    const tags = String(formData.get("tags") ?? "")
      .split(",")
      .map((tag) => tag.trim())
      .filter(Boolean);
    try {
      const created = await api<{ id: string }>("/api/v1/memories", {
        method: "POST",
        body: JSON.stringify({
          title: formData.get("title"),
          memoryDate: formData.get("memoryDate"),
          body: formData.get("body"),
          photoIds: selected,
          tags,
        }),
      });
      router.push(`/memories/${created.id}`);
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "저장하지 못했습니다.");
    } finally {
      setPending(false);
    }
  }

  return (
    <main className="mx-auto min-h-dvh max-w-lg space-y-4 px-5 py-6">
      <Link href="/memories" className="text-sm text-[var(--accent)]">
        추억으로
      </Link>
      <h1 className="text-2xl font-semibold">추억 기록</h1>
      <Card>
        <form action={onSubmit} className="space-y-4">
          <TextField label="제목" name="title" required maxLength={80} />
          <TextField label="날짜" name="memoryDate" type="date" required />
          <label className="block space-y-2 text-sm">
            <span>내용</span>
            <textarea name="body" rows={5} className="w-full rounded-[14px] border border-[var(--line)] bg-transparent px-3.5 py-3" />
          </label>
          <TextField label="태그 (쉼표로 구분)" name="tags" />
          <fieldset className="space-y-2">
            <legend className="text-sm">사진</legend>
            <div className="grid grid-cols-4 gap-2">
              {photos.map((photo) => (
                <label key={photo.id} className="block">
                  <input
                    type="checkbox"
                    className="sr-only"
                    checked={selected.includes(photo.id)}
                    onChange={() =>
                      setSelected((current) =>
                        current.includes(photo.id) ? current.filter((id) => id !== photo.id) : [...current, photo.id],
                      )
                    }
                  />
                  {photo.hasThumbnail ? (
                    // eslint-disable-next-line @next/next/no-img-element
                    <img
                      src={`/api/v1/photos/${photo.id}/files/thumbnail`}
                      alt=""
                      className={`aspect-square w-full rounded-[12px] object-cover ${selected.includes(photo.id) ? "ring-2 ring-[var(--accent)]" : ""}`}
                    />
                  ) : (
                    <span className="flex aspect-square items-center justify-center rounded-[12px] border border-[var(--line)] text-xs">사진</span>
                  )}
                </label>
              ))}
            </div>
          </fieldset>
          {error ? <p className="text-sm text-[var(--accent)]">{error}</p> : null}
          <Button type="submit" disabled={pending}>
            저장
          </Button>
        </form>
      </Card>
    </main>
  );
}
