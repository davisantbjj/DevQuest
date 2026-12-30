import { useDeferredValue, useEffect, useMemo, useRef, useState } from "react";
import { useBlocker } from "react-router";
import { ApiError } from "../api.ts";
import { LessonView } from "../lesson/LessonView.tsx";
import { Button } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { TextField } from "../ui/fields.tsx";
import { fieldError } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import { TextArea } from "../ui/TextArea.tsx";
import { BlockEditor } from "./BlockEditor.tsx";
import { BLOCK_NAMES, type Draft, type DraftBlock, newBlock, newReference, toDraft, toInput } from "./draft.ts";
import { FieldAlert } from "./FieldAlert.tsx";
import { type AdminVersion, saveVersion, submitVersion, useVersionAction } from "./lessons.ts";
import { QuestionsPreview } from "./QuestionPreview.tsx";
import { QuestionsSection } from "./QuestionsSection.tsx";
import { move } from "../move.ts";

/** Estado de uma navegação que pode jogar fora o que não foi salvo, como a de quem apagou a lição. */
export const DISCARD = "discard-draft";

type LessonEditorProps = {
  version: AdminVersion;
  /** Avisa quando há mudanças não salvas, para a página não trocar o editor por outra coisa. */
  onDirty: (dirty: boolean) => void;
  /** Abandona o que está na tela e abre o que está salvo. */
  onReload: () => void;
};

/** O rascunho mora aqui, e não na consulta: nada do que chega da API passa por cima do que a pessoa escreveu. */
export function LessonEditor({ version, onDirty, onReload }: LessonEditorProps) {
  const [draft, setDraft] = useState(() => toDraft(version));
  const [saved, setSaved] = useState(() => ({ lock: version.lockVersion, text: JSON.stringify(toInput(draft)) }));
  const [showPreview, setShowPreview] = useState(false);
  const [added, setAdded] = useState<string>();
  const [removed, setRemoved] = useState<{ block: DraftBlock; index: number }>();
  const [message, setMessage] = useState("");
  const form = useRef<HTMLFormElement>(null);
  const deferred = useDeferredValue(draft);
  const preview = useMemo(() => toInput(deferred), [deferred]);
  const dirty = JSON.stringify(toInput(draft)) !== saved.text;

  const { mutate, reset, error, isPending } = useVersionAction(async ({ submit }: { submit: boolean }) => {
    if (submit && !dirty) return submitVersion(version.id);
    const input = toInput(draft);
    const result = await saveVersion(version.id, { ...input, lockVersion: saved.lock });
    setSaved({ lock: result.lockVersion, text: JSON.stringify(input) });
    return submit ? submitVersion(version.id) : result;
  });
  const save = (submit: boolean) => {
    if (isPending) return;
    setMessage("");
    mutate({ submit }, { onSuccess: () => setMessage("Rascunho salvo.") });
  };

  useEffect(() => onDirty(dirty), [dirty, onDirty]);

  useEffect(() => {
    if (error) form.current?.querySelector<HTMLElement>("[aria-invalid=true]")?.focus();
  }, [error]);

  const change = (changes: Partial<Draft>) => setDraft((current) => ({ ...current, ...changes }));
  /** Os erros apontam a posição do bloco. Se ela muda, eles deixam de valer. */
  const rearrange = (content: DraftBlock[]) => {
    reset();
    setRemoved(undefined);
    change({ content });
  };
  const { content, references } = draft;
  const code = error instanceof ApiError ? error.code : undefined;

  return (
    <div className="space-y-6">
      <LeaveGuard dirty={dirty} />
      <div role="group" aria-label="O que mostrar" className="flex gap-2 xl:hidden">
        <SmallButton aria-pressed={!showPreview} onClick={() => setShowPreview(false)}>
          Escrever
        </SmallButton>
        <SmallButton aria-pressed={showPreview} onClick={() => setShowPreview(true)}>
          Ver prévia
        </SmallButton>
      </div>
      <div className="grid items-start gap-6 xl:grid-cols-2 xl:gap-8">
        <form
          ref={form}
          noValidate
          aria-label="Lição"
          // scroll-mb: o campo que recebe o foco não fica escondido atrás da barra de salvar.
          className={`min-w-0 space-y-6 p-5 sm:p-6 ${CARD} [&_:is(input,select,textarea,button)]:scroll-mb-40 ${showPreview ? "max-xl:hidden" : ""}`}
          onSubmit={(event) => {
            event.preventDefault();
            save(false);
          }}
        >
          <TextField
            label="Título"
            maxLength={160}
            value={draft.title}
            onChange={(event) => change({ title: event.target.value })}
            error={fieldError(error, "title")}
          />
          <TextArea
            label="Objetivo"
            hint="O que o aluno vai saber fazer no fim da lição."
            rows={2}
            maxLength={500}
            value={draft.objective}
            onChange={(event) => change({ objective: event.target.value })}
            error={fieldError(error, "objective")}
          />
          <div className="grid gap-5 sm:grid-cols-2">
            <TextField
              label="Duração, em minutos"
              type="number"
              min={1}
              max={60}
              value={draft.estimatedMinutes}
              onChange={(event) => change({ estimatedMinutes: event.target.value })}
              error={fieldError(error, "estimatedMinutes")}
            />
            <TextField
              label="XP ao concluir"
              type="number"
              min={0}
              max={100}
              value={draft.xpReward}
              onChange={(event) => change({ xpReward: event.target.value })}
              error={fieldError(error, "xpReward")}
            />
          </div>

          <section aria-labelledby="blocks-title" className="space-y-4">
            <h2 id="blocks-title" className="text-xl font-bold">
              Conteúdo
            </h2>
            {content.length === 0 && <p className="text-muted">Comece acrescentando um bloco.</p>}
            <FieldAlert>{fieldError(error, "content")}</FieldAlert>
            <ol className="space-y-5">
              {content.map((block, index) => (
                <BlockEditor
                  key={block.key}
                  block={block}
                  index={index}
                  count={content.length}
                  lessonId={version.lessonId}
                  autoFocus={block.key === added}
                  error={(field) => fieldError(error, `content[${index}].${field}`)}
                  onChange={(next) =>
                    // Um envio de imagem pode terminar depois de outras mudanças: vale o rascunho de agora.
                    setDraft((current) => ({
                      ...current,
                      content: current.content.map((other) => (other.key === next.key ? next : other)),
                    }))
                  }
                  onMove={(step) => rearrange(move(content, index, index + step))}
                  onRemove={() => {
                    rearrange(content.filter((other) => other.key !== block.key));
                    setRemoved({ block, index });
                  }}
                />
              ))}
            </ol>
            {removed && (
              <Notice>
                <p>Bloco {removed.index + 1} removido.</p>
                <SmallButton
                  onClick={() => {
                    setAdded(removed.block.key);
                    rearrange(content.toSpliced(removed.index, 0, removed.block));
                  }}
                >
                  Desfazer
                </SmallButton>
              </Notice>
            )}
            <div role="group" aria-label="Acrescentar bloco" className="flex flex-wrap items-center gap-2">
              <span className="font-semibold">Acrescentar:</span>
              {(Object.keys(BLOCK_NAMES) as DraftBlock["type"][]).map((type) => (
                <SmallButton
                  key={type}
                  onClick={() => {
                    const block = newBlock(type);
                    setAdded(block.key);
                    rearrange([...content, block]);
                  }}
                >
                  {BLOCK_NAMES[type]}
                </SmallButton>
              ))}
            </div>
          </section>

          <QuestionsSection
            questions={draft.questions}
            onChange={(questions, rearranged) => {
              if (rearranged) reset();
              change({ questions });
            }}
            error={(field) => fieldError(error, field)}
          />

          <section aria-labelledby="references-title" className="space-y-4">
            <h2 id="references-title" className="text-xl font-bold">
              Referências
            </h2>
            <p className="text-sm text-muted">Fontes e leituras que aparecem no fim da lição.</p>
            <FieldAlert>{fieldError(error, "references")}</FieldAlert>
            {references.map((reference, index) => {
              const update = (changes: Partial<typeof reference>) =>
                change({
                  references: references.map((other) =>
                    other.key === reference.key ? { ...other, ...changes } : other,
                  ),
                });
              return (
                <fieldset key={reference.key} className="min-w-0 space-y-4 rounded-lg border border-line p-4">
                  <legend className="px-1 font-semibold">Referência {index + 1}</legend>
                  <TextField
                    label="Nome"
                    maxLength={200}
                    autoFocus={reference.key === added}
                    value={reference.title}
                    onChange={(event) => update({ title: event.target.value })}
                    error={fieldError(error, `references[${index}].title`)}
                  />
                  <TextField
                    label="Endereço"
                    type="url"
                    placeholder="https://"
                    value={reference.url}
                    onChange={(event) => update({ url: event.target.value })}
                    error={fieldError(error, `references[${index}].url`)}
                  />
                  <SmallButton
                    aria-label={`Remover referência ${index + 1}`}
                    onClick={() => {
                      reset();
                      change({ references: references.filter((other) => other.key !== reference.key) });
                    }}
                  >
                    Remover
                  </SmallButton>
                </fieldset>
              );
            })}
            <SmallButton
              onClick={() => {
                const reference = newReference();
                setAdded(reference.key);
                change({ references: [...references, reference] });
              }}
            >
              Acrescentar referência
            </SmallButton>
          </section>
        </form>

        <section
          aria-labelledby="preview-title"
          className={`min-w-0 space-y-4 xl:sticky xl:top-4 xl:max-h-[calc(100dvh-8rem)] xl:overflow-y-auto ${showPreview ? "" : "max-xl:hidden"}`}
        >
          <h2 id="preview-title" className="text-sm font-semibold text-muted">
            Prévia: é assim que o aluno vai ver
          </h2>
          <div className={`p-5 sm:p-6 ${CARD}`}>
            <LessonView lesson={{ ...preview, title: preview.title || "Sem título" }}>
              <QuestionsPreview questions={preview.questions} />
            </LessonView>
          </div>
        </section>
      </div>

      <div className="sticky bottom-[calc(4.0625rem+env(safe-area-inset-bottom))] z-10 -mx-5 space-y-3 border-t border-line bg-page px-5 py-4 shadow-lift sm:-mx-8 sm:px-8 lg:bottom-0 lg:mx-0 lg:rounded-t-2xl lg:border-x">
        {error && (
          <Notice tone="error">
            <p>{code === "VALIDATION_FAILED" ? "Nada foi salvo. Corrija os campos marcados." : error.message}</p>
            {(code === "STALE_VERSION" || code === "VERSION_FROZEN") && (
              <Button variant="secondary" onClick={onReload}>
                Descartar minhas mudanças e ver o que está salvo
              </Button>
            )}
          </Notice>
        )}
        <div className="flex flex-wrap items-center gap-3">
          <Button pending={isPending} onClick={() => save(false)}>
            {isPending ? "Salvando…" : "Salvar rascunho"}
          </Button>
          <Button variant="secondary" pending={isPending} onClick={() => save(true)}>
            Enviar para revisão
          </Button>
          <p role="status" className="text-sm text-muted">
            {dirty ? "Há mudanças não salvas." : message}
          </p>
        </div>
      </div>
    </div>
  );
}

/** Segura a saída da página enquanto houver mudanças não salvas. */
function LeaveGuard({ dirty }: { dirty: boolean }) {
  const blocker = useBlocker(
    ({ currentLocation, nextLocation }) =>
      dirty && currentLocation.pathname !== nextLocation.pathname && nextLocation.state !== DISCARD,
  );

  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => event.preventDefault();
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  if (blocker.state !== "blocked") return null;
  return (
    // Fixo na tela: o link clicado pode estar longe daqui.
    <div className="fixed inset-x-0 top-0 z-30 border-b border-field bg-page p-4 shadow-lg">
      <div role="alertdialog" aria-label="Mudanças não salvas" className="mx-auto max-w-xl space-y-3">
        <p className="font-semibold">Você tem mudanças não salvas nesta lição.</p>
        <div className="flex flex-wrap gap-2">
          <Button autoFocus onClick={() => blocker.reset()}>
            Continuar editando
          </Button>
          <Button variant="secondary" onClick={() => blocker.proceed()}>
            Sair sem salvar
          </Button>
        </div>
      </div>
    </div>
  );
}
