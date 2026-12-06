"use client";

import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api } from "@/lib/api";
import type { Anniversary, Upcoming } from "@/lib/types";

export default function AnniversariesPage() {
  const [items, setItems] = useState<Anniversary[]>([]);
  const [upcoming, setUpcoming] = useState<Upcoming[]>([]);
  const [error, setError] = useState<string | null>(null);

  async function reload() {
    const [stored, next] = await Promise.all([
      api<Anniversary[]>("/api/v1/anniversaries"),
      api<Upcoming[]>("/api/v1/anniversaries/upcoming?limit=5"),
    ]);
    setItems(stored);
    setUpcoming(next);
  }

  useEffect(() => {
    reload().catch((caught: Error) => setError(caught.message));
  }, []);

  async function create(formData: FormData) {
    setError(null);
    const recurrence = String(formData.get("recurrence"));
    try {
      await api("/api/v1/anniversaries", {
        method: "POST",
        body: JSON.stringify({
          kind: formData.get("kind"),
          title: formData.get("title"),
          recurrence,
          month: recurrence === "YEARLY" ? Number(formData.get("month")) : null,
          day: recurrence === "YEARLY" ? Number(formData.get("day")) : null,
          occursOn: recurrence === "ONCE" ? formData.get("occursOn") : null,
        }),
      });
      await reload();
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : "저장하지 못했습니다.");
    }
  }

  async function remove(id: string) {
    await api(`/api/v1/anniversaries/${id}`, { method: "DELETE" });
    await reload();
  }

  return (
    <main className="space-y-4">
      <h1 className="text-2xl font-semibold">기념일</h1>
      <Card>
        <p className="text-sm text-[var(--muted)]">100일과 주년은 시작일에서 자동으로 계산됩니다.</p>
        <ul className="mt-3 space-y-2">
          {upcoming.map((item) => (
            <li key={`${item.source}-${item.title}-${item.occursOn}`}>
              {item.title} · {item.daysUntil === 0 ? "오늘" : `${item.daysUntil}일 남음`}
            </li>
          ))}
        </ul>
      </Card>
      <Card>
        <form action={create} className="space-y-4">
          <TextField label="이름" name="title" />
          <label className="block text-sm">
            종류
            <select name="kind" className="mt-2" defaultValue="CUSTOM">
              <option value="CUSTOM">직접 입력</option>
              <option value="BIRTHDAY">생일</option>
            </select>
          </label>
          <label className="block text-sm">
            반복
            <select name="recurrence" className="mt-2" defaultValue="YEARLY">
              <option value="YEARLY">매년</option>
              <option value="ONCE">한 번</option>
            </select>
          </label>
          <TextField label="월" name="month" type="number" min={1} max={12} />
          <TextField label="일" name="day" type="number" min={1} max={31} />
          <TextField label="한 번인 경우의 날짜" name="occursOn" type="date" />
          <Button>추가</Button>
        </form>
      </Card>
      <ul className="space-y-2">
        {items.map((item) => (
          <li key={item.id} className="flex items-center justify-between rounded-[20px] bg-[var(--card)] px-4 py-3">
            <span>{item.title}</span>
            <button type="button" className="text-sm text-[var(--accent)]" onClick={() => remove(item.id)}>
              삭제
            </button>
          </li>
        ))}
      </ul>
      {error ? <p className="text-sm text-[var(--accent)]">{error}</p> : null}
    </main>
  );
}
