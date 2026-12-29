import { QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";
import type { AttemptRequest, AttemptResult, LessonNode, LessonSession, StudentQuestion } from "./study.ts";

const USER = {
  id: "u1",
  name: "Ana Souza",
  email: "ana@exemplo.com",
  roles: ["STUDENT"],
  hasPassword: true,
  googleLinked: false,
  profile: {
    universityCourse: null,
    experienceLevel: "NONE",
    startingPoint: "FROM_SCRATCH",
    goals: [],
    interests: [],
    dailyMinutes: 10,
    timezone: "America/Sao_Paulo",
  },
  pendingConsents: [],
};
const question = (id: string, position: number): StudentQuestion => ({
  id,
  position,
  type: "SINGLE_CHOICE",
  prompt: `Pergunta ${position}`,
  body: {
    options: [
      { id: "b", content: "Dois" },
      { id: "a", content: "Um" },
    ],
  },
  hasHint: true,
  resolved: false,
  attempts: 0,
  lastAttempt: null,
});
const SESSION: LessonSession = {
  id: "s1",
  lessonId: "l1",
  lessonVersion: 1,
  pathSlug: "logica",
  pathTitle: "Lógica",
  title: "Variáveis",
  objective: "Guardar valores",
  estimatedMinutes: 5,
  xpReward: 20,
  content: [{ type: "TEXT", markdown: "Uma caixa com nome." }],
  references: [],
  questions: [question("q1", 1), question("q2", 2)],
  startedAt: "2026-12-29T12:00:00Z",
  completedAt: null,
};
const result = (changes: Partial<AttemptResult>): AttemptResult => ({
  correct: false,
  attemptNumber: 1,
  feedback: null,
  hint: "Conte de novo.",
  explanation: null,
  solution: null,
  remainingQuestions: 2,
  ...changes,
});
const RIGHT = result({
  correct: true,
  hint: null,
  explanation: "Porque sim.",
  solution: { optionIds: ["a"] },
  remainingQuestions: 1,
});
const lesson = (id: string, title: string, state: LessonNode["state"], extra: Partial<LessonNode> = {}): LessonNode => ({
  id,
  title,
  estimatedMinutes: 5,
  state,
  bestScore: null,
  missingPrerequisites: [],
  ...extra,
});
const PATH = {
  path: {
    id: "p1",
    slug: "logica",
    title: "Lógica",
    description: "",
    areaId: "a1",
    difficulty: "BEGINNER",
    estimatedMinutes: 15,
    lessonCount: 3,
    enrollment: { status: "ACTIVE", completedLessons: 1, progressPercent: 33 },
  },
  prerequisites: [],
  modules: [
    {
      id: "m1",
      title: "Começo",
      units: [
        {
          id: "un1",
          title: "Valores",
          lessons: [
            lesson("l0", "Olá", "COMPLETED", { bestScore: 80 }),
            lesson("l1", "Variáveis", "IN_PROGRESS"),
            lesson("l2", "Contas", "LOCKED", { missingPrerequisites: [{ id: "x", title: "Tipos", met: false }] }),
          ],
        },
      ],
    },
  ],
};

type Handler = (body: unknown) => Response | Promise<Response>;
let handlers: Record<string, Handler>;

function problem(status: number, code: string, detail = "Erro") {
  return Response.json({ title: "Erro", status, code, detail }, { status });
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
const choose = (name: string) => fireEvent.click(screen.getByRole("radio", { name }));

/** Responde cada tentativa com o próximo resultado e guarda o que foi enviado. */
function answers(...replies: (AttemptResult | Response)[]) {
  const sent: AttemptRequest[] = [];
  handlers["POST /lesson-sessions/s1/attempts"] = (body) => {
    sent.push(body as AttemptRequest);
    const reply = replies.shift()!;
    return reply instanceof Response ? reply : Response.json(reply);
  };
  return sent;
}

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=abc";
  handlers = {
    "GET /me": () => Response.json(USER),
    "GET /me/enrollments": () => Response.json([]),
    "GET /me/journey": () => problem(404, "NO_ACTIVE_JOURNEY"),
    "POST /lessons/l1/sessions": () => Response.json(SESSION),
    "GET /learning-paths/logica": () => Response.json(PATH),
  };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const key = `${request.method} ${new URL(request.url).pathname.replace("/api/v1", "")}`;
      const handler = handlers[key];
      if (!handler) throw new Error(`Sem resposta para ${key}`);
      const isJson = request.headers.get("Content-Type")?.includes("json");
      return handler(isJson ? await request.json() : undefined);
    }),
  );
});

afterEach(() => {
  vi.unstubAllGlobals();
});

test("lê, erra, vê a dica, acerta e chega ao fim", async () => {
  const sent = answers(result({ feedback: "Dois é demais." }), RIGHT, { ...RIGHT, remainingQuestions: 0 });
  open("/licoes/l1");

  expect(await screen.findByRole("heading", { level: 1, name: "Variáveis" })).toBeVisible();
  press("Ir para as questões");
  press("Responder");
  expect(screen.getByRole("alert")).toHaveTextContent("Escolha uma alternativa.");

  choose("Dois");
  press("Responder");
  const verdict = await screen.findByRole("status");
  expect(verdict).toHaveTextContent("Ainda não. Tente de novo.");
  expect(verdict).toHaveTextContent("Dois é demais.");
  expect(verdict).toHaveTextContent("Conte de novo.");
  await waitFor(() => expect(verdict).toHaveFocus());

  press("Responder de novo");
  expect(screen.getByRole("alert")).toHaveTextContent("Mude a resposta antes de tentar de novo.");
  expect(sent).toHaveLength(1);

  choose("Um");
  press("Responder de novo");
  expect(await screen.findByText("Isso aí, você acertou!")).toBeVisible();
  expect(screen.getByText("Porque sim.")).toBeVisible();
  expect(screen.getByRole("radio", { name: "Um" })).toBeDisabled();
  expect(screen.getByRole("progressbar")).toHaveAttribute("aria-valuetext", "1 de 2 questões resolvidas");
  expect(new Set(sent.map((attempt) => attempt.clientAttemptId)).size).toBe(2);

  press("Continuar");
  expect(await screen.findByRole("heading", { name: "Questão 2" })).toBeVisible();
  choose("Um");
  press("Responder");
  await screen.findByText("Isso aí, você acertou!");
  press("Continuar");
  expect(await screen.findByRole("heading", { name: "Você acertou todas as questões!" })).toBeVisible();
  expect(screen.getByRole("link", { name: "Voltar para a trilha" })).toHaveAttribute("href", "/trilhas/logica");
});

test("no terceiro erro mostra a resposta certa", async () => {
  const last = { answer: { optionIds: ["b"] }, result: result({ attemptNumber: 2 }) };
  handlers["POST /lessons/l1/sessions"] = () =>
    Response.json({ ...SESSION, questions: [{ ...question("q1", 1), attempts: 2, lastAttempt: last }] });
  answers(result({ attemptNumber: 3, explanation: "Porque sim.", solution: { optionIds: ["b"] } }));
  open("/licoes/l1");

  // Retoma direto na questão, com a resposta anterior marcada.
  expect(await screen.findByRole("radio", { name: "Dois" })).toBeChecked();
  choose("Um");
  press("Responder de novo");
  const verdict = await screen.findByText("Resposta certa");
  expect(within(verdict.parentElement!).getByRole("listitem")).toHaveTextContent("Dois");
  expect(screen.queryByText("Conte de novo.")).not.toBeInTheDocument();
});

test("se a internet cair, reenviar usa o mesmo código", async () => {
  const sent = answers(new Response(null, { status: 502 }), RIGHT);
  open("/licoes/l1");
  await screen.findByRole("heading", { level: 1, name: "Variáveis" });
  press("Ir para as questões");
  choose("Um");
  press("Responder");
  expect(await screen.findByRole("alert")).toHaveTextContent("O DevQuest está com um problema");
  press("Responder");
  expect(await screen.findByText("Isso aí, você acertou!")).toBeVisible();
  expect(sent[1]).toEqual(sent[0]);
});

test("questão já resolvida em outro aparelho é atualizada na tela", async () => {
  answers(problem(409, "QUESTION_ALREADY_RESOLVED", "Você já acertou esta questão."));
  open("/licoes/l1");
  await screen.findByRole("heading", { level: 1, name: "Variáveis" });
  press("Ir para as questões");
  choose("Dois");
  const done = { ...question("q1", 1), resolved: true, attempts: 1 };
  handlers["POST /lessons/l1/sessions"] = () =>
    Response.json({
      ...SESSION,
      questions: [{ ...done, lastAttempt: { answer: { optionIds: ["a"] }, result: RIGHT } }, question("q2", 2)],
    });
  press("Responder");
  expect(await screen.findByRole("button", { name: "Continuar" })).toBeVisible();
  expect(screen.getByRole("radio", { name: "Um" })).toBeChecked();
});

test("lição bloqueada explica o motivo", async () => {
  handlers["POST /lessons/l1/sessions"] = () => problem(422, "LESSON_LOCKED", "Conclua antes as que ela exige.");
  open("/licoes/l1");
  expect(await screen.findByRole("heading", { name: "Esta lição está bloqueada" })).toBeVisible();
  expect(screen.getByText("Conclua antes as que ela exige.")).toBeVisible();
});

test("o mapa mostra o estado de cada lição e a atual em destaque", async () => {
  open("/trilhas/logica");
  expect(await screen.findByText("Concluída · 5 min · Melhor nota: 80%")).toBeVisible();
  expect(screen.getByRole("link", { name: "Olá" })).toHaveAttribute("href", "/licoes/l0");
  expect(screen.getByRole("link", { name: "Continuar: Variáveis" })).toHaveAttribute("href", "/licoes/l1");
  expect(screen.getByText("Bloqueada · 5 min · Conclua antes: Tipos")).toBeVisible();
  expect(screen.queryByRole("link", { name: "Contas" })).not.toBeInTheDocument();
  expect(screen.getByRole("progressbar", { name: "Progresso da trilha" })).toHaveAttribute("aria-valuenow", "1");
});

test("começar a trilha leva à primeira lição", async () => {
  handlers["GET /learning-paths/logica"] = () =>
    Response.json({ ...PATH, path: { ...PATH.path, enrollment: null } });
  handlers["PUT /me/enrollments/p1"] = () =>
    Response.json({ path: PATH.path, startedAt: "2026-12-29T12:00:00Z", completedAt: null, nextLesson: null });
  const router = open("/trilhas/logica");
  fireEvent.click(await screen.findByRole("button", { name: "Começar a trilha" }));
  await waitFor(() => expect(router.state.location.pathname).toBe("/licoes/l1"));
});

test("o visitante vê a trilha sem cadeados e é levado a entrar", async () => {
  handlers["GET /me"] = () => problem(401, "UNAUTHENTICATED");
  handlers["GET /learning-paths/logica"] = () =>
    Response.json({ ...PATH, path: { ...PATH.path, enrollment: null } });
  open("/trilhas/logica");
  expect(await screen.findByRole("link", { name: "Entrar para começar" })).toBeVisible();
  expect(screen.queryByText(/Bloqueada/)).not.toBeInTheDocument();
});

test("segue e deixa uma jornada", async () => {
  const journey = { id: "j1", slug: "do-zero", title: "Do zero", description: "", pathCount: 1, estimatedMinutes: 15 };
  const mine = {
    journey,
    progressPercent: 33,
    completedPaths: 0,
    currentPath: PATH.path,
    nextLesson: lesson("l1", "Variáveis", "IN_PROGRESS"),
    startedAt: "2026-12-29T12:00:00Z",
  };
  let active = false;
  handlers["GET /journeys/do-zero"] = () => Response.json({ journey, paths: [PATH.path] });
  handlers["GET /me/journey"] = () => (active ? Response.json(mine) : problem(404, "NO_ACTIVE_JOURNEY"));
  handlers["PUT /me/journey"] = () => {
    active = true;
    return Response.json(mine);
  };
  handlers["DELETE /me/journey"] = () => {
    active = false;
    return new Response(null, { status: 204 });
  };
  open("/jornadas/do-zero");
  fireEvent.click(await screen.findByRole("button", { name: "Seguir esta jornada" }));
  expect(await screen.findByRole("link", { name: "Continuar a lição" })).toHaveAttribute("href", "/licoes/l1");
  press("Sair da jornada");
  expect(await screen.findByRole("button", { name: "Seguir esta jornada" })).toBeVisible();
});
