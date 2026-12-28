"use client";

import Link from "next/link";
import { use, useEffect, useMemo, useRef, useState } from "react";
import { api } from "@/lib/api";

type Slide = {
  type: string;
  title: string;
  body: string | null;
  photoIds: (string | null)[];
  counts: { photos?: number; memoryDays?: number; places?: number; regions?: number };
};

type RecapDetail = {
  id: string;
  title?: string;
  recapType: string;
  year: number;
  quarter: number | null;
  partial: boolean;
  cutoffOn: string;
  version: number;
  snapshot: {
    slides: Slide[];
    counts: Slide["counts"];
    mapPoints: { placeId: string; name: string }[];
  };
  hiddenPhotoIds: string[];
  hasAudio: boolean;
};

type VersionItem = {
  id: string;
  version: number;
  current: boolean;
  status: string;
};

export default function RecapPlayerPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = use(params);
  const [recap, setRecap] = useState<RecapDetail | null>(null);
  const [versions, setVersions] = useState<VersionItem[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [index, setIndex] = useState(0);
  const [paused, setPaused] = useState(false);
  const [muted, setMuted] = useState(true);
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const touchX = useRef<number | null>(null);
  const hold = useRef<number | null>(null);
  const reduceMotion = typeof window !== "undefined" && window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  function load() {
    setError(null);
    void api<RecapDetail>(`/api/v1/recaps/${id}`)
      .then((detail) => {
        setRecap(detail);
        return api<VersionItem[]>(`/api/v1/recaps/${id}/versions`).then(setVersions).catch(() => setVersions([]));
      })
      .catch((caught: Error & { code?: string }) => {
        setRecap(null);
        setError(
          caught.code === "RECAP_LOCKED"
            ? "아직 공개되지 않은 리캡입니다."
            : caught.code === "RECAP_NOT_READY"
              ? "리캡을 아직 열 수 없습니다."
              : "리캡을 열 수 없습니다.",
        );
      });
  }

  useEffect(() => {
    load();
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [id]);

  const slides = useMemo(() => {
    if (!recap) {
      return [];
    }
    const hidden = new Set(recap.hiddenPhotoIds);
    return recap.snapshot.slides
      .map((slide) => ({
        ...slide,
        photoIds: (slide.photoIds ?? []).filter((photoId): photoId is string => typeof photoId === "string" && !hidden.has(photoId)),
      }))
      .filter((slide) => slide.photoIds.length > 0 || !["COVER", "MONTH_COVERS", "TOP_LIKED", "RANDOM", "BOTH_LIKED", "FIRST_LAST_PHOTO", "YEAR_COVERS"].includes(slide.type));
  }, [recap]);

  useEffect(() => {
    if (!recap || paused || reduceMotion || slides.length === 0) {
      return;
    }
    const timer = window.setTimeout(() => {
      setIndex((current) => (current + 1) % slides.length);
    }, 6000);
    return () => window.clearTimeout(timer);
  }, [index, paused, recap, reduceMotion, slides.length]);

  useEffect(() => {
    const audio = audioRef.current;
    if (!audio) {
      return;
    }
    audio.muted = muted;
    if (!muted) {
      void audio.play().catch(() => setMuted(true));
    }
  }, [muted, recap]);

  if (error) {
    return (
      <main className="px-5 py-6">
        <p>{error}</p>
        {error !== "아직 공개되지 않은 리캡입니다." ? (
          <button type="button" className="mt-4 block text-[var(--accent)]" onClick={() => load()}>
            다시 시도
          </button>
        ) : null}
        <Link href="/recaps" className="mt-4 inline-flex text-[var(--accent)]">
          보관함
        </Link>
      </main>
    );
  }
  if (!recap) {
    return <main className="px-5 py-6">불러오는 중</main>;
  }
  if (slides.length === 0) {
    return (
      <main className="px-5 py-6">
        <p>보여 줄 장면이 없습니다.</p>
        <Link href="/recaps" className="mt-4 inline-flex text-[var(--accent)]">
          보관함
        </Link>
      </main>
    );
  }

  const slide = slides[Math.min(index, slides.length - 1)];

  function go(delta: number) {
    setIndex((current) => Math.max(0, Math.min(slides.length - 1, current + delta)));
  }

  return (
    <main
      className="relative min-h-dvh bg-[var(--bg)] px-5 py-6"
      onClick={(event) => {
        const rect = event.currentTarget.getBoundingClientRect();
        go(event.clientX - rect.left < rect.width / 2 ? -1 : 1);
      }}
      onPointerDown={() => {
        hold.current = window.setTimeout(() => setPaused(true), 350);
      }}
      onPointerUp={() => {
        if (hold.current) {
          window.clearTimeout(hold.current);
        }
        setPaused(false);
      }}
      onTouchStart={(event) => {
        touchX.current = event.changedTouches[0]?.clientX ?? null;
      }}
      onTouchEnd={(event) => {
        const start = touchX.current;
        const end = event.changedTouches[0]?.clientX;
        if (start != null && end != null && Math.abs(end - start) > 40) {
          go(end < start ? 1 : -1);
        }
      }}
    >
      <div className="mb-4 flex gap-1">
        {slides.map((item, slideIndex) => (
          <span
            key={`${item.type}-${slideIndex}`}
            className={`h-1 flex-1 rounded-full ${slideIndex <= index ? "bg-[var(--accent)]" : "bg-[var(--line)]"}`}
          />
        ))}
      </div>
      <div className="mt-3 flex items-center justify-between gap-3 text-sm">
        <Link href="/recaps" className="text-[var(--accent)]" onClick={(event) => event.stopPropagation()}>
          보관함
        </Link>
        <button
          type="button"
          className="text-[var(--accent)]"
          onClick={(event) => {
            event.stopPropagation();
            setMuted((value) => !value);
          }}
        >
          {muted ? "소리 켜기" : "소리 끄기"}
        </button>
      </div>
      <div className="mt-3 flex items-center justify-between gap-3 text-sm">
        <button
          type="button"
          className="text-[var(--accent)]"
          disabled={busy}
          onClick={(event) => {
            event.stopPropagation();
            setBusy(true);
            void api<RecapDetail>(`/api/v1/recaps/${id}/regenerate`, { method: "POST" })
              .then((detail) => {
                window.location.href = `/recaps/${detail.id}`;
              })
              .catch(() => {
                setBusy(false);
                setError("다시 만들지 못했습니다.");
              });
          }}
        >
          {busy ? "다시 만드는 중" : "다시 만들기"}
        </button>
        {recap.version > 1 ? <span className="text-[var(--muted)]">{recap.version}번째</span> : null}
      </div>
      {versions.length > 1 ? (
        <p className="mt-2 text-sm text-[var(--muted)]" onClick={(event) => event.stopPropagation()}>
          이전 버전{" "}
          {versions
            .filter((item) => item.id !== recap.id)
            .map((item) => (
              <Link key={item.id} href={`/recaps/${item.id}`} className="mr-2 text-[var(--accent)]">
                {item.version}번째
              </Link>
            ))}
        </p>
      ) : null}
      <audio ref={audioRef} src="/api/v1/recap-audio" loop muted={muted} />
      <p className="mt-8 text-sm text-[var(--muted)]">
        {recap.year}
        {recap.quarter ? `년 ${recap.quarter}분기` : " 연말결산"}
        {recap.partial ? ` · 집계 기준 ${recap.cutoffOn}` : ""}
      </p>
      <h1 className="mt-2 text-3xl font-semibold">{slide.title}</h1>
      {slide.body ? <p className="mt-3 leading-7">{slide.body}</p> : null}
      {slide.type === "COUNTS" ? (
        <div className="mt-6 grid grid-cols-3 gap-3 text-center">
          <div>
            <p className="text-3xl font-semibold">{slide.counts.photos ?? recap.snapshot.counts.photos}</p>
            <p className="text-sm text-[var(--muted)]">사진</p>
          </div>
          <div>
            <p className="text-3xl font-semibold">{slide.counts.memoryDays ?? recap.snapshot.counts.memoryDays}</p>
            <p className="text-sm text-[var(--muted)]">데이트</p>
          </div>
          <div>
            <p className="text-3xl font-semibold">{slide.counts.places ?? recap.snapshot.counts.places}</p>
            <p className="text-sm text-[var(--muted)]">장소</p>
          </div>
        </div>
      ) : null}
      {slide.type === "MAP" ? (
        <ul className="mt-6 space-y-2">
          {recap.snapshot.mapPoints.map((point) => (
            <li key={point.placeId}>{point.name}</li>
          ))}
        </ul>
      ) : null}
      <div className="mt-6 grid grid-cols-2 gap-3">
        {slide.photoIds.map((photoId) => (
          // eslint-disable-next-line @next/next/no-img-element
          <img
            key={photoId}
            src={`/api/v1/photos/${photoId}/files/preview`}
            alt=""
            className="aspect-square w-full rounded-[16px] object-cover"
          />
        ))}
      </div>
    </main>
  );
}
