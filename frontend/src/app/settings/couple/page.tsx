"use client";

import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, ensureCsrf, fieldMessage } from "@/lib/api";
import type { Couple } from "@/lib/types";

export default function CoupleSettingsPage() {
  const [couple, setCouple] = useState<Couple | null>(null);
  const [code, setCode] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [message, setMessage] = useState<string | null>(null);

  useEffect(() => {
    api<Couple>("/api/v1/couples/current").then(setCouple).catch((caught) => setError(caught));
  }, []);

  async function save(formData: FormData) {
    setError(null);
    try {
      const updated = await api<Couple>("/api/v1/couples/current", {
        method: "PATCH",
        body: JSON.stringify({
          displayName: formData.get("displayName"),
          relationshipStartedOn: formData.get("relationshipStartedOn") || null,
        }),
      });
      setCouple(updated);
      setMessage("저장했습니다.");
    } catch (caught) {
      setError(caught);
    }
  }

  async function invite() {
    setError(null);
    try {
      const issued = await api<{ code: string }>("/api/v1/couples/current/invitations", { method: "POST" });
      setCode(issued.code);
    } catch (caught) {
      setError(caught);
    }
  }

  async function upload(formData: FormData) {
    setError(null);
    const token = await ensureCsrf();
    const response = await fetch("/api/v1/couples/current/profile-image", {
      method: "POST",
      body: formData,
      credentials: "include",
      headers: { "X-XSRF-TOKEN": token },
    });
    if (!response.ok) {
      const body = await response.json().catch(() => null);
      setError(new Error(body?.message ?? "이미지를 올리지 못했습니다."));
      return;
    }
    setCouple((current) => (current ? { ...current, hasProfileImage: true } : current));
    setMessage("프로필 이미지를 바꿨습니다.");
  }

  if (!couple && !error) {
    return <p>불러오는 중</p>;
  }

  return (
    <main className="space-y-4">
      <h1 className="text-2xl font-semibold">커플</h1>
      <Card>
        <form action={save} className="space-y-4">
          <TextField label="커플 이름" name="displayName" defaultValue={couple?.displayName ?? ""} error={fieldMessage(error, "displayName")} />
          <TextField label="사귀기 시작한 날" name="relationshipStartedOn" type="date" defaultValue={couple?.relationshipStartedOn ?? ""} />
          <Button>저장</Button>
        </form>
      </Card>
      <Card>
        <form action={upload} className="space-y-4">
          <label className="block text-sm">
            프로필 이미지
            <input className="mt-2" type="file" name="file" accept="image/jpeg,image/png,image/webp" />
          </label>
          <Button>이미지 올리기</Button>
        </form>
      </Card>
      <Card>
        <p className="text-sm text-[var(--muted)]">상대에게 보낼 초대 코드는 이 화면에서만 한 번 보입니다.</p>
        <Button className="mt-4" type="button" onClick={invite}>
          초대 코드 만들기
        </Button>
        {code ? <p className="mt-4 break-all text-lg font-semibold">{code}</p> : null}
      </Card>
      {message ? <p className="text-sm">{message}</p> : null}
      {error instanceof Error ? <p className="text-sm text-[var(--accent)]">{error.message}</p> : null}
    </main>
  );
}
