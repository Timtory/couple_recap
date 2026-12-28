"use client";

import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api } from "@/lib/api";
import type { Couple } from "@/lib/types";

type MapConfig = { tileNotice: string; qualityNote: string; geocoderConfigured: boolean; kakaoAppKey: string | null };

export default function PlaceSettingsPage() {
  const [couple, setCouple] = useState<Couple | null>(null);
  const [config, setConfig] = useState<MapConfig | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void api<Couple>("/api/v1/couples/current").then(setCouple);
    void api<MapConfig>("/api/v1/map/config").then(setConfig);
  }, []);

  async function saveRadius(formData: FormData) {
    setError(null);
    const updated = await api<Couple>("/api/v1/couples/current", {
      method: "PATCH",
      body: JSON.stringify({ placeGroupRadiusMeters: Number(formData.get("radius")) }),
    });
    setCouple(updated);
    setMessage("반경을 저장했습니다. 이미 묶인 사진은 그대로이고, 이후 사진부터 새 반경을 씁니다.");
  }

  async function regroup() {
    setError(null);
    if (!window.confirm("모든 사진을 현재 반경으로 다시 묶을까요? 방문 수가 달라질 수 있습니다.")) return;
    try {
      await api("/api/v1/places/regroup", { method: "POST" });
      setMessage("다시 묶었습니다.");
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "다시 묶지 못했습니다.");
    }
  }

  async function saveHome(formData: FormData) {
    setError(null);
    const updated = await api<Couple>("/api/v1/couples/current", {
      method: "PATCH",
      body: JSON.stringify({
        homeLabel: formData.get("label"),
        homeLatitude: Number(formData.get("latitude")),
        homeLongitude: Number(formData.get("longitude")),
      }),
    });
    setCouple(updated);
    setMessage("기준 위치를 저장했습니다.");
  }

  async function clearHome() {
    const updated = await api<Couple>("/api/v1/couples/current", {
      method: "PATCH",
      body: JSON.stringify({ clearHome: true }),
    });
    setCouple(updated);
    setMessage("기준 위치를 지웠습니다. 가장 먼 장소는 비워 둡니다.");
  }

  if (!couple) return <p>불러오는 중</p>;

  return (
    <main className="space-y-4">
      <h1 className="text-2xl font-semibold">장소와 지도</h1>
      <Card>
        <form action={saveRadius} className="space-y-4">
          <TextField label="장소 반경 (m)" name="radius" type="number" min={10} max={5000} defaultValue={couple.placeGroupRadiusMeters ?? 100} />
          <Button>반경 저장</Button>
        </form>
        <button type="button" className="mt-3 w-full rounded-[14px] border border-[var(--line)]" onClick={() => void regroup()}>
          전체 다시 묶기
        </button>
      </Card>
      <Card>
        <form action={saveHome} className="space-y-4">
          <TextField label="기준 위치 이름" name="label" defaultValue={couple.home?.label ?? ""} maxLength={80} />
          <TextField label="위도" name="latitude" defaultValue={couple.home ? String(couple.home.latitude) : ""} />
          <TextField label="경도" name="longitude" defaultValue={couple.home ? String(couple.home.longitude) : ""} />
          <Button>기준 위치 저장</Button>
        </form>
        <button type="button" className="mt-3 w-full rounded-[14px] border border-[var(--line)]" onClick={() => void clearHome()}>
          기준 위치 지우기
        </button>
      </Card>
      <Card>
        <p className="text-sm leading-6">{config?.tileNotice}</p>
        <p className="mt-3 text-sm leading-6">{config?.qualityNote}</p>
        <p className="mt-3 text-sm leading-6">
          {config?.kakaoAppKey ? "카카오맵 키가 연결되어 국내 지도에 카카오맵을 씁니다." : "카카오맵 키가 없으면 국내도 MapLibre로 봅니다."}{" "}
          {config?.geocoderConfigured ? "역지오코딩이 연결되어 있습니다." : "역지오코딩 키는 아직 연결하지 않았습니다. 업로드는 그대로 되고 장소 이름만 비어 있을 수 있습니다."}
        </p>
      </Card>
      {message ? <p className="text-sm">{message}</p> : null}
      {error ? <p className="text-sm text-[var(--accent)]">{error}</p> : null}
    </main>
  );
}
