import { Link } from "react-router";
import { Icon } from "../ui/Icon.tsx";
import { count, LEVEL_NAMES, pathIcon, pathSize, type PathSummary } from "./catalog.ts";

export function PathCard({ path }: { path: PathSummary }) {
  return (
    <Link
      to={`/trilhas/${path.slug}`}
      className="flex h-full gap-4 rounded-lg border border-line p-5 hover:bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
    >
      <Icon name={pathIcon(path.slug)} className="size-8" />
      <span className="min-w-0 space-y-1.5">
        <span className="block text-lg font-bold break-words">{path.title}</span>
        <span className="block text-sm text-muted">
          {LEVEL_NAMES[path.difficulty]} · {pathSize(path)}
        </span>
        {path.enrollment && (
          <span className="block text-sm font-semibold text-accent">
            {path.enrollment.status === "COMPLETED"
              ? "Trilha concluída"
              : `${path.enrollment.completedLessons} de ${count(path.lessonCount, "lição concluída", "lições concluídas")}`}
          </span>
        )}
        {path.description && <span className="line-clamp-3 block break-words">{path.description}</span>}
      </span>
    </Link>
  );
}
