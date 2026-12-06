import type { ApiError } from "./types";

function readCookie(name: string) {
  const prefix = `${name}=`;
  const found = document.cookie.split("; ").find((row) => row.startsWith(prefix));
  return found ? decodeURIComponent(found.slice(prefix.length)) : null;
}

export function clearCsrf() {
  document.cookie = "XSRF-TOKEN=; Path=/; Max-Age=0";
}

export async function ensureCsrf() {
  let token = readCookie("XSRF-TOKEN");
  if (!token) {
    const response = await fetch("/api/v1/auth/csrf", { credentials: "include", cache: "no-store" });
    if (!response.ok) {
      throw new Error("보안 토큰을 받지 못했습니다.");
    }
    token = readCookie("XSRF-TOKEN");
  }
  if (!token) {
    throw new Error("보안 토큰을 받지 못했습니다.");
  }
  return token;
}

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  const method = init.method ?? "GET";
  if (init.body && !(init.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  if (method !== "GET" && method !== "HEAD") {
    headers.set("X-XSRF-TOKEN", await ensureCsrf());
  }
  const response = await fetch(path, { ...init, method, headers, credentials: "include", cache: "no-store" });
  if (response.status === 204) {
    return undefined as T;
  }
  const text = await response.text();
  const data = text ? JSON.parse(text) : null;
  if (!response.ok) {
    const error = new Error(data?.message ?? "요청에 실패했습니다.") as ApiError;
    error.code = data?.code;
    error.fields = data?.fields ?? [];
    error.photoId = data?.photoId;
    throw error;
  }
  return data as T;
}

export function fieldMessage(error: unknown, name: string) {
  if (!(error instanceof Error)) {
    return null;
  }
  const fields = (error as ApiError).fields;
  return fields?.find((field) => field.name === name)?.message ?? null;
}
