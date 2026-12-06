"use client";

const options = [
  ["system", "기기"],
  ["light", "라이트"],
  ["dark", "다크"],
] as const;

export function ThemeSwitch() {
  function apply(value: (typeof options)[number][0]) {
    localStorage.setItem("theme", value);
    const dark = value === "dark" || (value === "system" && matchMedia("(prefers-color-scheme: dark)").matches);
    document.documentElement.classList.toggle("dark", dark);
  }

  return (
    <div className="mt-6 flex gap-2">
      {options.map(([value, label]) => (
        <button key={value} type="button" className="rounded-[14px] border border-[var(--line)] px-3" onClick={() => apply(value)}>
          {label}
        </button>
      ))}
    </div>
  );
}
