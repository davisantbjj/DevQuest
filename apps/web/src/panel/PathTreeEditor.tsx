import { useMutation, useQueryClient } from "@tanstack/react-query";
import { type DragEvent, type ReactNode, useEffect, useId, useRef, useState } from "react";
import { api, unwrap } from "../api.ts";
import { move } from "../move.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { SmallButton } from "../ui/SmallButton.tsx";
import { type AdminLesson, type AdminPath, pathKey, usePermissions, useRefreshCatalog } from "./panel.ts";
import { StatusBadge } from "./PanelFrame.tsx";
import {
  dropPosition,
  findLesson,
  findUnit,
  type Modules,
  placeLesson,
  placeUnit,
  stepLesson,
  stepUnit,
} from "./tree.ts";

type Kind = "module" | "unit" | "lesson";
type Item = { id: string; title: string };
type Dragged = { kind: Kind; id: string } | null;
/** Onde o item vai cair: antes ou depois de target. */
type Over = { target: string; after: boolean } | null;

/** Quem cada nível aceita receber: um igual, que fica ao lado, ou o nível logo abaixo, que entra no fim. */
const ACCEPTS: Record<Kind, Kind[]> = { module: ["module", "unit"], unit: ["unit", "lesson"], lesson: ["lesson"] };
const RENAME_LABELS = { module: "Novo nome do módulo", unit: "Novo nome da unidade" };
const buttonId = (id: string, direction: -1 | 1) => `${direction === 1 ? "down" : "up"}-${id}`;

/** Uma mudança por vez em cada trilha, na ordem em que foram feitas. */
function usePathChange<T>(pathId: string, change: (input: T) => Promise<unknown>) {
  const refresh = useRefreshCatalog();
  return useMutation({ mutationFn: change, scope: { id: `path-${pathId}` }, onSuccess: refresh });
}

/** A tela muda na hora e a API confirma depois. Se ela recusar, vale o que está salvo. */
function useReorder(path: AdminPath) {
  const client = useQueryClient();
  const refresh = useRefreshCatalog();
  const mutationKey = ["reorder", path.id];
  const { mutate, error } = useMutation({
    mutationKey,
    scope: { id: `path-${path.id}` },
    mutationFn: (modules: Modules) =>
      unwrap(
        api.PUT("/admin/learning-paths/{id}/structure", {
          params: { path: { id: path.id } },
          body: {
            modules: modules.map((module) => ({
              id: module.id,
              units: module.units.map((unit) => ({ id: unit.id, lessonIds: unit.lessons.map((lesson) => lesson.id) })),
            })),
          },
        }),
      ),
    onSettled: async () => {
      // Com outra mudança na fila, consultar agora desfaria na tela o que a pessoa acabou de mover.
      if (client.isMutating({ mutationKey }) === 1) await refresh();
    },
  });
  const reorder = (modules: Modules) => {
    void client.cancelQueries({ queryKey: pathKey(path.id) });
    client.setQueryData<AdminPath>(pathKey(path.id), (current) => current && { ...current, modules });
    mutate(modules);
  };
  return { reorder, error };
}

/** Módulos, unidades e lições. Dá para arrastar pela alça ou usar os botões, que funcionam com teclado e toque. */
export function PathTreeEditor({ path }: { path: AdminPath }) {
  const { canEdit } = usePermissions();
  const { reorder, error } = useReorder(path);
  const { modules } = path;
  const [dragged, setDragged] = useState<Dragged>(null);
  const [over, setOver] = useState<Over>(null);
  const [message, setMessage] = useState("");
  const focusNext = useRef<string | null>(null);

  // Ao mudar de lugar, o botão usado pode ser recriado: o foco volta para ele.
  useEffect(() => {
    if (focusNext.current) document.getElementById(focusNext.current)?.focus();
    focusNext.current = null;
  }, [modules]);

  function apply(next: Modules, item: Item, kind: Kind) {
    reorder(next);
    if (kind === "module") {
      setMessage(`${item.title} agora é o módulo ${next.findIndex((module) => module.id === item.id) + 1}.`);
      return;
    }
    if (kind === "lesson") {
      const at = findLesson(next, item.id);
      if (at) setMessage(`${item.title} agora é a lição ${at.lesson + 1} de ${at.unit.title}.`);
      return;
    }
    const at = findUnit(next, item.id);
    if (at) setMessage(`${item.title} agora é a unidade ${at.unit + 1} de ${next[at.module]!.title}.`);
  }

  function step(kind: Kind, item: Item, direction: -1 | 1) {
    const index = modules.findIndex((module) => module.id === item.id);
    const next =
      kind === "module"
        ? move(modules, index, index + direction)
        : (kind === "unit" ? stepUnit : stepLesson)(modules, item.id, direction);
    if (!next) return;
    focusNext.current = buttonId(item.id, direction);
    apply(next, item, kind);
  }

  function stopDragging() {
    setDragged(null);
    setOver(null);
  }

  function drop(event: DragEvent) {
    event.preventDefault();
    event.stopPropagation();
    stopDragging();
    if (!dragged || !over || over.target === dragged.id) return;

    if (dragged.kind === "module") {
      const ids = modules.map((module) => module.id);
      const from = ids.indexOf(dragged.id);
      const to = dropPosition(ids, dragged.id, over.target, over.after);
      if (from >= 0 && from !== to) apply(move(modules, from, to), modules[from]!, "module");
      return;
    }
    if (dragged.kind === "lesson") {
      const from = findLesson(modules, dragged.id);
      const units = modules.flatMap((module) => module.units);
      const target = findLesson(modules, over.target)?.unit ?? units.find((unit) => unit.id === over.target);
      if (!from || !target) return;
      const ids = target.lessons.map((lesson) => lesson.id);
      const position = dropPosition(ids, dragged.id, over.target, over.after);
      if (target === from.unit && position === from.lesson) return;
      apply(placeLesson(modules, dragged.id, target.id, position), from.unit.lessons[from.lesson]!, "lesson");
      return;
    }
    const from = findUnit(modules, dragged.id);
    // Solta sobre outra unidade ou sobre um módulo, que a recebe no fim.
    const target = findUnit(modules, over.target)?.module ?? modules.findIndex((item) => item.id === over.target);
    if (!from || target < 0) return;
    const ids = modules[target]!.units.map((unit) => unit.id);
    const position = dropPosition(ids, dragged.id, over.target, over.after);
    if (target === from.module && position === from.unit) return;
    const unit = modules[from.module]!.units[from.unit]!;
    apply(placeUnit(modules, unit.id, target, position), unit, "unit");
  }

  /** Se este nível não aceita o que está sendo arrastado, quem responde é o item em volta. */
  function dragOver(event: DragEvent<HTMLElement>, kind: Kind, id: string) {
    if (!dragged || !ACCEPTS[kind].includes(dragged.kind)) return;
    event.preventDefault();
    event.stopPropagation();
    const box = event.currentTarget.getBoundingClientRect();
    const after = dragged.kind !== kind || event.clientY > box.top + box.height / 2;
    if (over?.target !== id || over.after !== after) setOver({ target: id, after });
  }

  const row = (kind: Kind, item: Item) => ({
    kind,
    title: item.title,
    canEdit,
    mark:
      dragged && over?.target === item.id && dragged.id !== item.id
        ? over.after
          ? ("after" as const)
          : ("before" as const)
        : undefined,
    onDragOver: (event: DragEvent<HTMLElement>) => dragOver(event, kind, item.id),
    onDrop: drop,
  });
  const controls = (kind: Kind, item: Item) => ({
    pathId: path.id,
    kind,
    item,
    canEdit,
    onStep: (direction: -1 | 1) => step(kind, item, direction),
    onDragStart: () => setDragged({ kind, id: item.id }),
    onDragEnd: stopDragging,
  });

  return (
    <section aria-labelledby="tree-title" className="min-w-0 space-y-5">
      <h2 id="tree-title" className="text-xl font-bold">
        Módulos, unidades e lições
      </h2>
      <p role="status" className="sr-only">
        {message}
      </p>
      {error && <Notice tone="error">{error.message}</Notice>}
      {modules.length === 0 && <p className="text-muted">Esta trilha ainda não tem módulos.</p>}
      <ol className="space-y-5">
        {modules.map((module, index) => {
          const isFirst = index === 0;
          const isLast = index === modules.length - 1;
          return (
            <Row key={module.id} {...row("module", module)}>
              <Controls
                {...controls("module", module)}
                isFirst={isFirst}
                isLast={isLast}
                isEmpty={module.units.length === 0}
              />
              {module.units.length > 0 && (
                <ol className="space-y-2">
                  {module.units.map((unit, unitIndex) => (
                    <Row key={unit.id} {...row("unit", unit)}>
                      <Controls
                        {...controls("unit", unit)}
                        isFirst={isFirst && unitIndex === 0}
                        isLast={isLast && unitIndex === module.units.length - 1}
                        isEmpty={unit.lessons.length === 0}
                      />
                      {unit.lessons.length > 0 && (
                        <ol className="space-y-2">
                          {unit.lessons.map((lesson) => (
                            <Row key={lesson.id} {...row("lesson", lesson)}>
                              <Controls
                                {...controls("lesson", lesson)}
                                lesson={lesson}
                                isFirst={stepLesson(modules, lesson.id, -1) === null}
                                isLast={stepLesson(modules, lesson.id, 1) === null}
                                isEmpty={false}
                              />
                            </Row>
                          ))}
                        </ol>
                      )}
                      {canEdit && <AddLesson pathId={path.id} unit={unit} />}
                    </Row>
                  ))}
                </ol>
              )}
              {canEdit && <AddItem pathId={path.id} module={module} />}
            </Row>
          );
        })}
      </ol>
      {canEdit && <AddItem pathId={path.id} />}
    </section>
  );
}

type RowProps = {
  kind: Kind;
  title: string;
  canEdit: boolean;
  mark?: "before" | "after";
  onDragOver: (event: DragEvent<HTMLElement>) => void;
  onDrop: (event: DragEvent) => void;
  children: ReactNode;
};

const ROW_STYLES = {
  module: "space-y-4 rounded-2xl border-line p-4 shadow-card sm:p-5",
  unit: "space-y-3 rounded-xl border-line bg-canvas p-3",
  lesson: "rounded-lg border-line p-2",
};
const MARK_STYLES = {
  before: "shadow-[0_-4px_0_var(--color-control)]",
  after: "shadow-[0_4px_0_var(--color-control)]",
};

function Row({ kind, title, canEdit, mark, onDragOver, onDrop, children }: RowProps) {
  return (
    <li
      aria-label={title}
      data-row
      {...(canEdit && { onDragOver, onDrop })}
      className={`border ${kind === "unit" ? "" : "bg-page"} ${ROW_STYLES[kind]} ${mark ? MARK_STYLES[mark] : ""}`}
    >
      {children}
    </li>
  );
}

type ControlsProps = {
  lesson?: AdminLesson;
  pathId: string;
  kind: Kind;
  item: Item;
  isFirst: boolean;
  isLast: boolean;
  isEmpty: boolean;
  canEdit: boolean;
  onStep: (direction: -1 | 1) => void;
  onDragStart: () => void;
  onDragEnd: () => void;
};

/** O nome do item e o que dá para fazer com ele. */
function Controls(props: ControlsProps) {
  const { lesson, pathId, kind, item, isFirst, isLast, isEmpty, canEdit, onStep, onDragStart, onDragEnd } = props;
  const [editing, setEditing] = useState(false);
  const wasEditing = useRef(false);
  const renameId = useId();
  const params = { path: { id: item.id } };
  const remove = usePathChange(pathId, () =>
    unwrap(
      kind === "module" ? api.DELETE("/admin/modules/{id}", { params }) : api.DELETE("/admin/units/{id}", { params }),
    ),
  );

  // Ao fechar o formulário, o foco volta para o botão que o abriu.
  useEffect(() => {
    if (wasEditing.current && !editing) document.getElementById(renameId)?.focus();
    wasEditing.current = editing;
  }, [editing, renameId]);

  if (editing && kind !== "lesson")
    return <RenameForm pathId={pathId} kind={kind} item={item} onClose={() => setEditing(false)} />;

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center gap-2">
        {canEdit && (
          // Só para o mouse: quem usa teclado ou toque tem os botões ao lado.
          <span
            aria-hidden="true"
            draggable
            title="Arraste para mudar a ordem"
            data-handle={item.title}
            onDragStart={(event) => {
              event.dataTransfer.effectAllowed = "move";
              event.dataTransfer.setData("text/plain", item.title);
              const dragImage = event.currentTarget.closest("[data-row]");
              if (dragImage) event.dataTransfer.setDragImage(dragImage, 0, 0);
              onDragStart();
            }}
            onDragEnd={onDragEnd}
            className="cursor-grab pointer-coarse:hidden px-1 text-xl leading-none text-muted select-none"
          >
            ⠿
          </span>
        )}
        <span className={`min-w-40 flex-1 break-words ${kind === "module" ? "text-lg font-bold" : ""}`}>
          {lesson ? <LessonLink lesson={lesson} /> : item.title}
        </span>
        {canEdit && (
          // Juntos, para a linha quebrar entre o nome e os botões.
          <div className="flex flex-wrap gap-2">
            <SmallButton
              id={buttonId(item.id, -1)}
              aria-label={`Mover ${item.title} para cima`}
              inactive={isFirst}
              onClick={() => onStep(-1)}
            >
              ↑
            </SmallButton>
            <SmallButton
              id={buttonId(item.id, 1)}
              aria-label={`Mover ${item.title} para baixo`}
              inactive={isLast}
              onClick={() => onStep(1)}
            >
              ↓
            </SmallButton>
            {/* O título da lição muda no editor dela, junto com o texto. */}
            {kind !== "lesson" && (
              <SmallButton id={renameId} aria-label={`Renomear ${item.title}`} onClick={() => setEditing(true)}>
                Renomear
              </SmallButton>
            )}
            {isEmpty && (
              <SmallButton
                aria-label={`Apagar ${item.title}`}
                inactive={remove.isPending}
                onClick={() => remove.mutate(undefined)}
              >
                Apagar
              </SmallButton>
            )}
          </div>
        )}
      </div>
      {remove.error && <Notice tone="error">{remove.error.message}</Notice>}
    </div>
  );
}

/** Abre a versão mais nova. Se a que está no ar for outra, mostra as duas situações. */
function LessonLink({ lesson }: { lesson: AdminLesson }) {
  const [newest, ...older] = lesson.versions;
  if (!newest) return lesson.title;
  return (
    <span className="flex flex-wrap items-center gap-2">
      <TextLink to={`/painel/licoes/${newest.id}`}>{lesson.title}</TextLink>
      {older.some((version) => version.status === "PUBLISHED") && <StatusBadge status="PUBLISHED" />}
      {lesson.archived && newest.status !== "ARCHIVED" && <StatusBadge status="ARCHIVED" />}
      <StatusBadge status={newest.status} />
    </span>
  );
}

type RenameFormProps = { pathId: string; kind: "module" | "unit"; item: Item; onClose: () => void };

function RenameForm({ pathId, kind, item, onClose }: RenameFormProps) {
  const params = { path: { id: item.id } };
  const { mutate, error, isPending } = usePathChange(pathId, (body: { title: string }) =>
    unwrap(
      kind === "module"
        ? api.PATCH("/admin/modules/{id}", { params, body })
        : api.PATCH("/admin/units/{id}", { params, body }),
    ),
  );
  return (
    <Form
      error={error}
      pending={isPending}
      onSubmit={(data) => mutate({ title: String(data.get("title")) }, { onSuccess: onClose })}
    >
      <TextField
        label={RENAME_LABELS[kind]}
        name="title"
        maxLength={160}
        defaultValue={item.title}
        autoFocus
        error={fieldError(error, "title")}
      />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" pending={isPending}>
          Salvar nome
        </Button>
        <Button variant="secondary" onClick={onClose}>
          Cancelar
        </Button>
      </div>
    </Form>
  );
}

/**
 * O campo esvazia ao enviar, e não quando a API responde: com a rede lenta, isso apagaria o título seguinte, que a
 * pessoa já está digitando. Se a API recusar, o texto volta.
 */
function useNewTitle(pathId: string, create: (body: { title: string }) => Promise<unknown>) {
  const [title, setTitle] = useState("");
  const { mutateAsync, error, isPending } = usePathChange(pathId, create);
  const submit = () => {
    setTitle("");
    mutateAsync({ title }).catch(() => setTitle((typed) => typed || title));
  };
  return { title, setTitle, submit, error, pending: isPending && !title };
}

/** Cria uma unidade no módulo ou, sem ele, um módulo na trilha. O foco continua no campo, para criar vários. */
function AddItem({ pathId, module }: { pathId: string; module?: Item }) {
  const { title, setTitle, submit, error, pending } = useNewTitle(pathId, (body) =>
    module
      ? unwrap(api.POST("/admin/modules/{id}/units", { params: { path: { id: module.id } }, body }))
      : unwrap(api.POST("/admin/learning-paths/{id}/modules", { params: { path: { id: pathId } }, body })),
  );
  return (
    <Form error={error} pending={pending} onSubmit={submit}>
      <TextField
        label={module ? `Nova unidade em ${module.title}` : "Novo módulo"}
        name="title"
        maxLength={160}
        value={title}
        onChange={(event) => setTitle(event.target.value)}
        error={fieldError(error, "title")}
        addon={
          <Button type="submit" variant="secondary" pending={pending}>
            Criar
          </Button>
        }
      />
    </Form>
  );
}

/** O campo só aparece quando a pessoa pede, para a lista não ficar cheia de campos vazios. */
function AddLesson({ pathId, unit }: { pathId: string; unit: Item }) {
  const [open, setOpen] = useState(false);
  const { title, setTitle, submit, error, pending } = useNewTitle(pathId, (body) =>
    unwrap(api.POST("/admin/units/{id}/lessons", { params: { path: { id: unit.id } }, body })),
  );
  if (!open) {
    return (
      <SmallButton aria-label={`Nova lição em ${unit.title}`} onClick={() => setOpen(true)}>
        Nova lição
      </SmallButton>
    );
  }
  return (
    <Form error={error} pending={pending} onSubmit={submit}>
      <TextField
        label={`Título da nova lição em ${unit.title}`}
        name="title"
        maxLength={160}
        autoFocus
        value={title}
        onChange={(event) => setTitle(event.target.value)}
        error={fieldError(error, "title")}
        addon={
          <Button type="submit" variant="secondary" pending={pending}>
            Criar
          </Button>
        }
      />
    </Form>
  );
}
