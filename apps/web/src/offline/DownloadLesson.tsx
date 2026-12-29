import type { OpenLesson } from "../study/study.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Notice } from "../ui/Notice.tsx";
import { downloadProblem, useDownload, useDownloads } from "./downloads.ts";
import { canStudyOffline } from "./worker.ts";

/** Baixar a lição aberta para estudar sem internet. */
export function DownloadLesson({ session }: { session: OpenLesson }) {
  const { data: downloads, error: blocked } = useDownloads();
  const { mutate, error, isPending } = useDownload(session);
  if (!canStudyOffline || blocked || !downloads) return null;
  if (downloads.some(({ lessonId }) => lessonId === session.lessonId)) {
    return (
      <p className="flex items-center gap-3">
        <Icon name="download" />
        <span>
          Lição baixada: ela abre sem internet. <TextLink to="/baixadas">Ver lições baixadas</TextLink>
        </span>
      </p>
    );
  }
  if (session.offline) return null;
  return (
    <div className="space-y-3">
      {error && <Notice tone="error">{downloadProblem(error)}</Notice>}
      <Button variant="secondary" pending={isPending} onClick={() => mutate()}>
        {isPending ? "Baixando…" : "Baixar para estudar sem internet"}
      </Button>
    </div>
  );
}
