"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { use, useEffect, useState } from "react";
import { Button, Card } from "@/components/ui";
import { LocationPicker } from "@/components/location-picker";
import { api } from "@/lib/api";
import type { PhotoDetail } from "@/lib/types";

export default function PhotoDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const router = useRouter();
  const [photo, setPhoto] = useState<PhotoDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [warnOriginal, setWarnOriginal] = useState(false);

  useEffect(() => {
    void api<PhotoDetail>(`/api/v1/photos/${id}`)
      .then(setPhoto)
      .catch(() => setError("사진을 찾을 수 없습니다."));
  }, [id]);

  async function like() {
    if (!photo) {
      return;
    }
    await api(`/api/v1/photos/${id}/likes`, { method: photo.likedByMe ? "DELETE" : "POST" });
    setPhoto({ ...photo, likedByMe: !photo.likedByMe, likeCount: photo.likeCount + (photo.likedByMe ? -1 : 1) });
  }

  async function hide() {
    await api(`/api/v1/photos/${id}`, { method: "DELETE" });
    router.push("/memories");
  }

  async function saveDate(takenOn: string) {
    const updated = await api<PhotoDetail>(`/api/v1/photos/${id}`, {
      method: "PATCH",
      body: JSON.stringify({ takenOn }),
    });
    setPhoto(updated);
  }

  if (error) {
    return (
      <main className="mx-auto max-w-lg px-5 py-6">
        <p>{error}</p>
      </main>
    );
  }
  if (!photo) {
    return <main className="mx-auto max-w-lg px-5 py-6">불러오는 중</main>;
  }

  return (
    <main className="mx-auto min-h-dvh max-w-lg space-y-4 px-5 py-6">
      <Link href="/memories" className="text-sm text-[var(--accent)]">
        추억으로
      </Link>
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src={`/api/v1/photos/${id}/files/preview`} alt={photo.caption ?? "사진"} className="w-full rounded-[20px] object-cover" />
      <Card>
        <p className="text-sm text-[var(--muted)]">{photo.takenOn ?? "촬영일 없음"} · {photo.originalFilename}</p>
        {photo.caption ? <p className="mt-3 leading-7">{photo.caption}</p> : null}
        <p className="mt-3 text-sm">
          {photo.placeId ? <a className="text-[var(--accent)]" href={`/map/places/${photo.placeId}`}>장소 보기</a> : "장소 없음"}
          {photo.latitude != null && photo.longitude != null ? ` · ${photo.latitude}, ${photo.longitude}` : ""}
        </p>
        <form
          id="location-form"
          className="mt-4 space-y-3"
          onSubmit={(event) => {
            event.preventDefault();
            const form = new FormData(event.currentTarget);
            void api<PhotoDetail>(`/api/v1/photos/${id}`, {
              method: "PATCH",
              body: JSON.stringify({ latitude: Number(form.get("latitude")), longitude: Number(form.get("longitude")) }),
            }).then(setPhoto);
          }}
        >
          <p className="text-sm">위치 수정. 지도를 눌러 좌표를 고릅니다.</p>
          <LocationPicker
            latitude={photo.latitude}
            longitude={photo.longitude}
            onPick={(latitude, longitude) => {
              const form = document.getElementById("location-form") as HTMLFormElement | null;
              const lat = form?.elements.namedItem("latitude") as HTMLInputElement | null;
              const lng = form?.elements.namedItem("longitude") as HTMLInputElement | null;
              if (lat && lng) {
                lat.value = String(latitude);
                lng.value = String(longitude);
              }
            }}
          />
          <div className="grid grid-cols-2 gap-2">
            <input name="latitude" defaultValue={photo.latitude ?? ""} placeholder="위도" />
            <input name="longitude" defaultValue={photo.longitude ?? ""} placeholder="경도" />
          </div>
          <Button type="submit">위치 저장</Button>
        </form>
        <p className="mt-3 text-sm">좋아요 {photo.likeCount}</p>
        {photo.takenOn == null ? (
          <label className="mt-4 block text-sm">
            촬영일
            <input type="date" className="mt-2" onChange={(event) => event.target.value && void saveDate(event.target.value)} />
          </label>
        ) : null}
        <div className="mt-4 grid grid-cols-2 gap-3">
          <Button type="button" onClick={() => void like()}>
            {photo.likedByMe ? "좋아요 취소" : "좋아요"}
          </Button>
          <button type="button" className="rounded-[14px] border border-[var(--line)]" onClick={() => void hide()}>
            숨기기
          </button>
        </div>
        <p className="mt-4 text-sm text-[var(--muted)]">숨긴 사진은 30일 동안 복구할 수 있고, 그 뒤 파일까지 지워집니다.</p>
        {warnOriginal ? (
          <a className="mt-3 inline-flex text-sm text-[var(--accent)]" href={`/api/v1/photos/${id}/files/original`}>
            원본에는 촬영 위치 정보가 남아 있을 수 있습니다. 받기
          </a>
        ) : (
          <button type="button" className="mt-3 text-sm text-[var(--accent)]" onClick={() => setWarnOriginal(true)}>
            원본 받기
          </button>
        )}
      </Card>
    </main>
  );
}
