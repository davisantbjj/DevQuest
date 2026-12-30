import { Link } from "react-router";
import { CARD_LINK } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { LEVEL_NAMES, pathColor, pathIcon, pathProgress, pathSize, type PathSummary } from "./catalog.ts";

/** O ícone da trilha sobre a cor dela. */
export function PathTile({ slug, className = "size-14 rounded-2xl" }: { slug: string; className?: string }) {
  return (
    <span className={`inline-flex shrink-0 items-center justify-center ${pathColor(slug)} ${className}`}>
      <Icon name={pathIcon(slug)} className="size-1/2" />
    </span>
  );
}

/** Uma trilha na grade do catálogo. */
export function PathCard({ path }: { path: PathSummary }) {
  return (
    <Link to={`/trilhas/${path.slug}`} className={`flex h-full flex-col overflow-hidden ${CARD_LINK}`}>
      <span className={`relative flex h-28 items-end overflow-hidden p-5 ${pathColor(path.slug)}`}>
        <Icon name={pathIcon(path.slug)} className="size-12" />
        <Icon name={pathIcon(path.slug)} className="absolute -top-6 -right-6 size-40 opacity-10" />
      </span>
      <span className="flex flex-1 flex-col gap-2 p-5">
        <span className="block text-xl leading-snug font-bold break-words">{path.title}</span>
        <span className="block text-sm text-muted">
          {LEVEL_NAMES[path.difficulty]} · {pathSize(path)}
        </span>
        {path.description && <span className="line-clamp-3 block break-words">{path.description}</span>}
        {path.enrollment && <Enrolled path={path} enrollment={path.enrollment} />}
      </span>
    </Link>
  );
}

/** Uma trilha dentro de uma lista em ordem. */
export function PathRow({ path }: { path: PathSummary }) {
  return (
    <Link to={`/trilhas/${path.slug}`} className={`flex h-full items-start gap-4 p-4 sm:gap-5 sm:p-5 ${CARD_LINK}`}>
      <PathTile slug={path.slug} />
      <span className="flex min-w-0 flex-1 flex-col gap-1.5">
        <span className="block text-lg leading-snug font-bold break-words">{path.title}</span>
        <span className="block text-sm text-muted">
          {LEVEL_NAMES[path.difficulty]} · {pathSize(path)}
        </span>
        {path.description && <span className="line-clamp-2 block break-words">{path.description}</span>}
        {path.enrollment && <Enrolled path={path} enrollment={path.enrollment} />}
      </span>
    </Link>
  );
}

function Enrolled({ path, enrollment }: { path: PathSummary; enrollment: NonNullable<PathSummary["enrollment"]> }) {
  if (enrollment.status === "COMPLETED") {
    return (
      <span className="mt-auto flex items-center gap-2 pt-2 font-semibold text-accent">
        <Icon name="correct" className="size-5" />
        Trilha concluída
      </span>
    );
  }
  return (
    <span className="mt-auto space-y-2 pt-2">
      <ProgressBar
        label={`Progresso de ${path.title}`}
        value={enrollment.progressPercent}
        max={100}
        text={`${enrollment.progressPercent}%`}
      />
      <span className="block text-sm font-semibold text-accent">{pathProgress(enrollment, path.lessonCount)}</span>
    </span>
  );
}
