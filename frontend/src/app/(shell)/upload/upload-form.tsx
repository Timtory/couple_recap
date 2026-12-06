"use client";

import { useState } from "react";
import { ensureCsrf } from "@/lib/api";
import type { PhotoDetail } from "@/lib/types";

type Item = {
  key: string;
  name: string;
  progress: number;
  status: "대기" | "올리는 중" | "처리 중" | "완료" | "실패" | "중복";
  photoId?: string;
  needsDate: boolean;
  message?: string;
};

export function UploadForm() {
  const [items, setItems] = useState<Item[]>([]);
  const [takenOn, setTakenOn] = useState("");

  function addFiles(files: FileList | null) {
    if (!files || files.length === 0) {
      return;
    }
    const next = Array.from(files).map((file) => ({
      key: `${file.name}-${file.size}-${file.lastModified}-${Math.random()}`,
      name: file.name,
      progress: 0,
      status: "대기" as const,
      needsDate: false,
      file,
    }));
    setItems((current) => [...current, ...next.map(({ file: _file, ...item }) => item)]);
    void run(next);
  }

  async function run(batch: Array<Item & { file: File }>) {
    const queue = [...batch];
    const workers = Array.from({ length: Math.min(2, queue.length) }, async () => {
      while (queue.length > 0) {
        const item = queue.shift();
        if (!item) {
          return;
        }
        await send(item);
      }
    });
    await Promise.all(workers);
  }

  async function send(item: Item & { file: File }) {
    update(item.key, { status: "올리는 중", progress: 0, message: undefined });
    try {
      const token = await ensureCsrf();
      const result = await postFile(item.file, token, takenOn, (progress) => update(item.key, { progress }));
      if ("photoId" in result && result.duplicate) {
        update(item.key, { status: "중복", progress: 1, photoId: result.photoId, message: "이미 올린 사진입니다." });
        return;
      }
      update(item.key, { status: "처리 중", progress: 1, photoId: result.id });
      const photo = await waitReady(result.id);
      update(item.key, {
        status: photo.status === "READY" ? "완료" : "실패",
        needsDate: photo.status === "READY" && photo.takenOn == null,
        message: photo.status === "FAILED" ? "미리보기를 만들지 못했습니다. 다시 시도해 주세요." : undefined,
      });
    } catch (error) {
      update(item.key, { status: "실패", message: error instanceof Error ? error.message : "올리지 못했습니다." });
    }
  }

  function update(key: string, patch: Partial<Item>) {
    setItems((current) => current.map((item) => (item.key === key ? { ...item, ...patch } : item)));
  }

  return (
    <div className="space-y-4">
      <label className="block text-sm">
        촬영일 (없으면 비워 두세요)
        <input type="date" value={takenOn} onChange={(event) => setTakenOn(event.target.value)} className="mt-2" />
      </label>
      <div className="grid grid-cols-2 gap-3">
        <label className="flex items-center justify-center rounded-[14px] bg-[var(--accent)] px-3 text-sm text-white">
          갤러리
          <input
            aria-label="갤러리에서 선택"
            className="sr-only"
            type="file"
            accept="image/jpeg,image/png,image/webp,image/heic,.heic,.heif"
            multiple
            onChange={(event) => {
              addFiles(event.target.files);
              event.target.value = "";
            }}
          />
        </label>
        <label className="flex items-center justify-center rounded-[14px] border border-[var(--line)] px-3 text-sm">
          카메라
          <input
            aria-label="카메라로 촬영"
            className="sr-only"
            type="file"
            accept="image/*"
            capture="environment"
            onChange={(event) => {
              addFiles(event.target.files);
              event.target.value = "";
            }}
          />
        </label>
      </div>
      <ul className="space-y-3">
        {items.map((item) => (
          <li key={item.key} className="rounded-[16px] bg-[var(--card)] p-4">
            <p className="truncate text-sm">{item.name}</p>
            <p className="mt-1 text-sm text-[var(--muted)]">{item.status}</p>
            <div className="mt-2 h-2 overflow-hidden rounded-full bg-[var(--line)]">
              <div className="h-full bg-[var(--accent)]" style={{ width: `${Math.round(item.progress * 100)}%` }} />
            </div>
            {item.message ? <p className="mt-2 text-sm">{item.message}</p> : null}
            {item.needsDate ? (
              <label className="mt-3 block text-sm">
                촬영일을 입력하면 그 달 사진 수에 들어갑니다.
                <input
                  type="date"
                  className="mt-2"
                  onChange={(event) => {
                    if (item.photoId && event.target.value) {
                      void saveDate(item.photoId, event.target.value).then(() => update(item.key, { needsDate: false }));
                    }
                  }}
                />
              </label>
            ) : null}
            {item.status === "실패" && item.photoId ? (
              <button
                type="button"
                className="mt-3 text-sm text-[var(--accent)]"
                onClick={() => {
                  void retry(item.photoId!).then(() => update(item.key, { status: "처리 중" }));
                }}
              >
                다시 시도
              </button>
            ) : null}
          </li>
        ))}
      </ul>
    </div>
  );
}

function postFile(file: File, token: string, takenOn: string, onProgress: (value: number) => void) {
  return new Promise<{ id: string; status: string; duplicate?: boolean; photoId?: string }>((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open("POST", "/api/v1/photos");
    xhr.withCredentials = true;
    xhr.setRequestHeader("X-XSRF-TOKEN", token);
    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable) {
        onProgress(event.loaded / event.total);
      }
    };
    xhr.onload = () => {
      const data = xhr.responseText ? JSON.parse(xhr.responseText) : {};
      if (xhr.status === 409 && data.code === "DUPLICATE_PHOTO") {
        resolve({ id: data.photoId, status: "DUPLICATE", duplicate: true, photoId: data.photoId });
        return;
      }
      if (xhr.status < 200 || xhr.status >= 300) {
        reject(new Error(data.message ?? "사진을 올리지 못했습니다."));
        return;
      }
      resolve(data);
    };
    xhr.onerror = () => reject(new Error("사진을 올리지 못했습니다."));
    const body = new FormData();
    body.append("file", file);
    if (takenOn) {
      body.append("takenOn", takenOn);
    }
    xhr.send(body);
  });
}

async function waitReady(id: string): Promise<PhotoDetail> {
  for (let attempt = 0; attempt < 40; attempt += 1) {
    const response = await fetch(`/api/v1/photos/${id}`, { credentials: "include", cache: "no-store" });
    if (!response.ok) {
      throw new Error("사진 상태를 확인하지 못했습니다.");
    }
    const photo = (await response.json()) as PhotoDetail;
    if (photo.status === "READY" || photo.status === "FAILED") {
      return photo;
    }
    await new Promise((resolve) => setTimeout(resolve, 700));
  }
  throw new Error("사진 처리가 오래 걸립니다. 잠시 후 목록에서 확인해 주세요.");
}

async function saveDate(id: string, takenOn: string) {
  const token = await ensureCsrf();
  await fetch(`/api/v1/photos/${id}`, {
    method: "PATCH",
    credentials: "include",
    headers: { "Content-Type": "application/json", "X-XSRF-TOKEN": token },
    body: JSON.stringify({ takenOn }),
  });
}

async function retry(id: string) {
  const token = await ensureCsrf();
  await fetch(`/api/v1/photos/${id}/processing/retry`, {
    method: "POST",
    credentials: "include",
    headers: { "X-XSRF-TOKEN": token },
  });
}
