"use client";

import { useRouter } from "next/navigation";
import { Button, Card } from "@/components/ui";
import { api, clearCsrf } from "@/lib/api";

export default function PrivacyPage() {
  const router = useRouter();

  async function logout() {
    await api("/api/v1/auth/logout", { method: "POST" });
    clearCsrf();
    router.push("/login");
    router.refresh();
  }

  return (
    <main className="space-y-4">
      <h1 className="text-2xl font-semibold">개인정보</h1>
      <Card>
        <p className="leading-7 text-[var(--muted)]">계정 삭제와 커플 데이터 삭제는 탈퇴 정책을 정한 뒤에 연결합니다.</p>
        <Button className="mt-4" type="button" onClick={logout}>
          로그아웃
        </Button>
      </Card>
    </main>
  );
}
