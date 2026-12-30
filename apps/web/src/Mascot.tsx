type MascotProps = { className?: string; /** Quando só acompanha um texto que já diz tudo. */ decorative?: boolean };

/** Chavinha, a personagem do DevQuest, de corpo inteiro. Feita para a faixa amarela da marca. */
export function Mascot({ className = "mx-auto w-full max-w-md", decorative = false }: MascotProps) {
  return (
    <svg
      {...(decorative
        ? { "aria-hidden": true }
        : { role: "img", "aria-label": "Chavinha, a personagem do DevQuest, acenando" })}
      viewBox="60 50 580 540"
      fill="none"
      strokeLinecap="round"
      strokeLinejoin="round"
      className={className}
    >
      <ellipse cx="320" cy="560" rx="210" ry="18" className="fill-brand-shade" />
      <g className="stroke-on-brand">
        <path
          d="M225 90c-70 0-70 40-70 95s-18 105-62 105c44 0 62 50 62 105s0 95 70 95M415 90c70 0 70 40 70 95s18 105 62 105c-44 0-62 50-62 105s0 95-70 95"
          strokeWidth="46"
        />
        <path d="M545 285l52-92" strokeWidth="26" />
        <path d="M262 490v60M378 490v60" strokeWidth="30" />
      </g>
      <circle cx="600" cy="180" r="26" fill="#00736b" />
      <g className="fill-on-brand">
        <ellipse cx="265" cy="250" rx="28" ry="42" />
        <ellipse cx="375" cy="250" rx="28" ry="42" />
        <path d="M255 345c25 60 105 60 130 0z" strokeWidth="16" className="stroke-on-brand" />
      </g>
      <circle cx="275" cy="234" r="10" fill="#fff" />
      <circle cx="385" cy="234" r="10" fill="#fff" />
      <path d="M290 378c18-14 42-14 60 0-16 16-44 16-60 0z" fill="#00a396" />
    </svg>
  );
}
