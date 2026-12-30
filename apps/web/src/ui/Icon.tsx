import { useId } from "react";

type Shape = { body?: string; line?: string; cut?: string };

/** Forma cheia (body), traços soltos (line) e um detalhe vazado (cut). */
const ICONS = {
  trail: {
    body: "M6 4h12l-3 4 3 4H6z",
    line: "M6 3v18",
  },
  xp: {
    body: "M7 4h10l4.5 6L12 21 2.5 10z",
    cut: "M3 10h18",
  },
  level: {
    body: "M12 2.5l9 9h-5v9.5H8v-9.5H3z",
  },
  streak: {
    body: "M13 2.5c.5 3.5 5.5 6 5.5 11.5a6.5 6.5 0 0 1-13 0c0-2.5 1-4.5 2.5-6l2 2.5c1.5-2 2.8-4.5 3-8z",
    cut: "M10 16a2 2 0 0 0 2 2",
  },
  mission: {
    body: "M3 12a9 9 0 1 0 18 0 9 9 0 1 0-18 0z",
    cut: "M8 12a4 4 0 1 0 8 0 4 4 0 1 0-8 0z",
  },
  review: {
    line: "M20 12a8 8 0 1 1-2.5-5.8M20 3v4.5h-4.5",
  },
  achievement: {
    body: "M5.5 9a6.5 6.5 0 1 0 13 0 6.5 6.5 0 1 0-13 0z",
    line: "M8 15l-1.5 6.5L12 19l5.5 2.5L16 15",
    cut: "M9.3 9l2 2 3.5-3.5",
  },
  lesson: {
    body: "M4 5.5A2.5 2.5 0 0 1 6.5 3H20v18H6.5A2.5 2.5 0 0 1 4 18.5z",
    cut: "M8.5 8h7M8.5 12h5",
  },
  profile: {
    body: "M8 7.5a4 4 0 1 0 8 0 4 4 0 1 0-8 0zM4 21a8 7 0 0 1 16 0z",
  },
  correct: {
    body: "M3 12a9 9 0 1 0 18 0 9 9 0 1 0-18 0z",
    cut: "M8 12.3l2.8 2.8L16 9.5",
  },
  wrong: {
    body: "M3 12a9 9 0 1 0 18 0 9 9 0 1 0-18 0z",
    cut: "M9 9l6 6M15 9l-6 6",
  },
  warning: {
    body: "M12 3.5l9.5 16.5h-19z",
    cut: "M12 9.5v4M12 16.7v.1",
  },
  download: {
    line: "M12 3.5v11.5M6.5 10l5.5 5.5 5.5-5.5M4 20.5h16",
  },
  offline: {
    body: "M7 19a4.5 4.5 0 0 1-.6-9A6 6 0 0 1 18 9.6 4.7 4.7 0 0 1 17.5 19z",
    cut: "M9.8 12l4.4 4.4M14.2 12l-4.4 4.4",
  },
  home: {
    body: "M3 11.5L12 3.5l9 8V21H3z",
    cut: "M12 21v-6",
  },
  chart: {
    line: "M5 20v-6M12 20V5M19 20v-9",
  },
  history: {
    body: "M3 12a9 9 0 1 0 18 0 9 9 0 1 0-18 0z",
    cut: "M12 7.5V12l3 2",
  },
  more: {
    line: "M5 12h.01M12 12h.01M19 12h.01",
  },
  logout: {
    line: "M10 4H4.5v16H10M9.5 12H20M16 8l4 4-4 4",
  },
  back: {
    line: "M19 12H5M11 6l-6 6 6 6",
  },
  next: {
    line: "M9 5l7 7-7 7",
  },
  panel: {
    body: "M3.5 3.5h7v7h-7zM13.5 3.5h7v7h-7zM3.5 13.5h7v7h-7zM13.5 13.5h7v7h-7z",
  },
  area: {
    body: "M3 5.5h6.5L12 8.5h9V19.5H3z",
  },
  skill: {
    body: "M12 2.5l2.9 6.2 6.6.8-4.9 4.6 1.3 6.7L12 17.5l-5.9 3.3 1.3-6.7L2.5 9.5l6.6-.8z",
  },
  journey: {
    body: "M3 18a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0zM16 6a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0z",
    line: "M8 18h7a3 3 0 0 0 0-6H9a3 3 0 0 1 0-6h7",
  },
  users: {
    body: "M5 8a3.5 3.5 0 1 0 7 0 3.5 3.5 0 1 0-7 0zM2.5 20a6 6 0 0 1 12 0z",
    line: "M16 5.2a3.5 3.5 0 0 1 0 5.6M18 15.2c1.8.8 3 2.6 3 4.8",
  },
  audit: {
    body: "M5 3h14v18H5z",
    cut: "M8.5 8h7M8.5 12h7M8.5 16h4",
  },
  logic: {
    body: "M12 2.5l9.5 9.5-9.5 9.5L2.5 12z",
    cut: "M8.5 12h7M12.5 9l3 3-3 3",
  },
  git: {
    body: "M3.5 5.5a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0zM3.5 18.5a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0zM15.5 8a2.5 2.5 0 1 0 5 0 2.5 2.5 0 1 0-5 0z",
    line: "M6 8v8M18 10.5c0 4.5-6 3-9.8 6.5",
  },
  web: {
    body: "M3 4.5h18v15H3z",
    cut: "M3 9.5h18M7 13h5",
  },
  sql: {
    body: "M4 6c0-4 16-4 16 0v12c0 4-16 4-16 0z",
    cut: "M4 6c0 4 16 4 16 0M4 12c0 4 16 4 16 0",
  },
  java: {
    body: "M12 2.5l8.5 4.8v9.4L12 21.5l-8.5-4.8V7.3z",
    cut: "M4 7.5l8 4.5 8-4.5M12 12v9",
  },
  locked: {
    body: "M5 10.5h14V21H5z",
    line: "M8 10.5V7a4 4 0 0 1 8 0v3.5",
    cut: "M12 14.5v2.5",
  },
} satisfies Record<string, Shape>;

export type IconName = keyof typeof ICONS;

/** Usa a cor do texto. Sempre acompanhado de texto: o leitor de tela ignora o desenho. */
export function Icon({ name, className = "size-6" }: { name: IconName; className?: string }) {
  const mask = useId();
  const { body, line, cut }: Shape = ICONS[name];
  return (
    <svg
      aria-hidden="true"
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="2.6"
      strokeLinecap="round"
      strokeLinejoin="round"
      className={`shrink-0 ${className}`}
    >
      {/* O detalhe é recortado, e não pintado, para o ícone funcionar sobre qualquer fundo. */}
      {cut && (
        <mask id={mask} maskUnits="userSpaceOnUse" x="0" y="0" width="24" height="24">
          <path d="M0 0h24v24H0z" fill="#fff" stroke="none" />
          <path d={cut} stroke="#000" />
        </mask>
      )}
      {line && <path d={line} />}
      {body && <path d={body} fill="currentColor" mask={cut && `url(#${mask})`} />}
    </svg>
  );
}
