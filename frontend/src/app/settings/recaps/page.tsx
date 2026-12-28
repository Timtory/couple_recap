"use client";

import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, ensureCsrf } from "@/lib/api";

type Policy = { month: number; day: number; nextYear: boolean };

export default function RecapSettingsPage() {
  const [policy, setPolicy] = useState<Policy | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void api<Policy>("/api/v1/recap-policy").then(setPolicy).catch(() => setError("설정을 불러오지 못했습니다."));
  }, []);

  async function save(formData: FormData) {
    setError(null);
    try {
      const updated = await api<Policy>("/api/v1/recap-policy", {
        method: "PUT",
        body: JSON.stringify({
          month: Number(formData.get("month")),
          day: Number(formData.get("day")),
          nextYear: formData.get("nextYear") === "on",
        }),
      });
      setPolicy(updated);
      setMessage("공개일을 저장했습니다. 이미 열린 리캡은 다시 잠기지 않습니다.");
    } catch {
      setError("공개일을 저장하지 못했습니다.");
    }
  }

  async function upload(formData: FormData) {
    setError(null);
    if (formData.get("licenseConfirmed") !== "on") {
      setError("직접 권리를 가진 파일만 등록할 수 있습니다.");
      return;
    }
    const token = await ensureCsrf();
    const body = new FormData();
    const file = formData.get("file");
    if (file instanceof File) {
      body.set("file", file);
    }
    const response = await fetch("/api/v1/recap-audio?licenseConfirmed=true", {
      method: "POST",
      body,
      credentials: "include",
      headers: { "X-XSRF-TOKEN": token },
    });
    if (!response.ok) {
      setError("배경음을 올리지 못했습니다.");
      return;
    }
    setMessage("배경음을 등록했습니다.");
  }

  async function removeAudio() {
    await api("/api/v1/recap-audio", { method: "DELETE" });
    setMessage("기본 배경음으로 되돌렸습니다.");
  }

  if (!policy && !error) {
    return <p>불러오는 중</p>;
  }

  return (
    <main className="space-y-4">
      <h1 className="text-2xl font-semibold">리캡</h1>
      {policy ? (
        <Card>
          <form action={save} className="space-y-4">
            <TextField label="연말 공개 월" name="month" type="number" defaultValue={policy.month} />
            <TextField label="연말 공개 일" name="day" type="number" defaultValue={policy.day} />
            <label className="flex items-center gap-2 text-sm">
              <input name="nextYear" type="checkbox" defaultChecked={policy.nextYear} className="h-5 w-5" />
              다음 해에 공개
            </label>
            <Button>저장</Button>
          </form>
        </Card>
      ) : null}
      <Card>
        <form action={upload} className="space-y-4">
          <p className="text-sm">기본 배경음은 이 서비스를 위해 만든 신나는 연주곡입니다. 다른 곡을 쓰려면 직접 권리를 가진 파일만 등록하세요.</p>
          <input name="file" type="file" accept="audio/mpeg,audio/mp4,audio/aac,.mp3,.m4a" />
          <label className="flex items-center gap-2 text-sm">
            <input name="licenseConfirmed" type="checkbox" className="h-5 w-5" />
            이 파일의 권리를 가지고 있습니다
          </label>
          <Button>배경음 등록</Button>
        </form>
        <button type="button" className="mt-3 text-sm text-[var(--accent)]" onClick={() => void removeAudio()}>
          기본 배경음으로 되돌리기
        </button>
      </Card>
      {message ? <p className="text-sm">{message}</p> : null}
      {error ? <p className="text-sm text-[var(--accent)]">{error}</p> : null}
    </main>
  );
}
