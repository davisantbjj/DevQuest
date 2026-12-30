/** O rosto da Chavinha, feito de chaves de código. Usa a cor do texto em volta. */
export function LogoMark({ className = "size-10" }: { className?: string }) {
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 64 64"
      fill="none"
      stroke="currentColor"
      strokeLinecap="round"
      strokeLinejoin="round"
      className={`shrink-0 ${className}`}
    >
      <path
        d="M21 9c-8 0-8 4.5-8 11s-2 12-7 12c5 0 7 5.5 7 12s0 11 8 11M43 9c8 0 8 4.5 8 11s2 12 7 12c-5 0-7 5.5-7 12s0 11-8 11"
        strokeWidth="7"
      />
      <g fill="currentColor" stroke="none">
        <ellipse cx="25.5" cy="27" rx="3.8" ry="5.5" />
        <ellipse cx="38.5" cy="27" rx="3.8" ry="5.5" />
      </g>
      <path d="M25 39c3 5 11 5 14 0" strokeWidth="4.5" />
    </svg>
  );
}

/** compact deixa só o rosto em telas estreitas, onde o nome disputa espaço. */
export function Logo({ compact = false }: { compact?: boolean }) {
  return (
    <span className="inline-flex items-center gap-2.5 text-2xl font-extrabold tracking-tight">
      <LogoMark />
      {/* A marca é escrita em minúsculas; o leitor de tela lê o nome do produto. */}
      <span aria-hidden="true" className={compact ? "max-sm:hidden" : ""}>
        devquest
      </span>
      <span className="sr-only">DevQuest</span>
    </span>
  );
}
