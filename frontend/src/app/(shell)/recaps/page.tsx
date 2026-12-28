"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import { Card } from "@/components/ui";
import { api } from "@/lib/api";

type ArchiveItem = {
  id: string;
  recapType: string;
  year: number;
  quarter: number | null;
  title: string;
  publishOn: string;
  locked: boolean;
  status: string;
  version: number;
  current: boolean;
  partial: boolean;
};

type Archive = { years: { year: number; items: ArchiveItem[] }[] };
type NextRecap = {
  publishOn: string | null;
  daysUntil: number | null;
  title: string | null;
  progress: { year: number; quarter: number; photoCount: number; memoryDays: number; placeCount: number };
};

export default function RecapsPage() {
  const [archive, setArchive] = useState<Archive | null>(null);
  const [next, setNext] = useState<NextRecap | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void Promise.all([api<Archive>("/api/v1/recaps"), api<NextRecap>("/api/v1/recaps/next")])
      .then(([list, upcoming]) => {
        setArchive(list);
        setNext(upcoming);
      })
      .catch(() => setError("리캡을 불러오지 못했습니다."));
  }, []);

  if (error) {
    return <main className="px-5 py-6">{error}</main>;
  }
  if (!archive || !next) {
    return <main className="px-5 py-6">불러오는 중</main>;
  }

  return (
    <main className="space-y-4 px-5 py-6">
      <h1 className="text-2xl font-semibold">리캡</h1>
      <Card>
        <p className="text-sm text-[var(--muted)]">다음 공개</p>
        <p className="mt-1 text-xl font-semibold">{next.title ?? "예정된 리캡이 없습니다"}</p>
        {next.publishOn ? (
          <p className="mt-2 text-sm">
            {next.publishOn} · {next.daysUntil === 0 ? "오늘" : `${next.daysUntil}일 남음`}
          </p>
        ) : null}
        <p className="mt-3 text-sm text-[var(--muted)]">
          이번 분기 진행 · 사진 {next.progress.photoCount} · 데이트 {next.progress.memoryDays} · 장소 {next.progress.placeCount}
        </p>
        <p className="mt-1 text-sm text-[var(--muted)]">리캡 결과와 다를 수 있음</p>
      </Card>
      {archive.years.map((year) => (
        <section key={year.year} className="space-y-2">
          <h2 className="font-semibold">{year.year}</h2>
          {year.items.map((item) =>
            item.locked ? (
              <Card key={item.id}>
                <p>{item.title}</p>
                <p className="mt-1 text-sm text-[var(--muted)]">잠김 · {item.publishOn}</p>
              </Card>
            ) : (
              <Link key={item.id} href={`/recaps/${item.id}`} className="block">
                <Card>
                  <p>{item.title}</p>
                  <p className="mt-1 text-sm text-[var(--muted)]">
                    {item.status === "READY" ? "열어 보기" : item.status === "FAILED" ? "생성 실패 · 다시 시도" : "준비 중"}
                    {item.partial ? " · 기간 종료 전 집계" : ""}
                    {item.version > 1 ? ` · ${item.version}번째` : ""}
                  </p>
                </Card>
              </Link>
            ),
          )}
        </section>
      ))}
      <Link href="/settings/recaps" className="inline-flex text-sm text-[var(--accent)]">
        리캡 설정
      </Link>
    </main>
  );
}
