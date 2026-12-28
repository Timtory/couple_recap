"use client";

import Link from "next/link";
import { useEffect, useRef, useState, type FormEvent } from "react";
import { api } from "@/lib/api";
import type { MemoryCard, MonthStats, PhotoCard } from "@/lib/types";

type View = "calendar" | "timeline" | "gallery";

type CalendarDay = { date: string; memoryCount: number; thumbnailPhotoId: string | null };

export function MemoryBrowser() {
  const [view, setView] = useState<View>("calendar");
  const [cursorMonth, setCursorMonth] = useState(() => {
    const now = new Date();
    return { year: now.getFullYear(), month: now.getMonth() + 1 };
  });
  const [days, setDays] = useState<CalendarDay[]>([]);
  const [stats, setStats] = useState<MonthStats | null>(null);
  const [memories, setMemories] = useState<MemoryCard[]>([]);
  const [memoryCursor, setMemoryCursor] = useState<string | null>(null);
  const [photos, setPhotos] = useState<PhotoCard[]>([]);
  const [places, setPlaces] = useState<{ id: string; name: string }[]>([]);
  const [photoCursor, setPhotoCursor] = useState<string | null>(null);
  const [query, setQuery] = useState("");
  const [searching, setSearching] = useState(false);
  const galleryEnd = useRef<HTMLDivElement | null>(null);
  const photoCursorRef = useRef<string | null>(null);

  useEffect(() => {
    const from = `${cursorMonth.year}-${String(cursorMonth.month).padStart(2, "0")}-01`;
    const end = new Date(cursorMonth.year, cursorMonth.month, 1);
    const to = `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, "0")}-01`;
    void api<{ days: CalendarDay[] }>(`/api/v1/calendar?from=${from}&to=${to}`).then((result) => setDays(result.days));
    void api<MonthStats>(`/api/v1/highlights/${cursorMonth.year}/${cursorMonth.month}`).then(setStats);
  }, [cursorMonth]);

  useEffect(() => {
    if (view === "timeline" && memories.length === 0) {
      void loadMemories(null);
    }
    if (view === "gallery" && photos.length === 0) {
      void loadPhotos(null);
    }
  }, [view, memories.length, photos.length]);

  async function loadMemories(cursor: string | null) {
    const page = await api<{ items: MemoryCard[]; nextCursor: string | null }>(
      `/api/v1/memories?limit=20${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ""}`,
    );
    setMemories((current) => (cursor ? [...current, ...page.items] : page.items));
    setMemoryCursor(page.nextCursor);
  }

  async function loadPhotos(cursor: string | null) {
    const page = await api<{ items: PhotoCard[]; nextCursor: string | null }>(
      `/api/v1/photos?limit=30${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ""}`,
    );
    setPhotos((current) => (cursor ? [...current, ...page.items] : page.items));
    setPhotoCursor(page.nextCursor);
    photoCursorRef.current = page.nextCursor;
  }

  useEffect(() => {
    const node = galleryEnd.current;
    if (!node || view !== "gallery") {
      return;
    }
    const observer = new IntersectionObserver((entries) => {
      if (entries.some((entry) => entry.isIntersecting) && photoCursorRef.current) {
        const next = photoCursorRef.current;
        photoCursorRef.current = null;
        void loadPhotos(next);
      }
    });
    observer.observe(node);
    return () => observer.disconnect();
  }, [view, photos.length]);

  async function search(event: FormEvent) {
    event.preventDefault();
    setSearching(true);
    const result = await api<{ memories: MemoryCard[]; photos: PhotoCard[]; places?: { id: string; name: string }[] }>(
      `/api/v1/search?q=${encodeURIComponent(query)}`,
    );
    setMemories(result.memories);
    setPhotos(result.photos);
    setPlaces(result.places ?? []);
    setMemoryCursor(null);
    setPhotoCursor(null);
    setView("timeline");
    setSearching(false);
  }

  const first = new Date(cursorMonth.year, cursorMonth.month - 1, 1);
  const blanks = first.getDay();
  const count = new Date(cursorMonth.year, cursorMonth.month, 0).getDate();
  const byDate = new Map(days.map((day) => [day.date, day]));

  return (
    <div className="space-y-4">
      <div className="flex gap-2">
        {(
          [
            ["calendar", "달력"],
            ["timeline", "타임라인"],
            ["gallery", "갤러리"],
          ] as const
        ).map(([id, label]) => (
          <button
            key={id}
            type="button"
            className={`rounded-full px-4 text-sm ${view === id ? "bg-[var(--accent)] text-white" : "bg-[var(--card)]"}`}
            onClick={() => setView(id)}
          >
            {label}
          </button>
        ))}
      </div>
      <form onSubmit={search} className="flex gap-2">
        <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="제목, 내용, 태그" aria-label="검색" />
        <button type="submit" className="shrink-0 rounded-[14px] bg-[var(--card)] px-4 text-sm" disabled={searching}>
          검색
        </button>
      </form>
      {view === "calendar" ? (
        <section className="rounded-[20px] bg-[var(--card)] p-4">
          <div className="mb-3 flex items-center justify-between">
            <button type="button" onClick={() => shift(-1)} aria-label="이전 달">
              이전
            </button>
            <p className="font-semibold">
              {cursorMonth.year}년 {cursorMonth.month}월
            </p>
            <button type="button" onClick={() => shift(1)} aria-label="다음 달">
              다음
            </button>
          </div>
          {stats ? (
            <p className="mb-3 text-sm text-[var(--muted)]">
              데이트 {stats.dateCount} · 사진 {stats.photoCount}
              {stats.coverPhotoId ? (stats.coverPinned ? " · 표지 고정" : " · 자동 표지") : ""}
            </p>
          ) : null}
          <div className="grid grid-cols-7 gap-1 text-center text-sm">
            {["일", "월", "화", "수", "목", "금", "토"].map((label) => (
              <span key={label} className="text-[var(--muted)]">
                {label}
              </span>
            ))}
            {Array.from({ length: blanks }, (_, index) => (
              <span key={`blank-${index}`} />
            ))}
            {Array.from({ length: count }, (_, index) => {
              const day = index + 1;
              const date = `${cursorMonth.year}-${String(cursorMonth.month).padStart(2, "0")}-${String(day).padStart(2, "0")}`;
              const marked = byDate.get(date);
              return (
                <span key={date} className={marked ? "rounded-full bg-[var(--accent)] text-white" : ""}>
                  {day}
                </span>
              );
            })}
          </div>
        </section>
      ) : null}
      {view === "timeline" ? (
        <ul className="space-y-3">
          {places.map((place) => (
            <li key={place.id}>
              <Link href={`/map/places/${place.id}`} className="block rounded-[20px] bg-[var(--card)] p-4">
                <p className="text-sm text-[var(--muted)]">장소</p>
                <h2 className="mt-1 text-lg font-semibold">{place.name}</h2>
              </Link>
            </li>
          ))}
          {memories.map((memory) => (
            <li key={memory.id}>
              <Link href={`/memories/${memory.id}`} className="block rounded-[20px] bg-[var(--card)] p-4">
                <p className="text-sm text-[var(--muted)]">{memory.memoryDate}</p>
                <h2 className="mt-1 text-lg font-semibold">{memory.title}</h2>
              </Link>
            </li>
          ))}
          {memoryCursor ? (
            <button type="button" className="text-sm text-[var(--accent)]" onClick={() => void loadMemories(memoryCursor)}>
              더 보기
            </button>
          ) : null}
        </ul>
      ) : null}
      {view === "gallery" ? (
        <div>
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
          <div ref={galleryEnd} className="h-8" />
        </div>
      ) : null}
    </div>
  );

  function shift(delta: number) {
    setCursorMonth((current) => {
      const date = new Date(current.year, current.month - 1 + delta, 1);
      return { year: date.getFullYear(), month: date.getMonth() + 1 };
    });
  }
}
