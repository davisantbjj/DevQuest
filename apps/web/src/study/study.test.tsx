import { QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";
import type { AssessmentState, PlacementTest } from "./placement.ts";
import type {
  Achievement,
  AttemptRequest,
  AttemptResult,
  CompletionResult,
  Dashboard,
  LessonNode,
  LessonSession,
  Mission,
  ReviewAttemptRequest,
  ReviewResult,
  StudentQuestion,
} from "./study.ts";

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
    enrollment: { status: "ACTIVE", completedLessons: 1, skippedLessons: 0, progressPercent: 33 },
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

const stats = (totalXp: number): CompletionResult["stats"] => ({
  totalXp,
  level: 1,
  levelTitle: "Iniciante",
  xpForCurrentLevel: 0,
  xpForNextLevel: null,
  currentStreak: 0,
  longestStreak: 0,
  studiedToday: false,
});
const xp = (source: "LESSON" | "LESSON_BONUS", amount: number, reason: string) => ({
  source,
  amount,
  reason,
  createdAt: "2026-12-29T12:00:00Z",
});
const COMPLETION: CompletionResult = {
  score: 50,
  firstCompletion: true,
  xpEarned: 20,
  xpBreakdown: [xp("LESSON", 20, "Lição concluída")],
  stats: stats(60),
  leveledUp: false,
  unlockedAchievements: [],
  completedMissions: [],
  pathCompleted: false,
  nextLesson: lesson("l2", "Contas", "AVAILABLE"),
};

const achievement = (title: string, progress: number, threshold: number, unlockedAt: string | null): Achievement => ({
  code: title,
  title,
  description: "Continue estudando.",
  unlockedAt,
  progress,
  threshold,
});

const mission = (title: string, progress: number, target: number, completedAt: string | null = null): Mission => ({
  id: title,
  title,
  period: "DAILY",
  progress,
  target,
  xpReward: 5,
  endsAt: "2026-12-30T03:00:00Z",
  completedAt,
});

const today = (changes: Partial<Dashboard> = {}) =>
  Response.json({ stats: stats(40), journey: null, enrollments: [], missions: [], reviewsDue: 0, ...changes });

type Handler = (body: unknown, url: URL) => Response | Promise<Response>;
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
    "GET /me/dashboard": () => today(),
    "GET /journeys": () => Response.json([]),
    "GET /me/gamification": () => Response.json(stats(40)),
    "GET /me/reviews": () => Response.json({ dueTotal: 0, questions: [] }),
    "GET /me/journey": () => problem(404, "NO_ACTIVE_JOURNEY"),
    "POST /lessons/l1/sessions": () => Response.json(SESSION),
    "GET /learning-paths/logica": () => Response.json(PATH),
  };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const url = new URL(request.url);
      const key = `${request.method} ${url.pathname.replace("/api/v1", "")}`;
      const handler = handlers[key];
      if (!handler) throw new Error(`Sem resposta para ${key}`);
      const isJson = request.headers.get("Content-Type")?.includes("json");
      return handler(isJson ? await request.json() : undefined, url);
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

  // A internet cai na hora de concluir; tentar de novo resolve.
  handlers["POST /lesson-sessions/s1/completion"] = () => new Response(null, { status: 502 });
  press("Concluir a lição");
  expect(await screen.findByRole("alert")).toHaveTextContent("O DevQuest está com um problema");
  handlers["POST /lesson-sessions/s1/completion"] = () => Response.json(COMPLETION);
  press("Concluir a lição");
  expect(await screen.findByRole("heading", { level: 1, name: "Lição concluída!" })).toBeVisible();
  expect(screen.getByRole("main")).toHaveFocus();
  expect(screen.getByText("50%")).toBeVisible();
  expect(screen.getByRole("list", { name: "XP ganho" })).toHaveTextContent("+20 XP · Lição concluída");
  expect(screen.getByText("60 XP")).toBeVisible();
  expect(screen.getByRole("link", { name: "Começar a lição" })).toHaveAttribute("href", "/licoes/l2");
  expect(screen.getByRole("link", { name: "Voltar para a trilha" })).toHaveAttribute("href", "/trilhas/logica");
});

test("refazer uma lição de leitura não rende XP nem mostra nota", async () => {
  handlers["POST /lessons/l1/sessions"] = () => Response.json({ ...SESSION, questions: [] });
  handlers["POST /lesson-sessions/s1/completion"] = () =>
    Response.json({ ...COMPLETION, score: 100, firstCompletion: false, xpEarned: 0, xpBreakdown: [], nextLesson: null });
  open("/licoes/l1");
  fireEvent.click(await screen.findByRole("button", { name: "Concluir a lição" }));
  expect(await screen.findByRole("heading", { name: "Lição refeita!" })).toBeVisible();
  expect(screen.getByText(/Refazer não rende o XP da lição de novo/)).toBeVisible();
  expect(screen.queryByText(/Nota/)).not.toBeInTheDocument();
  expect(screen.queryByRole("list", { name: "XP ganho" })).not.toBeInTheDocument();
});

test("ao fechar a trilha, mostra o próximo passo da jornada", async () => {
  handlers["POST /lessons/l1/sessions"] = () => Response.json({ ...SESSION, questions: [] });
  handlers["POST /lesson-sessions/s1/completion"] = () =>
    Response.json({ ...COMPLETION, pathCompleted: true, nextLesson: null });
  handlers["GET /me/journey"] = () =>
    Response.json({
      journey: { id: "j1", slug: "do-zero", title: "Do zero", description: "", pathCount: 2, estimatedMinutes: 15 },
      progressPercent: 50,
      completedPaths: 1,
      currentPath: { ...PATH.path, id: "p2", slug: "git", title: "Git" },
      nextLesson: lesson("g1", "Commits", "AVAILABLE"),
      startedAt: "2026-12-29T12:00:00Z",
    });
  open("/licoes/l1");
  fireEvent.click(await screen.findByRole("button", { name: "Concluir a lição" }));
  expect(await screen.findByRole("heading", { name: "Você concluiu a trilha Lógica!" })).toBeVisible();
  expect(await screen.findByText(/, em Git/)).toHaveTextContent("Próxima lição: Commits, em Git");
  expect(screen.getByRole("link", { name: "Começar a lição" })).toHaveAttribute("href", "/licoes/g1");
});

test("o fim da lição conta o nível novo, a sequência e as conquistas", async () => {
  handlers["POST /lessons/l1/sessions"] = () => Response.json({ ...SESSION, questions: [] });
  handlers["POST /lesson-sessions/s1/completion"] = () =>
    Response.json({
      ...COMPLETION,
      leveledUp: true,
      stats: { ...stats(60), level: 2, xpForCurrentLevel: 50, xpForNextLevel: 120, currentStreak: 1, studiedToday: true },
      unlockedAchievements: [achievement("Primeiro commit", 1, 1, "2026-12-29T12:00:00Z")],
      completedMissions: [mission("Conclua 1 lição hoje", 1, 1, "2026-12-29T12:00:00Z")],
    });
  open("/licoes/l1");
  fireEvent.click(await screen.findByRole("button", { name: "Concluir a lição" }));
  expect(await screen.findByText("Você subiu para o nível 2 (Iniciante)!")).toBeVisible();
  expect(screen.getByText(/Faltam 60 XP para o nível 3/)).toBeVisible();
  expect(screen.getByText("1 dia seguido")).toBeVisible();
  expect(screen.getByRole("list", { name: "Conquistas desbloqueadas" })).toHaveTextContent("Conquista: Primeiro commit");
  expect(screen.getByRole("list", { name: "Missões cumpridas" })).toHaveTextContent(
    "+5 XP · Missão cumprida: Conclua 1 lição hoje",
  );
});

test("o início mostra o nível e a sequência", async () => {
  const now = { ...stats(119), level: 2, xpForCurrentLevel: 50, xpForNextLevel: 120, currentStreak: 3, longestStreak: 5 };
  handlers["GET /me/dashboard"] = () => today({ stats: now });
  open("/inicio");
  const progress = await screen.findByRole("region", { name: "Seu progresso" });
  expect(within(progress).getByRole("progressbar")).toHaveAttribute("aria-valuetext", "69 de 70 XP");
  expect(progress).toHaveTextContent("Falta 1 XP para o nível 3.");
  expect(progress).toHaveTextContent("3 dias seguidos");
  expect(progress).toHaveTextContent("Conclua uma lição ou revise 5 questões hoje para manter a sequência.");
  expect(progress).toHaveTextContent("Seu recorde: 5 dias");
});

test("no último nível não há barra, e sem sequência há um convite", async () => {
  handlers["GET /me/dashboard"] = () => today({ stats: { ...stats(9000), level: 20, xpForCurrentLevel: 4370 } });
  open("/inicio");
  const progress = await screen.findByRole("region", { name: "Seu progresso" });
  expect(progress).toHaveTextContent("Você chegou ao último nível.");
  expect(progress).toHaveTextContent("Conclua uma lição ou revise 5 questões hoje para começar uma sequência.");
  expect(within(progress).queryByRole("progressbar")).not.toBeInTheDocument();
});

test("as conquistas mostram a data, no fuso do perfil, ou quanto falta", async () => {
  handlers["GET /me/achievements"] = () =>
    Response.json([
      achievement("Primeiro commit", 1, 1, "2026-12-30T01:30:00Z"),
      achievement("Pegou o ritmo", 3, 10, null),
    ]);
  open("/conquistas");
  const [first, second] = within(await screen.findByRole("list", { name: "Conquistas" })).getAllByRole("listitem");
  expect(screen.getByText("1 de 2 desbloqueadas")).toBeVisible();
  expect(first).toHaveTextContent("Desbloqueada em 29/12/2026");
  expect(within(second!).getByRole("progressbar")).toHaveAttribute("aria-valuetext", "3 de 10");
});

test("lição já concluída em outro aparelho mostra o resultado, sem abrir outra passagem", async () => {
  answers(problem(409, "SESSION_COMPLETED", "Você já concluiu esta lição."));
  handlers["POST /lesson-sessions/s1/completion"] = () => Response.json(COMPLETION);
  let opened = 0;
  handlers["POST /lessons/l1/sessions"] = () => {
    opened++;
    return Response.json(SESSION);
  };
  open("/licoes/l1");
  fireEvent.click(await screen.findByRole("button", { name: "Ir para as questões" }));
  choose("Um");
  press("Responder");
  expect(await screen.findByRole("heading", { name: "Lição concluída!" })).toBeVisible();
  expect(opened).toBe(1);
});

test("o histórico mostra data no fuso do perfil, nota e XP, em páginas", async () => {
  const pages: (string | null)[] = [];
  handlers["GET /me/history"] = (_, url) => {
    const page = url.searchParams.get("page");
    pages.push(page);
    return Response.json({
      items: [
        {
          lessonId: "l1",
          title: page === "0" ? "Variáveis" : "Olá",
          pathTitle: "Lógica",
          score: 66,
          completedAt: "2026-12-30T01:30:00Z",
          xpEarned: page === "0" ? 20 : 0,
        },
      ],
      page: { page: Number(page), size: 20, totalItems: 21, totalPages: 2 },
    });
  };
  open("/historico");
  const list = await screen.findByRole("list", { name: "Lições concluídas" });
  expect(list).toHaveTextContent("29/12/2026, 22:30");
  expect(list).toHaveTextContent("Nota 66%");
  expect(list).toHaveTextContent("+20 XP");
  expect(await screen.findByRole("link", { name: "40 XP. Ver histórico" })).toBeVisible();
  press("Próxima");
  expect(await screen.findByText("Olá")).toBeVisible();
  expect(screen.getByText("Sem XP")).toBeVisible();
  expect(pages).toEqual(["0", "1"]);
});

test("histórico vazio convida a começar", async () => {
  handlers["GET /me/history"] = () =>
    Response.json({ items: [], page: { page: 0, size: 20, totalItems: 0, totalPages: 0 } });
  open("/historico");
  expect(await screen.findByText("Você ainda não concluiu nenhuma lição.")).toBeVisible();
  expect(screen.getByRole("link", { name: "Ver as trilhas" })).toHaveAttribute("href", "/trilhas");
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

test("o início mostra as missões e o que há para revisar", async () => {
  const missions = [mission("Conclua 1 lição hoje", 1, 1, "2026-12-29T12:00:00Z"), mission("Revise 5 questões hoje", 2, 5)];
  handlers["GET /me/dashboard"] = () => today({ missions, reviewsDue: 3 });
  open("/inicio");
  expect(await screen.findByRole("heading", { name: "3 questões para revisar" })).toBeVisible();
  expect(screen.getByRole("link", { name: "Revisar agora" })).toHaveAttribute("href", "/revisao");
  const [done, pending] = within(await screen.findByRole("list", { name: "Suas missões" })).getAllByRole("listitem");
  expect(done).toHaveTextContent("Cumprida");
  expect(pending).toHaveTextContent("Hoje");
  expect(within(pending!).getByRole("progressbar")).toHaveAttribute("aria-valuetext", "2 de 5");
});

const reviewed = (changes: Partial<ReviewResult>): ReviewResult => ({
  correct: true,
  feedback: null,
  explanation: "Porque sim.",
  solution: { optionIds: ["a"] },
  nextDueOn: "2027-01-01",
  completedMissions: [],
  ...changes,
});

test("revisa cada questão uma vez, cumpre a missão e pede mais", async () => {
  const rounds = [
    { dueTotal: 3, questions: [question("q1", 1), question("q2", 2)] },
    { dueTotal: 1, questions: [question("q3", 1)] },
  ];
  handlers["GET /me/reviews"] = () => Response.json(rounds.shift());
  const replies = [
    new Response(null, { status: 502 }),
    Response.json(reviewed({})),
    Response.json(reviewed({ correct: false, completedMissions: [mission("Revise 5 questões hoje", 5, 5, "agora")] })),
  ];
  const sent: ReviewAttemptRequest[] = [];
  handlers["POST /me/reviews/attempts"] = (body) => {
    sent.push(body as ReviewAttemptRequest);
    return replies.shift()!;
  };
  open("/revisao");
  expect(await screen.findByRole("heading", { name: "Questão 1" })).toBeVisible();
  press("Responder");
  expect(screen.getByRole("alert")).toHaveTextContent("Escolha uma alternativa.");
  choose("Um");
  press("Responder");
  expect(await screen.findByText(/O DevQuest está com um problema/)).toBeVisible();
  press("Responder");
  const verdict = await screen.findByRole("status");
  expect(verdict).toHaveTextContent("Isso aí, você acertou!");
  expect(verdict).toHaveTextContent("Ela volta em 1 de janeiro.");
  await waitFor(() => expect(verdict).toHaveFocus());
  expect(sent[1]).toEqual(sent[0]);

  press("Continuar");
  expect(await screen.findByRole("heading", { name: "Questão 2" })).toBeVisible();
  choose("Dois");
  press("Responder");
  expect(await screen.findByText("Ainda não foi desta vez.")).toBeVisible();
  expect(screen.getByText("Resposta certa")).toBeVisible();
  expect(screen.getByText("Ela volta amanhã.")).toBeVisible();
  expect(screen.queryByRole("button", { name: "Responder" })).not.toBeInTheDocument();
  press("Continuar");

  expect(await screen.findByRole("heading", { name: "Boa rodada, Ana!" })).toBeVisible();
  expect(screen.getByText("Você acertou 1 de 2 questões.")).toBeVisible();
  expect(screen.getByRole("list", { name: "Missões cumpridas" })).toHaveTextContent("Revise 5 questões hoje");
  press("Revisar mais 1");
  expect(await screen.findByRole("heading", { name: "Questão 1" })).toBeVisible();
});

test("questão já revisada em outro aparelho deixa seguir", async () => {
  handlers["GET /me/reviews"] = () => Response.json({ dueTotal: 1, questions: [question("q1", 1)] });
  handlers["POST /me/reviews/attempts"] = () => problem(409, "REVIEW_NOT_DUE");
  open("/revisao");
  fireEvent.click(await screen.findByRole("radio", { name: "Um" }));
  press("Responder");
  expect(await screen.findByText("Esta questão já saiu da revisão de hoje.")).toBeVisible();
  press("Continuar");
  expect(await screen.findByRole("heading", { name: "Revisão em dia, Ana!" })).toBeVisible();
});

test("sem nada para revisar, explica quando algo aparece", async () => {
  open("/revisao");
  expect(await screen.findByText(/Nada para revisar hoje/)).toBeVisible();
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

test("a lição dispensada conta no progresso, continua aberta e não é a atual", async () => {
  const [module] = PATH.modules;
  const lessons = [lesson("l0", "Olá", "SKIPPED"), lesson("l1", "Variáveis", "AVAILABLE")];
  const enrollment = { status: "ACTIVE", completedLessons: 0, skippedLessons: 1, progressPercent: 50 };
  handlers["GET /learning-paths/logica"] = () =>
    Response.json({
      ...PATH,
      path: { ...PATH.path, lessonCount: 2, enrollment },
      modules: [
        { ...module, id: "m0", title: "Pulado", units: [{ id: "un0", title: "Zero", lessons: [lessons[0]] }] },
        { ...module, units: [{ id: "un1", title: "Valores", lessons: [lessons[1]] }] },
      ],
    });
  open("/trilhas/logica");
  expect(await screen.findByText("Dispensada · 5 min")).toBeVisible();
  expect(screen.getByRole("link", { name: "Olá" })).toHaveAttribute("href", "/licoes/l0");
  expect(screen.getByRole("link", { name: "Começar: Variáveis" })).toBeVisible();
  expect(screen.getByRole("progressbar", { name: "Progresso da trilha" })).toHaveAttribute(
    "aria-valuetext",
    "0 de 2 lições concluídas, 1 dispensada",
  );
  // Só o módulo que ainda tem o que estudar oferece o teste.
  expect(screen.getAllByRole("link", { name: /Fazer o teste/ })).toHaveLength(1);
  expect(screen.getByRole("link", { name: "Fazer o teste do módulo Começo" })).toHaveAttribute("href", "/modulos/m1/teste");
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

test("o início mostra um próximo passo e prefere a lição que dá para abrir", async () => {
  const enrollment = (title: string, nextLesson: LessonNode) => ({
    path: { ...PATH.path, id: title, slug: title.toLowerCase(), title } as Dashboard["enrollments"][number]["path"],
    startedAt: "2026-12-29T12:00:00Z",
    completedAt: null,
    nextLesson,
  });
  const enrollments = [
    enrollment("Git", lesson("l8", "Ramos", "LOCKED")),
    enrollment("SQL", lesson("l9", "Consultas", "AVAILABLE")),
  ];
  handlers["GET /me/dashboard"] = () => today({ enrollments });
  open("/inicio");
  const next = await screen.findByRole("region", { name: "Seu próximo passo" });
  expect(next).toHaveTextContent("Consultas, em SQL");
  expect(within(next).getByRole("link")).toHaveAttribute("href", "/licoes/l9");
  expect(within(screen.getByRole("list", { name: "Suas trilhas" })).getAllByRole("listitem")).toHaveLength(2);
});

test("quem vai começar do zero é levado à jornada", async () => {
  handlers["GET /journeys"] = () =>
    Response.json([{ id: "j1", slug: "do-zero", title: "Do zero", description: "", pathCount: 5, estimatedMinutes: 90 }]);
  open("/inicio");
  expect(await screen.findByRole("link", { name: "Ver a jornada" })).toHaveAttribute("href", "/jornadas/do-zero");
});

test("o desempenho mostra o acerto de primeira em cada habilidade", async () => {
  handlers["GET /me/skills"] = () =>
    Response.json([
      { code: "lacos", name: "Laços", questionsAnswered: 12, firstTryPercent: 83, mastered: true },
      { code: "tipos", name: "Tipos", questionsAnswered: 1, firstTryPercent: 0, mastered: false },
    ]);
  open("/desempenho");
  const [first, second] = within(await screen.findByRole("list", { name: "Habilidades" })).getAllByRole("listitem");
  expect(first).toHaveTextContent("Dominada · 12 questões respondidas");
  expect(within(first!).getByRole("progressbar")).toHaveAttribute("aria-valuetext", "83% de primeira");
  expect(second).toHaveTextContent("1 questão respondida");
  expect(second).not.toHaveTextContent("Dominada");
});

const ASSESSMENT: AssessmentState = {
  id: "as1",
  answered: 0,
  maxQuestions: 4,
  nextQuestion: question("q1", 1),
  result: null,
};
const RESULT: AssessmentState = {
  ...ASSESSMENT,
  answered: 2,
  nextQuestion: null,
  result: {
    overallLevel: "BASIC",
    paths: [
      {
        pathId: "p1",
        title: "Lógica",
        level: "BASIC",
        masteredModules: 1,
        totalModules: 3,
        suggestedModule: { id: "m2", title: "Decisões" },
        startOptions: [
          { id: "m1", title: "Começo" },
          { id: "m2", title: "Decisões" },
        ],
      },
      {
        pathId: "p2",
        title: "Git",
        level: "BEGINNER",
        masteredModules: 0,
        totalModules: 2,
        suggestedModule: { id: "m9", title: "Primeiro commit" },
        startOptions: [{ id: "m9", title: "Primeiro commit" }],
      },
    ],
    suggestedJourney: {
      id: "j1",
      slug: "do-zero",
      title: "Do zero",
      description: "",
      pathCount: 2,
      estimatedMinutes: 90,
    } as NonNullable<AssessmentState["result"]>["suggestedJourney"],
    finishedAt: "2026-12-29T12:00:00Z",
    acceptedAt: null,
    retryAvailableAt: "2999-01-05T12:00:00Z",
  },
};

test("faz o nivelamento, antecipa o começo e confirma", async () => {
  let latest: AssessmentState | null = null;
  const sent: unknown[] = [];
  const step = (next: AssessmentState) => (body: unknown) => {
    sent.push(body);
    latest = next;
    return Response.json(next);
  };
  handlers["GET /me/level-assessments/latest"] = () => (latest ? Response.json(latest) : problem(404, "NOT_FOUND"));
  handlers["GET /learning-paths"] = () =>
    Response.json({
      items: [PATH.path, { ...PATH.path, id: "p2", slug: "git", title: "Git" }, { ...PATH.path, id: "p3", lessonCount: 0 }],
      page: 0,
      size: 100,
      totalItems: 3,
      totalPages: 1,
    });
  handlers["POST /me/level-assessments"] = step(ASSESSMENT);
  open("/nivelamento");

  fireEvent.click(await screen.findByRole("checkbox", { name: "Lógica" }));
  press("Começar o nivelamento");
  await screen.findByRole("heading", { name: "Questão 1" });
  expect(sent.pop()).toEqual({
    paths: [
      { pathId: "p1", hasExperience: true },
      { pathId: "p2", hasExperience: false },
    ],
  });

  press("Responder");
  expect(screen.getByRole("alert")).toHaveTextContent("Escolha uma alternativa.");
  handlers["POST /level-assessments/as1/answers"] = step({ ...ASSESSMENT, answered: 1, nextQuestion: question("q2", 2) });
  choose("Um");
  press("Responder");
  await screen.findByRole("heading", { name: "Questão 2" });
  expect(sent.pop()).toEqual({ questionId: "q1", answer: { optionIds: ["a"] } });

  handlers["POST /level-assessments/as1/answers"] = step(RESULT);
  press("Não sei");
  const level = await screen.findByRole("heading", { name: "Seu nível geral: Básico" });
  expect(level).toHaveFocus();
  expect(sent.pop()).toEqual({ questionId: "q2", answer: null });
  expect(screen.getByText("Básico · 1 de 3 módulos dominados")).toBeVisible();

  handlers["POST /level-assessments/as1/acceptance"] = (body) => {
    sent.push(body);
    latest = { ...RESULT, result: { ...RESULT.result!, acceptedAt: "2026-12-29T13:00:00Z" } };
    return Response.json({ skippedLessons: 0, nextLesson: null });
  };
  fireEvent.change(screen.getByLabelText("Onde começar em Lógica"), { target: { value: "m1" } });
  press("Começar daqui");
  expect(await screen.findByRole("link", { name: "Ir para o início" })).toHaveAttribute("href", "/inicio");
  expect(sent.pop()).toEqual({ startPoints: [{ pathId: "p1", moduleId: "m1" }], journeyId: "j1" });
});

test("se outro aparelho seguiu adiante, o nivelamento mostra a pergunta atual", async () => {
  let latest = ASSESSMENT;
  handlers["GET /me/level-assessments/latest"] = () => Response.json(latest);
  handlers["POST /level-assessments/as1/answers"] = () => problem(409, "NOT_CURRENT_QUESTION");
  open("/nivelamento");
  await screen.findByRole("heading", { name: "Questão 1" });
  latest = { ...ASSESSMENT, answered: 1, nextQuestion: question("q2", 2) };
  press("Não sei");
  expect(await screen.findByRole("heading", { name: "Questão 2" })).toBeVisible();
});

const TEST: PlacementTest = {
  id: "t1",
  moduleId: "m1",
  moduleTitle: "Começo",
  pathSlug: "logica",
  questions: [question("q1", 1), question("q2", 2)],
  passingScore: 80,
  startedAt: "2026-12-29T12:00:00Z",
};

test("o teste do módulo avisa das questões em branco e mostra o que estudar", async () => {
  handlers["POST /modules/m1/placement-tests"] = () => Response.json(TEST);
  const sent: unknown[] = [];
  handlers["POST /placement-tests/t1/submission"] = (body) => {
    sent.push(body);
    return Response.json({
      score: 50,
      passed: false,
      skippedLessons: 0,
      lessonsToStudy: [lesson("l1", "Variáveis", "AVAILABLE"), lesson("l2", "Contas", "LOCKED")],
      retryAvailableAt: "2026-12-30T03:00:00Z",
      nextLesson: null,
    });
  };
  open("/modulos/m1/teste");
  const [first] = await screen.findAllByRole("radio", { name: "Um" });
  fireEvent.click(first!);
  press("Entregar o teste");
  expect(screen.getByRole("alert")).toHaveTextContent("1 questão está sem resposta e conta como erro.");
  expect(sent).toHaveLength(0);
  press("Entregar o teste");
  expect(await screen.findByRole("heading", { name: "Ainda não foi desta vez." })).toHaveFocus();
  expect(sent).toEqual([
    {
      answers: [
        { questionId: "q1", answer: { optionIds: ["a"] } },
        { questionId: "q2", answer: null },
      ],
    },
  ]);
  expect(screen.getByRole("link", { name: "Variáveis" })).toHaveAttribute("href", "/licoes/l1");
  expect(screen.queryByRole("link", { name: "Contas" })).not.toBeInTheDocument();
});

test("passar no teste dispensa o módulo e leva à próxima lição", async () => {
  handlers["POST /modules/m1/placement-tests"] = () => Response.json({ ...TEST, questions: [question("q1", 1)] });
  handlers["POST /placement-tests/t1/submission"] = () =>
    Response.json({
      score: 100,
      passed: true,
      skippedLessons: 3,
      lessonsToStudy: [],
      retryAvailableAt: null,
      nextLesson: lesson("l5", "Decisões", "AVAILABLE"),
    });
  open("/modulos/m1/teste");
  fireEvent.click(await screen.findByRole("radio", { name: "Um" }));
  press("Entregar o teste");
  expect(await screen.findByRole("heading", { name: "Módulo dispensado!" })).toBeVisible();
  expect(screen.getByText(/3 lições ficaram dispensadas, sem XP/)).toBeVisible();
  expect(screen.getByRole("link", { name: "Começar a lição" })).toHaveAttribute("href", "/licoes/l5");
});

test("teste já feito hoje explica quando volta", async () => {
  handlers["POST /modules/m1/placement-tests"] = () =>
    problem(409, "PLACEMENT_COOLDOWN", "Você já fez este teste hoje. Tente de novo amanhã.");
  open("/modulos/m1/teste");
  expect(await screen.findByText("Você já fez este teste hoje. Tente de novo amanhã.")).toBeVisible();
});
