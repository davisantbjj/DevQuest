import { Link } from "react-router";
import { Icon } from "../ui/Icon.tsx";
import { useStats } from "./study.ts";

/** O XP do aluno, no topo das páginas. Leva ao histórico, que mostra de onde ele veio. */
export function XpTotal() {
  const { data } = useStats();
  if (!data) return null;
  return (
    <Link
      to="/historico"
      aria-label={`${data.totalXp} XP. Ver histórico`}
      className="inline-flex min-h-11 items-center gap-2 rounded-lg px-2 font-bold hover:bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
    >
      <Icon name="xp" />
      {data.totalXp} XP
    </Link>
  );
}
