"use client";

import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, fieldMessage } from "@/lib/api";
import type { Me } from "@/lib/types";

export default function ProfilePage() {
  const [me, setMe] = useState<Me | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<unknown>(null);

  useEffect(() => {
    api<Me>("/api/v1/auth/me").then(setMe).catch((caught) => setError(caught));
  }, []);

  async function saveProfile(formData: FormData) {
    setError(null);
    try {
      const updated = await api<Me>("/api/v1/users/me", {
        method: "PATCH",
        body: JSON.stringify({
          displayName: formData.get("displayName"),
          nickname: formData.get("nickname"),
        }),
      });
      setMe(updated);
      setMessage("저장했습니다.");
    } catch (caught) {
      setError(caught);
    }
  }

  async function savePassword(formData: FormData) {
    setError(null);
    setMessage(null);
    try {
      await api("/api/v1/users/me/password", {
        method: "PUT",
        body: JSON.stringify({
          currentPassword: formData.get("currentPassword"),
          newPassword: formData.get("newPassword"),
        }),
      });
      setMessage("비밀번호를 바꿨습니다.");
    } catch (caught) {
      setError(caught);
    }
  }

  if (!me) {
    return <p>{error instanceof Error ? error.message : "불러오는 중"}</p>;
  }

  return (
    <main className="space-y-4">
      <h1 className="text-2xl font-semibold">프로필</h1>
      <Card>
        <form action={saveProfile} className="space-y-4">
          <TextField label="아이디" name="loginId" defaultValue={me.loginId} readOnly />
          <TextField label="이름" name="displayName" defaultValue={me.displayName} error={fieldMessage(error, "displayName")} />
          <TextField label="닉네임" name="nickname" defaultValue={me.nickname ?? ""} error={fieldMessage(error, "nickname")} />
          <Button>저장</Button>
        </form>
      </Card>
      <Card>
        <form action={savePassword} className="space-y-4">
          <TextField label="현재 비밀번호" name="currentPassword" type="password" />
          <TextField label="새 비밀번호" name="newPassword" type="password" error={fieldMessage(error, "password")} />
          <Button>비밀번호 변경</Button>
        </form>
      </Card>
      {message ? <p className="text-sm">{message}</p> : null}
      {error instanceof Error ? <p className="text-sm text-[var(--accent)]">{error.message}</p> : null}
    </main>
  );
}
