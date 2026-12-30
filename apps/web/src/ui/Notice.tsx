import type { ReactNode } from "react";

const TONES = {
  info: "border-line bg-surface",
  success: "border-success bg-success-soft",
  error: "border-danger bg-danger-soft",
};

/** Aviso lido em voz alta pelo leitor de tela quando aparece. */
export function Notice({ tone = "info", children }: { tone?: keyof typeof TONES; children: ReactNode }) {
  return (
    <div
      role={tone === "error" ? "alert" : "status"}
      className={`space-y-3 rounded-xl border p-4 text-ink ${TONES[tone]}`}
    >
      {children}
    </div>
  );
}
