"use client";

import Link from "next/link";
import { use, useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api } from "@/lib/api";
import type { PhotoCard } from "@/lib/types";

type PlaceDetail = {
  id: string;
  name: string;
  address: string | null;
  countryCode: string | null;
  admin1: string | null;
  admin2: string | null;
  latitude: number;
  longitude: number;
  visitCount: number;
  firstVisitOn: string | null;
  lastVisitOn: string | null;
  photoCount: number;
};

type Marker = { id: string; name: string };

export default function PlaceDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const [place, setPlace] = useState<PlaceDetail | null>(null);
  const [photos, setPhotos] = useState<PhotoCard[]>([]);
  const [others, setOthers] = useState<Marker[]>([]);
  const [targetId, setTargetId] = useState("");
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void api<PlaceDetail>(`/api/v1/places/${id}`).then(setPlace).catch(() => setError("장소를 찾을 수 없습니다."));
    void api<{ items: PhotoCard[] }>(`/api/v1/places/${id}/photos?limit=60`).then((page) => setPhotos(page.items)).catch(() => setPhotos([]));
    void api<Marker[]>("/api/v1/places").then((items) => setOthers(items.filter((item) => item.id !== id))).catch(() => setOthers([]));
  }, [id]);

  async function save(formData: FormData) {
    setError(null);
    const updated = await api<PlaceDetail>(`/api/v1/places/${id}`, {
      method: "PATCH",
      body: JSON.stringify({
        name: formData.get("name"),
        address: formData.get("address"),
        latitude: Number(formData.get("latitude")),
        longitude: Number(formData.get("longitude")),
        countryCode: formData.get("countryCode") || null,
        admin1: formData.get("admin1") || null,
        admin2: formData.get("admin2") || null,
      }),
    });
    setPlace(updated);
    setMessage("저장했습니다. 좌표를 바꾸면 이 장소는 직접 지정한 장소가 됩니다.");
  }

  async function merge() {
    if (!targetId) return;
    await api("/api/v1/places/merge", {
      method: "POST",
      body: JSON.stringify({ sourceId: id, targetId }),
    });
    window.location.href = `/map/places/${targetId}`;
  }

  if (error) {
    return (
      <main className="mx-auto max-w-lg px-5 py-6">
        <p>{error}</p>
        <Link href="/map" className="mt-4 inline-flex text-[var(--accent)]">지도로</Link>
      </main>
    );
  }
  if (!place) return <main className="mx-auto max-w-lg px-5 py-6">불러오는 중</main>;

  return (
    <main className="mx-auto min-h-dvh max-w-lg space-y-4 px-5 py-6">
      <Link href="/map" className="text-sm text-[var(--accent)]">지도로</Link>
      <h1 className="text-2xl font-semibold">{place.name}</h1>
      <p className="text-sm text-[var(--muted)]">
        방문 {place.visitCount}회 · 사진 {place.photoCount}장
        {place.firstVisitOn ? ` · 처음 ${place.firstVisitOn}` : ""}
        {place.lastVisitOn ? ` · 최근 ${place.lastVisitOn}` : ""}
      </p>
      <div className="grid grid-cols-3 gap-1">
        {photos.map((photo) => (
          <Link key={photo.id} href={`/photos/${photo.id}`}>
            {photo.hasThumbnail ? (
              // eslint-disable-next-line @next/next/no-img-element
              <img src={`/api/v1/photos/${photo.id}/files/thumbnail`} alt={photo.caption ?? "사진"} className="aspect-square w-full object-cover" />
            ) : (
              <span className="flex aspect-square items-center justify-center bg-[var(--card)] text-xs">준비 중</span>
            )}
          </Link>
        ))}
      </div>
      <Card>
        <form action={save} className="space-y-4">
          <TextField label="이름" name="name" defaultValue={place.name} required maxLength={120} />
          <TextField label="주소" name="address" defaultValue={place.address ?? ""} maxLength={200} />
          <TextField label="위도" name="latitude" defaultValue={String(place.latitude)} required />
          <TextField label="경도" name="longitude" defaultValue={String(place.longitude)} required />
          <TextField label="국가 코드" name="countryCode" defaultValue={place.countryCode ?? ""} maxLength={2} />
          <TextField label="시·도" name="admin1" defaultValue={place.admin1 ?? ""} />
          <TextField label="시·군·구" name="admin2" defaultValue={place.admin2 ?? ""} />
          {message ? <p className="text-sm">{message}</p> : null}
          <Button>저장</Button>
        </form>
      </Card>
      <Card>
        <h2 className="text-lg font-semibold">다른 장소에 합치기</h2>
        <p className="mt-2 text-sm text-[var(--muted)]">이 장소의 사진과 방문이 고른 장소로 옮겨집니다.</p>
        <select className="mt-3" value={targetId} onChange={(event) => setTargetId(event.target.value)}>
          <option value="">장소 선택</option>
          {others.map((item) => (
            <option key={item.id} value={item.id}>{item.name}</option>
          ))}
        </select>
        <div className="mt-3">
          <Button type="button" disabled={!targetId} onClick={() => void merge()}>합치기</Button>
        </div>
      </Card>
    </main>
  );
}
