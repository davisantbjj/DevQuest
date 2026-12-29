import type { ReactNode } from "react";

const TONES = {
  info: "border-slate-300 bg-slate-50",
  success: "border-teal-600 bg-teal-50",
  error: "border-red-600 bg-red-50",
};

/** Aviso lido em voz alta pelo leitor de tela quando aparece. */
export function Notice({ tone = "info", children }: { tone?: keyof typeof TONES; children: ReactNode }) {
  return (
    <div
      role={tone === "error" ? "alert" : "status"}
      className={`space-y-3 rounded-lg border p-4 text-slate-900 ${TONES[tone]}`}
    >
      {children}
    </div>
  );
}
