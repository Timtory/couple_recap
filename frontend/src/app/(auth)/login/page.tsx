"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, fieldMessage } from "@/lib/api";
import type { Me } from "@/lib/types";

export default function LoginPage() {
  const router = useRouter();
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(formData: FormData) {
    setPending(true);
    setError(null);
    try {
      const me = await api<Me>("/api/v1/auth/login", {
        method: "POST",
        body: JSON.stringify({
          loginId: formData.get("loginId"),
          password: formData.get("password"),
        }),
      });
      router.push(me.coupleId ? "/" : "/onboarding");
      router.refresh();
    } catch (caught) {
      setError(caught);
    } finally {
      setPending(false);
    }
  }

  const message = error instanceof Error ? error.message : null;

  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col justify-center px-5">
      <h1 className="mb-6 text-3xl font-semibold">Our Moments</h1>
      <Card>
        <form action={onSubmit} className="space-y-4">
          <TextField label="아이디" name="loginId" autoComplete="username" error={fieldMessage(error, "loginId")} />
          <TextField label="비밀번호" name="password" type="password" autoComplete="current-password" error={fieldMessage(error, "password")} />
          {message && !fieldMessage(error, "loginId") ? <p className="text-sm text-[var(--accent)]">{message}</p> : null}
          <Button disabled={pending}>{pending ? "들어가는 중" : "로그인"}</Button>
        </form>
      </Card>
      <p className="mt-6 text-sm text-[var(--muted)]">
        처음이라면 <Link href="/signup">첫 계정 만들기</Link>
        <span className="px-2">·</span>
        <Link href="/join">초대로 가입</Link>
      </p>
    </main>
  );
}
