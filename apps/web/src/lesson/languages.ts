/** Linguagens do bloco de código. O código à esquerda fica gravado na lição e não muda. */
export const LANGUAGES: Record<string, string> = {
  text: "Texto simples",
  bash: "Terminal",
  java: "Java",
  javascript: "JavaScript",
  typescript: "TypeScript",
  python: "Python",
  sql: "SQL",
  html: "HTML",
  css: "CSS",
  json: "JSON",
  yaml: "YAML",
};

/** Uma linguagem fora da lista, vinda de outro lugar, continua disponível. */
export function languageOptions(current: string) {
  const extra = current in LANGUAGES ? {} : { [current]: current };
  return Object.entries({ ...LANGUAGES, ...extra }).map(([value, label]) => ({ value, label }));
}
