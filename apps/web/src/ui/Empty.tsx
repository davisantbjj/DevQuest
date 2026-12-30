import type { ReactNode } from "react";
import { CARD } from "./Card.tsx";
import { LogoMark } from "./Logo.tsx";

/** Uma página que ainda não tem o que mostrar: diz por quê e aponta o que fazer. */
export function Empty({ action, children }: { action?: ReactNode; children: ReactNode }) {
  return (
    <div className={`flex flex-col items-center gap-5 px-6 py-12 text-center lg:py-16 ${CARD}`}>
      <span className="inline-flex size-24 items-center justify-center rounded-full bg-brand text-on-brand">
        <LogoMark className="size-16" />
      </span>
      <div className="max-w-md text-lg">{children}</div>
      {action}
    </div>
  );
}
