import { count } from "../catalog/catalog.ts";
import { ButtonLink, TextLink } from "../ui/Button.tsx";
import { ConfirmButton } from "../ui/ConfirmButton.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { useDownloads, useRemoveDownload } from "./downloads.ts";
import { useOnline } from "./useOnline.ts";

/** As lições guardadas neste aparelho. Abre sem internet e no lugar das páginas que precisam dela. */
export function DownloadsPage() {
  const downloads = useDownloads();
  const online = useOnline();
  return (
    <Page title="Lições baixadas">
      <Loaded query={downloads}>
        {(lessons) =>
          lessons.length === 0 ? (
            <>
              <p>
                Nenhuma lição baixada neste aparelho. Com internet, abra uma lição e use{" "}
                <strong>Baixar para estudar sem internet</strong>.
              </p>
              {online && <ButtonLink to="/trilhas">Ver as trilhas</ButtonLink>}
            </>
          ) : (
            <>
              <p>Elas abrem sem internet, só neste aparelho. Sair da conta apaga todas.</p>
              <ul aria-label="Lições baixadas" className="space-y-3">
                {lessons.map((lesson) => (
                  <li key={lesson.lessonId} className="space-y-3 rounded-lg border border-line p-4">
                    <div>
                      <h2 className="font-bold break-words">
                        <TextLink to={`/licoes/${lesson.lessonId}`}>{lesson.title}</TextLink>
                      </h2>
                      <p className="text-sm break-words text-muted">{lesson.pathTitle}</p>
                    </div>
                    {lesson.pending > 0 && (
                      <p>{count(lesson.pending, "resposta espera", "respostas esperam")} a conexão voltar.</p>
                    )}
                    <Remove lesson={lesson} />
                  </li>
                ))}
              </ul>
            </>
          )
        }
      </Loaded>
      {online && (
        <p>
          <TextLink to="/inicio">Voltar ao início</TextLink>
        </p>
      )}
    </Page>
  );
}

function Remove({ lesson }: { lesson: { lessonId: string; title: string; pending: number } }) {
  const { mutate, error, isPending } = useRemoveDownload();
  return (
    <>
      {error && <Notice tone="error">Não deu para remover. Tente de novo.</Notice>}
      <ConfirmButton
        label={`Remover ${lesson.title}`}
        question={
          lesson.pending > 0
            ? "As respostas que ainda não foram enviadas serão perdidas. Remover mesmo assim?"
            : "Remover esta lição do aparelho? Seu progresso continua guardado."
        }
        confirm="Remover"
        pending={isPending}
        onConfirm={() => mutate(lesson.lessonId)}
      />
    </>
  );
}
