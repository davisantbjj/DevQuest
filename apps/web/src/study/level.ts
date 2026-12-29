import type { Stats } from "./study.ts";

export function levelName({ level, levelTitle }: Stats): string {
  return `nível ${level} (${levelTitle})`;
}

export function missingXp({ level, totalXp, xpForNextLevel }: Stats): string {
  if (xpForNextLevel === null) return "Você chegou ao último nível.";
  const missing = xpForNextLevel - totalXp;
  return `${missing === 1 ? "Falta" : "Faltam"} ${missing} XP para o nível ${level + 1}.`;
}
