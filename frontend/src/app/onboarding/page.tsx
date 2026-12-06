"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, fieldMessage } from "@/lib/api";
import type { Couple, Me } from "@/lib/types";

export default function OnboardingPage() {
  const router = useRouter();
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    api<Me>("/api/v1/auth/me")
      .then((me) => {
        if (me.coupleId) {
          router.replace("/");
        }
      })
      .catch(() => router.replace("/login"));
  }, [router]);

  async function onSubmit(formData: FormData) {
    setPending(true);
    setError(null);
    try {
      await api<Couple>("/api/v1/couples", {
        method: "POST",
        body: JSON.stringify({
          displayName: formData.get("displayName"),
          relationshipStartedOn: formData.get("relationshipStartedOn") || null,
          nickname: formData.get("nickname"),
        }),
      });
      router.push("/");
      router.refresh();
    } catch (caught) {
      setError(caught);
    } finally {
      setPending(false);
    }
  }

  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col justify-center px-5">
      <h1 className="mb-2 text-3xl font-semibold">우리 시작</h1>
      <p className="mb-6 text-sm text-[var(--muted)]">사귄 당일이 1일입니다. 시작일은 나중에 바꿀 수 있습니다.</p>
      <Card>
        <form action={onSubmit} className="space-y-4">
          <TextField label="닉네임" name="nickname" error={fieldMessage(error, "nickname")} />
          <TextField label="커플 이름" name="displayName" error={fieldMessage(error, "displayName")} />
          <TextField label="사귀기 시작한 날" name="relationshipStartedOn" type="date" />
          {error instanceof Error ? <p className="text-sm text-[var(--accent)]">{error.message}</p> : null}
          <Button disabled={pending}>{pending ? "저장하는 중" : "시작하기"}</Button>
        </form>
      </Card>
    </main>
  );
}
