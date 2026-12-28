import Link from "next/link";
import { ThemeSwitch } from "./theme-switch";

const links = [
  ["/settings/profile", "프로필"],
  ["/settings/couple", "커플 정보"],
  ["/settings/places", "장소와 지도"],
  ["/settings/recaps", "리캡"],
  ["/settings/anniversaries", "기념일"],
  ["/settings/notifications", "알림"],
  ["/settings/install", "앱 설치"],
  ["/settings/storage", "데이터와 저장공간"],
  ["/settings/privacy", "개인정보"],
] as const;

export default function SettingsPage() {
  return (
    <main>
      <h1 className="mb-4 text-2xl font-semibold">설정</h1>
      <div className="space-y-2">
        {links.map(([href, label]) => (
          <Link key={href} href={href} className="block rounded-[20px] bg-[var(--card)] px-4 py-3">
            {label}
          </Link>
        ))}
      </div>
      <ThemeSwitch />
    </main>
  );
}
