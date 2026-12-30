import { Link } from "react-router";
import { count } from "../catalog/catalog.ts";
import { Icon } from "../ui/Icon.tsx";
import { useStats } from "./study.ts";

const CHIP =
  "inline-flex min-h-11 items-center gap-2 rounded-full border border-line bg-page px-3.5 font-bold whitespace-nowrap tabular-nums hover:bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus";

/** A sequência e o XP do aluno, no topo das páginas. O XP leva ao histórico, que mostra de onde ele veio. */
export function StatChips() {
  const { data } = useStats();
  if (!data) return null;
  return (
    <div className="flex items-center gap-2">
      <Link
        to="/conquistas"
        aria-label={`Sequência: ${count(data.currentStreak, "dia", "dias")}. Ver conquistas`}
        className={CHIP}
      >
        <Icon name="streak" className="size-5" />
        {data.currentStreak}
      </Link>
      <Link to="/historico" aria-label={`${data.totalXp} XP. Ver histórico`} className={CHIP}>
        <Icon name="xp" className="size-5" />
        {data.totalXp} XP
      </Link>
    </div>
  );
}
