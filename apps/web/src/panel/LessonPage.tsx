import { useMutation } from "@tanstack/react-query";
import { useCallback, useState } from "react";
import { useNavigate, useParams } from "react-router";
import { api, unwrap } from "../api.ts";
import { isNotFound } from "../catalog/catalog.ts";
import { LessonView } from "../lesson/LessonView.tsx";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { SelectField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import { TextArea } from "../ui/TextArea.tsx";
import { ConfirmButton } from "../ui/ConfirmButton.tsx";
import { DISCARD, LessonEditor } from "./LessonEditor.tsx";
import {
  type AdminVersion,
  archiveLesson,
  createVersion,
  publishVersion,
  reviewVersion,
  setPrerequisites,
  useLessonChange,
  useVersion,
  useVersionAction,
} from "./lessons.ts";
import { useAdminPaths, usePermissions, useRefreshCatalog, VERSION_STATUS_NAMES } from "./panel.ts";
import { PanelFrame, StatusBadge } from "./PanelFrame.tsx";
import { QuestionsPreview } from "./QuestionPreview.tsx";

const DATE = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short" });
const STAGE_NAMES = {
  TECHNICAL: "Revisão técnica",
  PEDAGOGICAL: "Revisão pedagógica",
  PUBLICATION: "Antes de publicar",
};

/** Uma versão da lição: o editor, se for rascunho, ou a prévia com o que dá para fazer na etapa em que ela está. */
export function LessonPage() {
  const { id = "" } = useParams();
  const query = useVersion(id);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <PanelFrame
      title={query.data?.title ?? "Lição"}
      back={query.data && { to: `/painel/trilhas/${query.data.pathId}`, label: `Voltar para ${query.data.pathTitle}` }}
    >
      <Loaded query={query}>
        {(version) => <Version key={version.id} version={version} reload={async () => (await query.refetch()).data} />}
      </Loaded>
    </PanelFrame>
  );
}

function Version({ version, reload }: { version: AdminVersion; reload: () => Promise<AdminVersion | undefined> }) {
  const { canEdit } = usePermissions();
  const [dirty, setDirty] = useState(false);
  const [reloaded, setReloaded] = useState({ count: 0, version });
  const onDirty = useCallback((value: boolean) => setDirty(value), []);
  // Se outra pessoa enviar o rascunho para revisão, quem tem texto não salvo continua com ele na tela.
  const editing = canEdit && (version.status === "DRAFT" || dirty);
  const lastReview = version.reviews[0];

  return (
    <>
      <div className="flex flex-wrap items-center gap-3">
        <StatusBadge status={version.status} />
        <span className="text-muted">
          Versão {version.version}, de {version.authorName}
        </span>
      </div>
      {version.status === "DRAFT" && lastReview?.decision === "CHANGES_REQUESTED" && (
        <Notice>
          <p className="font-semibold">
            {lastReview.reviewerName} pediu mudanças ({STAGE_NAMES[lastReview.stage].toLowerCase()})
          </p>
          <p className="break-words whitespace-pre-line">{lastReview.comment}</p>
        </Notice>
      )}
      {editing ? (
        <LessonEditor
          key={reloaded.count}
          // A resposta de reload chega aqui antes de chegar a version.
          version={reloaded.version.lockVersion > version.lockVersion ? reloaded.version : version}
          onDirty={onDirty}
          onReload={async () => {
            const fresh = await reload();
            // Se a consulta falhar, o texto não salvo continua na tela.
            if (!fresh) return;
            setDirty(false);
            setReloaded(({ count }) => ({ count: count + 1, version: fresh }));
          }}
        />
      ) : (
        <>
          <NextStep version={version} />
          <div className={`max-w-3xl p-5 sm:p-8 ${CARD}`}>
            <LessonView lesson={version}>
              <QuestionsPreview questions={version.questions} />
            </LessonView>
          </div>
        </>
      )}
      <div className="grid items-start gap-6 xl:grid-cols-2 xl:gap-8">
        <Prerequisites version={version} />
        <History version={version} />
      </div>
      <Removal version={version} />
    </>
  );
}

function NextStep({ version }: { version: AdminVersion }) {
  const { canEdit, canReview, canPublish } = usePermissions();
  switch (version.status) {
    case "DRAFT":
      return <p className="text-muted">O editor ainda está escrevendo esta versão.</p>;
    case "TECHNICAL_REVIEW":
      return canReview ? (
        <ReviewForm
          key="technical"
          version={version}
          title="Revisão técnica"
          question="O conteúdo está certo e o código funciona?"
        />
      ) : (
        <p className="text-muted">Esperando um revisor conferir se o conteúdo está certo.</p>
      );
    case "PEDAGOGICAL_REVIEW":
      return canReview ? (
        <ReviewForm
          key="pedagogical"
          version={version}
          title="Revisão pedagógica"
          question="Quem está começando entende e aprende?"
        />
      ) : (
        <p className="text-muted">Esperando um revisor conferir se a lição ensina bem.</p>
      );
    case "APPROVED":
      return canPublish ? (
        <Publication version={version} />
      ) : (
        <p className="text-muted">Aprovada nas duas revisões. Falta um administrador publicar.</p>
      );
    case "PUBLISHED":
    case "ARCHIVED":
      return canEdit ? <NewVersion version={version} /> : null;
  }
}

function ReviewForm({ version, title, question }: { version: AdminVersion; title: string; question: string }) {
  const [comment, setComment] = useState("");
  const { mutate, error, isPending } = useVersionAction((approved: boolean) =>
    reviewVersion(version.id, { decision: approved ? "APPROVED" : "CHANGES_REQUESTED", comment }),
  );
  return (
    <section aria-labelledby="review-title" className="max-w-3xl space-y-4 rounded-2xl bg-surface p-5 sm:p-6">
      <h2 id="review-title" className="text-xl font-bold">
        {title}
      </h2>
      <p>{question}</p>
      <Form error={error} pending={isPending} onSubmit={() => mutate(true)}>
        <CommentField value={comment} onChange={setComment} error={error} />
        <div className="flex flex-wrap gap-2">
          <Button type="submit" pending={isPending}>
            Aprovar
          </Button>
          <Button variant="secondary" pending={isPending} onClick={() => mutate(false)}>
            Pedir mudanças
          </Button>
        </div>
      </Form>
    </section>
  );
}

type CommentFieldProps = { value: string; onChange: (value: string) => void; error: Error | null };

function CommentField({ value, onChange, error }: CommentFieldProps) {
  return (
    <TextArea
      label="Comentário"
      hint="Obrigatório para pedir mudanças. Quem escreveu a lição vai ler."
      maxLength={2000}
      value={value}
      onChange={(event) => onChange(event.target.value)}
      error={fieldError(error, "comment")}
    />
  );
}

function Publication({ version }: { version: AdminVersion }) {
  const publish = useVersionAction(() => publishVersion(version.id));
  const [comment, setComment] = useState("");
  const giveBack = useVersionAction(() => reviewVersion(version.id, { decision: "CHANGES_REQUESTED", comment }));
  const pending = publish.isPending || giveBack.isPending;
  const replaces = version.lesson.versions.some((other) => other.status === "PUBLISHED");
  return (
    <section aria-labelledby="publication-title" className="max-w-3xl space-y-4 rounded-2xl bg-surface p-5 sm:p-6">
      <h2 id="publication-title" className="text-xl font-bold">
        Pronta para publicar
      </h2>
      <p>
        {replaces
          ? "Esta versão vai substituir a que está no ar."
          : "Depois de publicada, a lição aparece na trilha para todos."}
      </p>
      {publish.error && <Notice tone="error">{publish.error.message}</Notice>}
      <Button pending={pending} onClick={() => publish.mutate(undefined)}>
        Publicar lição
      </Button>
      <details>
        <summary className="min-h-11 cursor-pointer rounded py-2 font-semibold focus-visible:outline-2 focus-visible:outline-focus">
          Achou um erro? Devolva para rascunho
        </summary>
        <Form error={giveBack.error} pending={pending} onSubmit={() => giveBack.mutate(undefined)}>
          <CommentField value={comment} onChange={setComment} error={giveBack.error} />
          <Button type="submit" variant="secondary" pending={pending}>
            Devolver para rascunho
          </Button>
        </Form>
      </details>
    </section>
  );
}

const CLOSED = ["PUBLISHED", "ARCHIVED"];

function NewVersion({ version }: { version: AdminVersion }) {
  const navigate = useNavigate();
  const { mutate, error, isPending } = useVersionAction(() => createVersion(version.lessonId));
  const open = version.lesson.versions.find((other) => !CLOSED.includes(other.status));
  if (open) {
    return (
      <p>
        <TextLink to={`/painel/licoes/${open.id}`}>Abrir a versão {open.version}, em preparo</TextLink>
      </p>
    );
  }
  return (
    <section aria-label="Corrigir a lição" className="max-w-2xl space-y-4">
      <p>
        {version.lesson.archived
          ? "Esta lição está fora do ar. Para trazê-la de volta, crie uma versão nova e publique."
          : "Para corrigir ou melhorar, crie uma versão nova. A atual continua no ar até a nova ser publicada."}
      </p>
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button
        variant="secondary"
        pending={isPending}
        onClick={() => mutate(undefined, { onSuccess: (created) => void navigate(`/painel/licoes/${created.id}`) })}
      >
        Criar nova versão
      </Button>
    </section>
  );
}

/** Salva a cada mudança: não faz parte do rascunho nem passa por revisão. */
function Prerequisites({ version }: { version: AdminVersion }) {
  const { canEdit } = usePermissions();
  const paths = useAdminPaths();
  const { id, prerequisiteLessonIds: chosen } = version.lesson;
  const { mutate, error, isPending } = useLessonChange((ids: string[]) => setPrerequisites(id, ids));
  return (
    <section aria-labelledby="prerequisites-title" className={`min-w-0 space-y-4 p-5 sm:p-6 ${CARD}`}>
      <h2 id="prerequisites-title" className="text-xl font-bold">
        Lições exigidas antes desta
      </h2>
      <p className="text-sm text-muted">
        A lição anterior da trilha já é exigida. Acrescente aqui só as que vêm de outro lugar. Vale na hora, sem
        revisão.
      </p>
      {error && <Notice tone="error">{error.message}</Notice>}
      <Loaded query={paths}>
        {(all) => {
          const lessons = all.flatMap((path) =>
            path.modules.flatMap((module) =>
              module.units.flatMap((unit) =>
                unit.lessons.map((lesson) => ({ ...lesson, label: `${path.title}: ${lesson.title}` })),
              ),
            ),
          );
          const available = lessons.filter(
            (lesson) => lesson.id !== id && !lesson.archived && !chosen.includes(lesson.id),
          );
          return (
            <>
              {chosen.length === 0 && <p>Nenhuma.</p>}
              <ul className="space-y-2">
                {lessons
                  .filter((lesson) => chosen.includes(lesson.id))
                  .map((lesson) => (
                    <li key={lesson.id} className="flex items-center gap-2 rounded-lg border border-line p-3">
                      <span className="min-w-0 flex-1 break-words">{lesson.label}</span>
                      {canEdit && (
                        <SmallButton
                          aria-label={`Tirar ${lesson.label}`}
                          inactive={isPending}
                          onClick={() => mutate(chosen.filter((other) => other !== lesson.id))}
                        >
                          Tirar
                        </SmallButton>
                      )}
                    </li>
                  ))}
              </ul>
              {canEdit && available.length > 0 && (
                <SelectField
                  label="Exigir outra lição"
                  value=""
                  onChange={(event) => {
                    if (event.target.value && !isPending) mutate([...chosen, event.target.value]);
                  }}
                  options={[
                    { value: "", label: "Escolha uma lição" },
                    ...available.map((lesson) => ({ value: lesson.id, label: lesson.label })),
                  ]}
                />
              )}
            </>
          );
        }}
      </Loaded>
    </section>
  );
}

function History({ version }: { version: AdminVersion }) {
  return (
    <section aria-labelledby="history-title" className={`min-w-0 space-y-4 p-5 sm:p-6 ${CARD}`}>
      <h2 id="history-title" className="text-xl font-bold">
        Histórico
      </h2>
      <ul className="space-y-2">
        {version.lesson.versions.map((other) => (
          <li key={other.id} className="flex flex-wrap items-center gap-2">
            {other.id === version.id ? (
              <span className="font-semibold">Versão {other.version} (esta)</span>
            ) : (
              <TextLink to={`/painel/licoes/${other.id}`}>Versão {other.version}</TextLink>
            )}
            <span className="text-sm text-muted">
              {VERSION_STATUS_NAMES[other.status]}, {DATE.format(new Date(other.updatedAt))}
            </span>
          </li>
        ))}
      </ul>
      {version.reviews.length > 0 && (
        <>
          <h3 className="font-bold">Revisões da versão {version.version}</h3>
          <ol className="space-y-3">
            {version.reviews.map((review) => (
              <li key={review.createdAt} className="space-y-1 border-l-4 border-line pl-4">
                <p>
                  <span className="font-semibold">{STAGE_NAMES[review.stage]}:</span>{" "}
                  {review.decision === "APPROVED" ? "aprovada" : "mudanças pedidas"}
                </p>
                <p className="text-sm text-muted">
                  {review.reviewerName}, {DATE.format(new Date(review.createdAt))}
                </p>
                {review.comment && <p className="break-words whitespace-pre-line">{review.comment}</p>}
              </li>
            ))}
          </ol>
        </>
      )}
    </section>
  );
}

/** Apagar vale só para a lição que nunca foi para revisão. Depois disso, o administrador pode arquivar. */
function Removal({ version }: { version: AdminVersion }) {
  const { canEdit, canPublish } = usePermissions();
  const navigate = useNavigate();
  const { id, archived, versions } = version.lesson;
  const refresh = useRefreshCatalog();
  const remove = useMutation({
    mutationFn: () => unwrap(api.DELETE("/admin/lessons/{id}", { params: { path: { id } } })),
    // Sai antes de consultar de novo: esta página já não existe mais.
    onSuccess: async () => {
      await navigate(`/painel/trilhas/${version.pathId}`, { state: DISCARD });
      await refresh();
    },
  });
  const archive = useLessonChange(() => archiveLesson(id));
  const neverLeft = versions.length === 1 && version.status === "DRAFT" && version.reviews.length === 0;
  if (neverLeft ? !canEdit : !canPublish || archived) return null;
  const error = remove.error ?? archive.error;
  return (
    <section aria-label="Tirar a lição" className="max-w-xl space-y-4">
      {error && <Notice tone="error">{error.message}</Notice>}
      {neverLeft ? (
        <ConfirmButton
          label="Apagar lição"
          question="Apagar a lição e tudo o que foi escrito nela? Não dá para desfazer."
          confirm="Sim, apagar"
          pending={remove.isPending}
          onConfirm={() => remove.mutate()}
        />
      ) : (
        <ConfirmButton
          label="Arquivar lição"
          question="Tirar a lição do ar? Ela some da trilha, mas o histórico dos alunos fica guardado."
          confirm="Sim, arquivar"
          pending={archive.isPending}
          onConfirm={() => archive.mutate(undefined)}
        />
      )}
    </section>
  );
}
