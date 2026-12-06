"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button, Card, TextField } from "@/components/ui";
import { api, fieldMessage } from "@/lib/api";
import type { Me } from "@/lib/types";

export default function SignupPage() {
  const router = useRouter();
  const [inviteRequired, setInviteRequired] = useState<boolean | null>(null);
  const [error, setError] = useState<unknown>(null);
  const [pending, setPending] = useState(false);

  useEffect(() => {
    fetch("/api/v1/auth/registration", { cache: "no-store" })
      .then((response) => response.json())
      .then((body: { inviteRequired: boolean }) => setInviteRequired(body.inviteRequired))
      .catch(() => setInviteRequired(null));
  }, []);

  async function onSubmit(formData: FormData) {
    setPending(true);
    setError(null);
    try {
      await api<Me>("/api/v1/auth/signup", {
        method: "POST",
        body: JSON.stringify({
          loginId: formData.get("loginId"),
          password: formData.get("password"),
          displayName: formData.get("displayName"),
        }),
      });
      router.push("/onboarding");
      router.refresh();
    } catch (caught) {
      setError(caught);
    } finally {
      setPending(false);
    }
  }

  return (
    <main className="mx-auto flex min-h-dvh max-w-lg flex-col justify-center px-5">
      <h1 className="mb-2 text-3xl font-semibold">첫 계정</h1>
      <p className="mb-6 text-sm text-[var(--muted)]">서버에 계정이 없을 때만 초대 없이 만들 수 있습니다.</p>
      {inviteRequired ? (
        <Card>
          <p>이미 계정이 있습니다. 초대 코드로 가입해 주세요.</p>
          <Link href="/join" className="mt-4 inline-flex text-[var(--accent)]">
            초대로 가입
          </Link>
        </Card>
      ) : (
        <Card>
          <form action={onSubmit} className="space-y-4">
            <TextField label="아이디" name="loginId" autoComplete="username" error={fieldMessage(error, "loginId")} />
            <TextField label="이름" name="displayName" error={fieldMessage(error, "displayName")} />
            <TextField label="비밀번호" name="password" type="password" autoComplete="new-password" error={fieldMessage(error, "password")} />
            {error instanceof Error ? <p className="text-sm text-[var(--accent)]">{error.message}</p> : null}
            <Button disabled={pending || inviteRequired === null}>{pending ? "만드는 중" : "계정 만들기"}</Button>
          </form>
        </Card>
      )}
      <Link href="/login" className="mt-6 text-sm text-[var(--muted)]">
        로그인
      </Link>
    </main>
  );
}
