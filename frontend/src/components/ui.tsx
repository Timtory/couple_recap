import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode } from "react";

export function Button({ className = "", ...props }: ButtonHTMLAttributes<HTMLButtonElement>) {
  return (
    <button
      className={`inline-flex w-full items-center justify-center rounded-[14px] bg-[var(--accent)] px-4 font-medium text-white disabled:opacity-60 ${className}`}
      {...props}
    />
  );
}

export function TextField({ label, error, ...props }: InputHTMLAttributes<HTMLInputElement> & { label: string; error?: string | null }) {
  return (
    <label className="block space-y-2 text-sm">
      <span>{label}</span>
      <input {...props} />
      {error ? <span className="block text-[var(--accent)]">{error}</span> : null}
    </label>
  );
}

export function Card({ children, className = "" }: { children: ReactNode; className?: string }) {
  return <section className={`rounded-[20px] bg-[var(--card)] p-5 shadow-sm ${className}`}>{children}</section>;
}
