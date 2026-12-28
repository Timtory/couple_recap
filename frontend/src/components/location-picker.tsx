"use client";

import { useEffect, useRef } from "react";
import "maplibre-gl/dist/maplibre-gl.css";

export function LocationPicker({
  latitude,
  longitude,
  onPick,
}: {
  latitude: number | null;
  longitude: number | null;
  onPick: (latitude: number, longitude: number) => void;
}) {
  const node = useRef<HTMLDivElement | null>(null);
  const pick = useRef(onPick);
  pick.current = onPick;

  useEffect(() => {
    const container = node.current;
    if (!container) return;
    let remove = () => {};
    let cancelled = false;
    void import("maplibre-gl").then((maplibregl) => {
      maplibregl.setWorkerUrl("/maplibre-gl-worker.mjs");
      if (cancelled || !node.current) return;
      const map = new maplibregl.Map({
        container: node.current,
        style: "https://tiles.openfreemap.org/styles/liberty",
        center: [longitude ?? 126.978, latitude ?? 37.5665],
        zoom: latitude == null ? 6 : 14,
      });
      const marker = new maplibregl.Marker({ color: "#c96b84" });
      if (latitude != null && longitude != null) {
        marker.setLngLat([longitude, latitude]).addTo(map);
      }
      map.on("click", (event) => {
        marker.setLngLat(event.lngLat).addTo(map);
        pick.current(Number(event.lngLat.lat.toFixed(7)), Number(event.lngLat.lng.toFixed(7)));
      });
      remove = () => map.remove();
    });
    return () => {
      cancelled = true;
      remove();
    };
  }, [latitude, longitude]);

  return <div ref={node} className="overflow-hidden rounded-[16px]" style={{ height: 224 }} />;
}
