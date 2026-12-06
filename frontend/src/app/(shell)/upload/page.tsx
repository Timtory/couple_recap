import { UploadForm } from "./upload-form";

export default function UploadPage() {
  return (
    <main className="space-y-4 px-5 py-6">
      <h1 className="text-2xl font-semibold">사진 등록</h1>
      <p className="text-sm leading-6 text-[var(--muted)]">한 장씩 올립니다. JPEG, PNG, WEBP, HEIC이며 40MB까지입니다.</p>
      <UploadForm />
    </main>
  );
}
