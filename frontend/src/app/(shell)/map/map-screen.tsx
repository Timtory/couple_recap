"use client";

import Link from "next/link";
import { useEffect, useMemo, useRef, useState } from "react";
import Supercluster, { type AnyProps, type ClusterFeature, type PointFeature } from "supercluster";
import { api } from "@/lib/api";

type Marker = {
  id: string;
  name: string;
  latitude: number;
  longitude: number;
  visitCount: number;
  lastVisitOn: string | null;
  thumbnailPhotoId: string | null;
};

type MapConfig = {
  kakaoAppKey: string | null;
  maplibreStyleUrl: string;
  attribution: string;
  tileNotice: string;
  qualityNote: string;
  koreaBounds: { south: number; west: number; north: number; east: number };
};

type Stats = {
  placeCount: number;
  visitCount: number;
  regionCount: number;
  mostVisitedPlace: { id: string; name: string; visitCount: number } | null;
  mostVisitedRegion: { label: string | null; visitCount: number } | null;
  firstPlaces: { id: string; name: string; firstVisitOn: string }[];
  farthest: { placeId: string; name: string; distanceMeters: number } | null;
};

type PhotoCard = { id: string; hasThumbnail: boolean };

type Filter =
  | { kind: "all" }
  | { kind: "year"; year: number }
  | { kind: "quarter"; year: number; quarter: number }
  | { kind: "month"; year: number; month: number }
  | { kind: "range"; from: string; to: string };

type PointProps = { id: string; name: string; visitCount: number; thumbnailPhotoId: string | null };

type KakaoLatLng = { getLat: () => number; getLng: () => number };
type KakaoMap = {
  getBounds: () => { getSouthWest: () => KakaoLatLng; getNorthEast: () => KakaoLatLng };
  getLevel: () => number;
  setCenter: (latlng: unknown) => void;
  setLevel: (level: number) => void;
};
type KakaoNamespace = {
  maps: {
    load: (callback: () => void) => void;
    LatLng: new (lat: number, lng: number) => unknown;
    Map: new (container: HTMLElement, options: unknown) => KakaoMap;
    CustomOverlay: new (options: unknown) => { setMap: (map: KakaoMap | null) => void };
    event: { addListener: (target: unknown, type: string, handler: () => void) => void };
  };
};

declare global {
  interface Window {
    kakao?: KakaoNamespace;
  }
}

const now = new Date();
const thisYear = now.getFullYear();
const thisMonth = now.getMonth() + 1;
const thisQuarter = Math.floor((thisMonth - 1) / 3) + 1;

function queryOf(filter: Filter) {
  const params = new URLSearchParams();
  if (filter.kind === "year") params.set("year", String(filter.year));
  if (filter.kind === "quarter") {
    params.set("year", String(filter.year));
    params.set("quarter", String(filter.quarter));
  }
  if (filter.kind === "month") {
    params.set("year", String(filter.year));
    params.set("month", String(filter.month));
  }
  if (filter.kind === "range") {
    if (filter.from) params.set("from", filter.from);
    if (filter.to) params.set("to", filter.to);
  }
  const text = params.toString();
  return text ? `?${text}` : "";
}

function inKorea(latitude: number, longitude: number, bounds: MapConfig["koreaBounds"]) {
  return latitude >= bounds.south && latitude <= bounds.north && longitude >= bounds.west && longitude <= bounds.east;
}

function distanceLabel(meters: number) {
  if (meters < 1000) return `${Math.round(meters)}m`;
  return `${(meters / 1000).toFixed(1)}km`;
}

function loadKakao(appKey: string) {
  return new Promise<KakaoNamespace>((resolve, reject) => {
    if (window.kakao?.maps) {
      window.kakao.maps.load(() => resolve(window.kakao as KakaoNamespace));
      return;
    }
    const script = document.createElement("script");
    script.src = `https://dapi.kakao.com/v2/maps/sdk.js?appkey=${encodeURIComponent(appKey)}&autoload=false`;
    script.onload = () => window.kakao?.maps.load(() => resolve(window.kakao as KakaoNamespace));
    script.onerror = () => reject(new Error("카카오맵을 불러오지 못했습니다."));
    document.head.appendChild(script);
  });
}

export function MapScreen() {
  const [filter, setFilter] = useState<Filter>({ kind: "all" });
  const [year, setYear] = useState(thisYear);
  const [places, setPlaces] = useState<Marker[]>([]);
  const [stats, setStats] = useState<Stats | null>(null);
  const [config, setConfig] = useState<MapConfig | null>(null);
  const [selected, setSelected] = useState<string | null>(null);
  const [photos, setPhotos] = useState<PhotoCard[]>([]);
  const [error, setError] = useState<string | null>(null);
  const mapNode = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    void api<MapConfig>("/api/v1/map/config").then(setConfig).catch(() => setError("지도를 불러오지 못했습니다."));
  }, []);

  useEffect(() => {
    const suffix = queryOf(filter);
    void api<Marker[]>(`/api/v1/places${suffix}`).then(setPlaces).catch(() => setError("장소를 불러오지 못했습니다."));
    void api<Stats>(`/api/v1/place-stats${suffix}`).then(setStats).catch(() => setStats(null));
  }, [filter]);

  const index = useMemo(() => {
    const cluster = new Supercluster<PointProps>({ radius: 56, maxZoom: 16 });
    cluster.load(
      places.map((place) => ({
        type: "Feature" as const,
        properties: {
          id: place.id,
          name: place.name,
          visitCount: place.visitCount,
          thumbnailPhotoId: place.thumbnailPhotoId,
        },
        geometry: { type: "Point" as const, coordinates: [place.longitude, place.latitude] as [number, number] },
      })),
    );
    return cluster;
  }, [places]);

  const useKakao = Boolean(
    config?.kakaoAppKey && (places.length === 0 || places.every((place) => inKorea(place.latitude, place.longitude, config.koreaBounds))),
  );

  useEffect(() => {
    const node = mapNode.current;
    if (!node || !config) return;
    let removed = false;
    const cleaners: Array<() => void> = [];

    function markerButton(
      feature: ClusterFeature<AnyProps> | PointFeature<PointProps>,
      onClick: () => void,
    ) {
      const button = document.createElement("button");
      button.type = "button";
      button.className = "grid min-h-11 min-w-11 place-items-center overflow-hidden rounded-full border-2 border-white bg-[var(--accent)] text-xs font-semibold text-white shadow";
      if ("cluster" in feature.properties && feature.properties.cluster) {
        button.textContent = String(feature.properties.point_count);
      } else if (feature.properties.thumbnailPhotoId) {
        const image = document.createElement("img");
        image.alt = feature.properties.name;
        image.src = `/api/v1/photos/${feature.properties.thumbnailPhotoId}/files/thumbnail`;
        image.className = "h-11 w-11 object-cover";
        button.append(image);
      } else {
        button.textContent = "장소";
      }
      button.addEventListener("click", onClick);
      return button;
    }

    if (useKakao && config.kakaoAppKey) {
      void loadKakao(config.kakaoAppKey)
        .then((kakao) => {
          if (removed) return;
          const center = places[0] ?? { latitude: 37.5665, longitude: 126.978 };
          const map = new kakao.maps.Map(node, {
            center: new kakao.maps.LatLng(center.latitude, center.longitude),
            level: 8,
          });
          const overlays: Array<{ setMap: (map: KakaoMap | null) => void }> = [];
          const draw = () => {
            overlays.forEach((overlay) => overlay.setMap(null));
            overlays.length = 0;
            const bounds = map.getBounds();
            const sw = bounds.getSouthWest();
            const ne = bounds.getNorthEast();
            const zoom = Math.max(0, 14 - map.getLevel());
            for (const feature of index.getClusters([sw.getLng(), sw.getLat(), ne.getLng(), ne.getLat()], zoom)) {
              const [lng, lat] = feature.geometry.coordinates;
              const clustered = "cluster" in feature.properties && feature.properties.cluster;
              const button = markerButton(feature, () => {
                if (clustered && "cluster_id" in feature.properties) {
                  map.setCenter(new kakao.maps.LatLng(lat, lng));
                  map.setLevel(Math.max(1, map.getLevel() - 2));
                  return;
                }
                setSelected(feature.properties.id);
              });
              const overlay = new kakao.maps.CustomOverlay({ position: new kakao.maps.LatLng(lat, lng), content: button, yAnchor: 1 });
              overlay.setMap(map);
              overlays.push(overlay);
            }
          };
          kakao.maps.event.addListener(map, "idle", draw);
          draw();
          cleaners.push(() => overlays.forEach((overlay) => overlay.setMap(null)));
        })
        .catch(() => setError("카카오맵을 불러오지 못했습니다. MapLibre로 다시 열어 주세요."));
    } else {
      void import("maplibre-gl").then((maplibregl) => {
        maplibregl.setWorkerUrl("/maplibre-gl-worker.mjs");
        if (removed || !mapNode.current) return;
        const map = new maplibregl.Map({
          container: mapNode.current,
          style: config.maplibreStyleUrl,
          center: places[0] ? [places[0].longitude, places[0].latitude] : [126.978, 37.5665],
          zoom: places.length ? 11 : 6,
          attributionControl: { compact: true },
        });
        map.addControl(new maplibregl.NavigationControl({ showCompass: false }), "top-right");
        const markers: Array<{ remove: () => void }> = [];
        const draw = () => {
          markers.forEach((marker) => marker.remove());
          markers.length = 0;
          const bounds = map.getBounds();
          for (const feature of index.getClusters(
            [bounds.getWest(), bounds.getSouth(), bounds.getEast(), bounds.getNorth()],
            Math.round(map.getZoom()),
          )) {
            const [lng, lat] = feature.geometry.coordinates;
            const clustered = "cluster" in feature.properties && Boolean(feature.properties.cluster);
            const button = markerButton(feature, () => {
              if (clustered && "cluster_id" in feature.properties) {
                map.easeTo({ center: [lng, lat], zoom: index.getClusterExpansionZoom(Number(feature.properties.cluster_id)) });
                return;
              }
              setSelected(feature.properties.id);
            });
            markers.push(new maplibregl.Marker({ element: button }).setLngLat([lng, lat]).addTo(map));
          }
        };
        map.on("load", () => {
          if (places.length > 1) {
            const bounds = new maplibregl.LngLatBounds();
            places.forEach((place) => bounds.extend([place.longitude, place.latitude]));
            map.fitBounds(bounds, { padding: 48, maxZoom: 14 });
          }
          draw();
        });
        map.on("moveend", draw);
        cleaners.push(() => map.remove());
      });
    }

    return () => {
      removed = true;
      cleaners.forEach((clean) => clean());
      node.replaceChildren();
    };
  }, [config, index, places, useKakao]);

  useEffect(() => {
    if (!selected) {
      setPhotos([]);
      return;
    }
    void api<{ items: PhotoCard[] }>(`/api/v1/places/${selected}/photos?limit=3`)
      .then((page) => setPhotos(page.items))
      .catch(() => setPhotos([]));
  }, [selected]);

  const selectedPlace = places.find((place) => place.id === selected) ?? null;

  return (
    <div className="space-y-3 px-4 pt-4">
      <div className="flex gap-2 overflow-x-auto">
        {(
          [
            ["all", "전체"],
            ["year", "연도"],
            ["quarter", "분기"],
            ["month", "월"],
            ["range", "기간"],
          ] as const
        ).map(([kind, label]) => (
          <button
            key={kind}
            type="button"
            className={`rounded-full border px-3 text-sm ${filter.kind === kind ? "border-[var(--accent)] text-[var(--accent)]" : "border-[var(--line)]"}`}
            onClick={() => {
              if (kind === "all") setFilter({ kind: "all" });
              if (kind === "year") setFilter({ kind: "year", year });
              if (kind === "quarter") setFilter({ kind: "quarter", year, quarter: thisQuarter });
              if (kind === "month") setFilter({ kind: "month", year, month: thisMonth });
              if (kind === "range") setFilter({ kind: "range", from: "", to: "" });
            }}
          >
            {label}
          </button>
        ))}
      </div>
      {filter.kind === "year" || filter.kind === "quarter" || filter.kind === "month" ? (
        <label className="block text-sm">
          연도
          <input
            type="number"
            value={year}
            min={1900}
            max={9999}
            onChange={(event) => {
              const next = Number(event.target.value);
              setYear(next);
              if (filter.kind === "year") setFilter({ kind: "year", year: next });
              if (filter.kind === "quarter") setFilter({ kind: "quarter", year: next, quarter: filter.quarter });
              if (filter.kind === "month") setFilter({ kind: "month", year: next, month: filter.month });
            }}
          />
        </label>
      ) : null}
      {filter.kind === "quarter" ? (
        <div className="grid grid-cols-4 gap-2">
          {[1, 2, 3, 4].map((quarter) => (
            <button key={quarter} type="button" className="rounded-[14px] border border-[var(--line)] text-sm" onClick={() => setFilter({ kind: "quarter", year, quarter })}>
              {quarter}분기
            </button>
          ))}
        </div>
      ) : null}
      {filter.kind === "month" ? (
        <label className="block text-sm">
          월
          <input
            type="number"
            min={1}
            max={12}
            value={filter.month}
            onChange={(event) => setFilter({ kind: "month", year, month: Number(event.target.value) })}
          />
        </label>
      ) : null}
      {filter.kind === "range" ? (
        <div className="grid grid-cols-2 gap-2">
          <input type="date" value={filter.from} onChange={(event) => setFilter({ ...filter, from: event.target.value })} />
          <input type="date" value={filter.to} onChange={(event) => setFilter({ ...filter, to: event.target.value })} />
        </div>
      ) : null}
      {error ? <p className="text-sm text-[var(--accent)]">{error}</p> : null}
      <div ref={mapNode} className="overflow-hidden rounded-[20px] bg-[var(--card)]" style={{ height: "55dvh" }} />
      <p className="text-xs leading-5 text-[var(--muted)]">{config?.tileNotice} {useKakao ? "지금은 카카오맵입니다." : "지금은 MapLibre입니다."} {config?.attribution}</p>
      {selectedPlace ? (
        <section className="rounded-[20px] bg-[var(--card)] p-4">
          <h2 className="text-lg font-semibold">{selectedPlace.name}</h2>
          <p className="mt-1 text-sm text-[var(--muted)]">
            방문 {selectedPlace.visitCount}회{selectedPlace.lastVisitOn ? ` · 최근 ${selectedPlace.lastVisitOn}` : ""}
          </p>
          <div className="mt-3 grid grid-cols-3 gap-1">
            {photos.map((photo) => (
              <Link key={photo.id} href={`/photos/${photo.id}`}>
                {photo.hasThumbnail ? (
                  // eslint-disable-next-line @next/next/no-img-element
                  <img src={`/api/v1/photos/${photo.id}/files/thumbnail`} alt="" className="aspect-square w-full object-cover" />
                ) : (
                  <span className="flex aspect-square items-center justify-center bg-[var(--bg)] text-xs">준비 중</span>
                )}
              </Link>
            ))}
          </div>
          <Link href={`/map/places/${selectedPlace.id}`} className="mt-3 inline-flex text-sm text-[var(--accent)]">
            장소 상세
          </Link>
        </section>
      ) : null}
      {stats ? (
        <section className="grid grid-cols-3 gap-2 text-center">
          <Stat label="장소" value={String(stats.placeCount)} />
          <Stat label="방문" value={String(stats.visitCount)} />
          <Stat label="지역" value={String(stats.regionCount)} />
          <Stat label="자주 간 곳" value={stats.mostVisitedPlace?.name ?? "없음"} />
          <Stat label="자주 간 지역" value={stats.mostVisitedRegion?.label ?? "없음"} />
          <Stat label="처음 간 곳" value={stats.firstPlaces[0]?.name ?? "없음"} />
        </section>
      ) : null}
      <section className="rounded-[20px] bg-[var(--card)] p-4 text-sm">
        {stats?.farthest ? (
          <p>
            가장 먼 곳 {stats.farthest.name} · {distanceLabel(stats.farthest.distanceMeters)}
          </p>
        ) : (
          <p>
            기준 위치를 설정해 주세요. <Link href="/settings/places" className="text-[var(--accent)]">장소 설정</Link>
          </p>
        )}
        {stats && stats.firstPlaces.length > 1 ? (
          <p className="mt-2 text-[var(--muted)]">처음 간 곳 {stats.firstPlaces.map((place) => place.name).join(", ")}</p>
        ) : null}
      </section>
    </div>
  );
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-[16px] bg-[var(--card)] px-2 py-3">
      <p className="text-xs text-[var(--muted)]">{label}</p>
      <p className="mt-1 truncate text-sm font-semibold">{value}</p>
    </div>
  );
}
