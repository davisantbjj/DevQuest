import { QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";
import type { AdminQuestion } from "./questions.ts";

const user = (...roles: string[]) => ({
  id: "7b0c1a52-5c0c-4a39-9f0e-0f3c0a5b7f11",
  name: "Bia Lima",
  email: "bia@exemplo.com",
  roles: ["STUDENT", ...roles],
  hasPassword: true,
  googleLinked: false,
  profile: null,
  pendingConsents: [],
});
const summary = (id: string, version: number, status: string) => ({
  id,
  version,
  status,
  updatedAt: "2026-12-29T12:00:00Z",
});
const VERSION = {
  id: "v1",
  lessonId: "l1",
  pathId: "p1",
  pathTitle: "Lógica",
  lesson: {
    id: "l1",
    title: "Variáveis",
    archived: false,
    prerequisiteLessonIds: [],
    versions: [summary("v1", 1, "DRAFT")],
  },
  version: 1,
  status: "DRAFT",
  lockVersion: 3,
  title: "Variáveis",
  objective: "Guardar valores",
  estimatedMinutes: 5,
  xpReward: 20,
  content: [
    { type: "TEXT", markdown: "Uma **caixa** <b>com</b> nome" },
    { type: "CODE", language: "java", code: "int x = 1;", caption: "" },
  ],
  references: [],
  questions: [],
  reviews: [],
  authorName: "Bia Lima",
  publishedAt: null,
};

type Handler = (body: unknown) => Response | Promise<Response>;
let handlers: Record<string, Handler>;

function problem(status: number, code: string, extra: object = {}) {
  return Response.json({ title: "Erro", status, code, ...extra }, { status });
}

function open(path: string) {
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const type = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } });
const preview = () => within(screen.getByRole("article"));

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=abc";
  handlers = {
    "GET /me": () => Response.json(user("CONTENT_EDITOR")),
    "GET /admin/learning-paths": () => Response.json([]),
    "GET /admin/skills": () => Response.json([{ id: "s1", code: "tipos", name: "Tipos", areaId: "a1" }]),
    "GET /admin/lesson-versions/v1": () => Response.json(VERSION),
  };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const key = `${request.method} ${new URL(request.url).pathname.replace("/api/v1", "")}`;
      const handler = handlers[key];
      if (!handler) throw new Error(`Sem resposta para ${key}`);
      const isJson = request.headers.get("Content-Type")?.includes("json");
      return handler(isJson ? await request.json() : null);
    }),
  );
});

afterEach(() => vi.unstubAllGlobals());

test("a prévia acompanha o que se escreve e mostra HTML como texto", async () => {
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  expect(preview().getByText("caixa").tagName).toBe("STRONG");
  expect(preview().getByText(/<b>com<\/b>/)).toBeInTheDocument();

  type("Título", "Caixas");
  expect(await preview().findByRole("heading", { name: "Caixas" })).toBeInTheDocument();
  press("Destaque");
  expect(screen.getByLabelText("Tipo de destaque")).toHaveFocus();
  type("Texto do destaque", "Use [nomes](javascript:alert) claros");
  expect(await preview().findByText("nomes")).not.toHaveAttribute("href", expect.stringContaining("javascript"));
});

test("salva o rascunho inteiro com a trava e usa a nova no salvamento seguinte", async () => {
  const save = vi.fn<Handler>((body) => {
    const { lockVersion, ...input } = body as { lockVersion: number };
    return Response.json({ ...VERSION, ...input, lockVersion: lockVersion + 1 });
  });
  handlers["PUT /admin/lesson-versions/v1"] = save;
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  press("Mover bloco 2 para cima");
  expect(screen.getByText("Há mudanças não salvas.")).toBeInTheDocument();
  press("Salvar rascunho");
  expect(await screen.findByText("Rascunho salvo.")).toBeInTheDocument();
  expect(save.mock.calls[0]![0]).toEqual({
    lockVersion: 3,
    title: "Variáveis",
    objective: "Guardar valores",
    estimatedMinutes: 5,
    xpReward: 20,
    content: [VERSION.content[1], VERSION.content[0]],
    references: [],
    questions: [],
  });

  press("Remover bloco 1");
  press("Desfazer");
  type("Título", "Caixas");
  press("Salvar rascunho");
  await waitFor(() => expect(save).toHaveBeenCalledTimes(2));
  expect(save.mock.calls[1]![0]).toMatchObject({ lockVersion: 4, title: "Caixas", content: [{}, {}] });
});

test("edição mais nova de outra pessoa não apaga o que está na tela", async () => {
  handlers["PUT /admin/lesson-versions/v1"] = () =>
    problem(409, "STALE_VERSION", { detail: "Outra pessoa salvou esta lição." });
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  type("Título", "Minha mudança");
  press("Salvar rascunho");
  expect(await screen.findByRole("alert")).toHaveTextContent("Outra pessoa salvou esta lição.");
  expect(screen.getByLabelText("Título")).toHaveValue("Minha mudança");

  handlers["GET /admin/lesson-versions/v1"] = () => Response.json({ ...VERSION, title: "A dela", lockVersion: 4 });
  press("Descartar minhas mudanças e ver o que está salvo");
  await waitFor(() => expect(screen.getByLabelText("Título")).toHaveValue("A dela"));
});

test("ao enviar, o que falta aparece no bloco certo e recebe o foco", async () => {
  handlers["POST /admin/lesson-versions/v1/submission"] = () =>
    problem(422, "VERSION_INCOMPLETE", {
      detail: "Falta preencher algumas coisas.",
      errors: [{ field: "content[1].code", message: "Preencha este campo." }],
    });
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  press("Enviar para revisão");
  await waitFor(() => expect(screen.getByLabelText("Código")).toHaveFocus());
  expect(screen.getByLabelText("Código")).toHaveAccessibleDescription("Preencha este campo.");
  expect(screen.getByRole("alert")).toHaveTextContent("Falta preencher algumas coisas.");
});

test("sair com mudanças não salvas pede confirmação", async () => {
  handlers["GET /admin/review-queue"] = () => Response.json([]);
  const router = open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  type("Título", "Caixas");
  fireEvent.click(screen.getByRole("link", { name: "Revisão" }));
  await screen.findByRole("alertdialog");
  press("Continuar editando");
  await waitFor(() => expect(screen.queryByRole("alertdialog")).toBeNull());
  expect(screen.getByLabelText("Título")).toHaveValue("Caixas");
  fireEvent.click(screen.getByRole("link", { name: "Revisão" }));
  await screen.findByRole("alertdialog");
  press("Sair sem salvar");
  await waitFor(() => expect(router.state.location.pathname).toBe("/painel/revisao"));
});

const addQuestion = (name: string) =>
  fireEvent.click(within(screen.getByRole("group", { name: "Acrescentar questão" })).getByRole("button", { name }));

test("escreve os quatro formatos com o gabarito junto de cada item", async () => {
  const save = vi.fn<Handler>((body) => Response.json({ ...VERSION, ...(body as object), lockVersion: 4 }));
  handlers["PUT /admin/lesson-versions/v1"] = save;
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");

  addQuestion("Uma resposta certa");
  expect(screen.getByLabelText("Pergunta")).toHaveFocus();
  type("Pergunta", "Qual guarda um número?");
  type("Alternativa 1", "`int`");
  type("Alternativa 2", "`String`");
  type("Comentário da alternativa 2 (opcional)", "Guarda texto.");
  press("Remover alternativa 3");
  fireEvent.click(screen.getByLabelText("A alternativa 2 está certa"));
  fireEvent.click(screen.getByLabelText("A alternativa 1 está certa"));
  type("Dica (opcional)", "Pense no tipo.");
  type("Explicação", "`int` guarda inteiros.");
  await screen.findByLabelText("Habilidades (opcional)");
  type("Habilidades (opcional)", "s1");
  // A dica e o comentário aparecem na prévia, e a resposta pode ser experimentada.
  expect(await preview().findByText("Pense no tipo.")).toBeInTheDocument();
  expect(preview().getByText("Guarda texto.")).toBeInTheDocument();
  expect(preview().getByText("Tipos")).toBeInTheDocument();
  fireEvent.click(preview().getByRole("radio", { name: "String" }));
  expect(preview().getByRole("radio", { name: "String" })).toBeChecked();
  press("Remover questão 1");
  press("Desfazer a remoção da questão");

  addQuestion("Preencher lacunas");
  type("Texto com lacunas", "int {{1}} = 0;");
  type("Respostas aceitas na lacuna 1", "x\ny");
  expect(await preview().findByLabelText("Lacuna 1")).toBeInTheDocument();

  addQuestion("Ordenar blocos");
  type("Bloco de ordenar 1", "Primeiro");
  type("Bloco de ordenar 2", "Segundo");
  press("Remover bloco de ordenar 3");
  press("Aceitar também outra ordem");
  const other = within(screen.getByRole("group", { name: "Outra ordem aceita 1" }));
  fireEvent.click(other.getByRole("button", { name: "Subir Segundo" }));
  addQuestion("Várias respostas certas");

  press("Salvar rascunho");
  await waitFor(() => expect(save).toHaveBeenCalledOnce());
  const { questions } = save.mock.calls[0]![0] as { questions: AdminQuestion[] };
  const ids = questions.map(({ body }) =>
    ("options" in body ? body.options : "blocks" in body ? body.blocks : body.blanks).map((item) => item.id),
  );
  const [single = [], , order = []] = ids;
  expect(questions).toMatchObject([
    {
      type: "SINGLE_CHOICE",
      prompt: "Qual guarda um número?",
      hint: "Pense no tipo.",
      skillIds: ["s1"],
      body: { options: [{ content: "`int`" }, { content: "`String`" }] },
      answerKey: {
        correctOptionIds: [single[0]],
        feedbackByOption: { [single[1]!]: "Guarda texto." },
      },
    },
    { type: "FILL_BLANK", hint: null, answerKey: { blanks: { "1": { accepted: ["x", "y"], caseSensitive: true } } } },
    {
      type: "ORDER_BLOCKS",
      answerKey: {
        acceptedOrders: [
          [order[0], order[1]],
          [order[1], order[0]],
        ],
      },
    },
    { type: "MULTIPLE_CHOICE", answerKey: { correctOptionIds: [] } },
  ]);
});

test("o que falta no gabarito aparece na questão e recebe o foco", async () => {
  handlers["PUT /admin/lesson-versions/v1"] = (body) => Response.json({ ...VERSION, ...(body as object) });
  handlers["POST /admin/lesson-versions/v1/submission"] = () =>
    problem(422, "VERSION_INCOMPLETE", {
      detail: "Falta preencher algumas coisas.",
      errors: [
        { field: "questions[0].answerKey.correctOptionIds", message: "Marque a resposta certa." },
        { field: "questions[1].answerKey.blanks[1].accepted", message: "Escreva ao menos uma resposta certa." },
      ],
    });
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  addQuestion("Uma resposta certa");
  addQuestion("Preencher lacunas");
  type("Texto com lacunas", "{{1}}");
  press("Enviar para revisão");
  await waitFor(() => expect(screen.getByLabelText("A alternativa 1 está certa")).toHaveFocus());
  expect(screen.getByText("Marque a resposta certa.")).toBeInTheDocument();
  expect(screen.getByLabelText("Respostas aceitas na lacuna 1")).toHaveAccessibleDescription(
    /Escreva ao menos uma resposta certa/,
  );
  // Com as questões trocadas de lugar, o erro apontaria para a errada.
  press("Mover questão 2 para cima");
  expect(screen.queryByText("Marque a resposta certa.")).toBeNull();
});

test("imagem grande demais nem sai do computador", async () => {
  open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  press("Imagem");
  press("Enviar imagem");
  expect(screen.getByText("Escolha uma imagem.")).toBeInTheDocument();
  const big = new File([new Uint8Array(2 * 1024 * 1024 + 1)], "foto.png", { type: "image/png" });
  fireEvent.change(screen.getByLabelText("Imagem"), { target: { files: [big] } });
  press("Enviar imagem");
  expect(screen.getByText("A imagem precisa ter até 2 MB.")).toBeInTheDocument();
});

test("o revisor lê, comenta e devolve, mas não edita", async () => {
  handlers["GET /me"] = () => Response.json(user("CONTENT_REVIEWER"));
  let saved: object = { ...VERSION, status: "TECHNICAL_REVIEW" };
  handlers["GET /admin/lesson-versions/v1"] = () => Response.json(saved);
  const review = vi.fn<Handler>((body) => {
    const entry = { stage: "TECHNICAL", reviewerName: "Rui", createdAt: "2026-12-29T13:00:00Z" };
    saved = { ...VERSION, reviews: [{ ...entry, ...(body as object) }] };
    return Response.json(saved);
  });
  handlers["POST /admin/lesson-versions/v1/reviews"] = review;
  open("/painel/licoes/v1");
  await screen.findByRole("heading", { name: "Revisão técnica" });
  expect(screen.queryByLabelText("Título")).toBeNull();
  expect(screen.queryByRole("button", { name: /Salvar|Publicar|Arquivar|Apagar/ })).toBeNull();
  type("Comentário", "Falta um exemplo");
  press("Pedir mudanças");
  expect(await screen.findByText(/Rui pediu mudanças/)).toBeInTheDocument();
  expect(review.mock.calls[0]![0]).toEqual({ decision: "CHANGES_REQUESTED", comment: "Falta um exemplo" });
});

test("apagar pergunta antes e volta para a trilha", async () => {
  handlers["DELETE /admin/lessons/l1"] = () => new Response(null, { status: 204 });
  handlers["GET /admin/areas"] = () => Response.json([]);
  handlers["GET /admin/learning-paths/p1"] = () => problem(404, "NOT_FOUND");
  const router = open("/painel/licoes/v1");
  await screen.findByLabelText("Título");
  type("Título", "Não salvo");
  press("Apagar lição");
  expect(screen.getByRole("button", { name: "Cancelar" })).toHaveFocus();
  press("Sim, apagar");
  await waitFor(() => expect(router.state.location.pathname).toBe("/painel/trilhas/p1"));
});
