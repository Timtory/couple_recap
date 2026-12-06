export function Later({ title }: { title: string }) {
  return (
    <main className="px-5 py-8">
      <h1 className="text-2xl font-semibold">{title}</h1>
      <p className="mt-3 leading-7 text-[var(--muted)]">이 화면은 다음 단계에서 연결됩니다.</p>
    </main>
  );
}
