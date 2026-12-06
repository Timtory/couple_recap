import { cookies } from "next/headers";
import type { Anniversary, Couple, Home, Me, Upcoming } from "./types";

const origin = process.env.API_ORIGIN ?? "http://127.0.0.1:8080";

async function serverGet<T>(path: string): Promise<T | null> {
  const cookieStore = await cookies();
  let response: Response;
  try {
    response = await fetch(`${origin}${path}`, {
      headers: { cookie: cookieStore.toString() },
      cache: "no-store",
    });
  } catch {
    return null;
  }
  if (response.status === 401 || response.status === 404) {
    return null;
  }
  if (!response.ok) {
    throw new Error("요청에 실패했습니다.");
  }
  return (await response.json()) as T;
}

export function fetchMe() {
  return serverGet<Me>("/api/v1/auth/me");
}

export function fetchCouple() {
  return serverGet<Couple>("/api/v1/couples/current");
}

export function fetchUpcoming() {
  return serverGet<Upcoming[]>("/api/v1/anniversaries/upcoming?limit=5");
}

export function fetchAnniversaries() {
  return serverGet<Anniversary[]>("/api/v1/anniversaries");
}

export function fetchHome() {
  return serverGet<Home>("/api/v1/home");
}
