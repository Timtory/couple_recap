"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, fieldMessage } from "@/lib/api";
import type { Me } from "@/lib/types";

export default function JoinPage() {
  const router = useRouter();
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  async function onSubmit(formData: FormData) {
    setPending(true);
    setError(null);
    try {
      await api<Me>("/api/v1/auth/signup", {
        method: "POST",
        body: JSON.stringify({
          invitationCode: formData.get("invitationCode"),
          loginId: formData.get("loginId"),
          password: formData.get("password"),
          displayName: formData.get("displayName"),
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
      <h1 className="mb-6 text-3xl font-semibold">초대로 가입</h1>
      <Card>
        <form action={onSubmit} className="space-y-4">
          <TextField label="초대 코드" name="invitationCode" error={fieldMessage(error, "invitationCode")} />
          <TextField label="아이디" name="loginId" autoComplete="username" error={fieldMessage(error, "loginId")} />
          <TextField label="이름" name="displayName" error={fieldMessage(error, "displayName")} />
          <TextField label="닉네임" name="nickname" error={fieldMessage(error, "nickname")} />
          <TextField label="비밀번호" name="password" type="password" autoComplete="new-password" error={fieldMessage(error, "password")} />
          {error instanceof Error ? <p className="text-sm text-[var(--accent)]">{error.message}</p> : null}
          <Button disabled={pending}>{pending ? "가입하는 중" : "가입하기"}</Button>
        </form>
      </Card>
      <Link href="/login" className="mt-6 text-sm text-[var(--muted)]">
        로그인
      </Link>
    </main>
  );
}
