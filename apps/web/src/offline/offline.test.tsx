import { QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { ApiError } from "../api.ts";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";
import type { AttemptRequest, AttemptResult, LessonSession, StudentQuestion } from "../study/study.ts";
import { sendPending } from "./pending.ts";
import { findLesson, type SavedLesson, savedLessons, saveLesson } from "./store.ts";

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
const question = (id: string, position: number, changes: Partial<StudentQuestion> = {}): StudentQuestion => ({
  id,
  position,
  type: "SINGLE_CHOICE",
  prompt: `Pergunta ${position}`,
  body: {
    options: [
      { id: "a", content: "Um" },
      { id: "b", content: "Dois" },
    ],
  },
  hasHint: false,
  resolved: false,
  attempts: 0,
  lastAttempt: null,
  ...changes,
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
  content: [
    { type: "TEXT", markdown: "Uma caixa com nome." },
    { type: "IMAGE", assetId: "i1", url: "/api/v1/content-assets/i1", altText: "Uma caixa" },
  ],
  references: [],
  questions: [question("q1", 1), question("q2", 2)],
  startedAt: "2026-12-29T12:00:00Z",
  completedAt: null,
};
const result = (correct: boolean): AttemptResult => ({
  correct,
  attemptNumber: 1,
  feedback: null,
  hint: null,
  explanation: correct ? "Porque sim." : null,
  solution: correct ? { optionIds: ["a"] } : null,
  remainingQuestions: 1,
});
const answered = (id: string, position: number, correct: boolean) =>
  question(id, position, {
    resolved: correct,
    attempts: 1,
    lastAttempt: { answer: { optionIds: [correct ? "a" : "b"] }, result: result(correct) },
  });
const attempt = (questionId: string): AttemptRequest => ({
  questionId,
  clientAttemptId: `c-${questionId}`,
  answer: { optionIds: ["a"] },
});
const saved = (changes: Partial<SavedLesson> = {}): SavedLesson => ({
  lessonId: "l1",
  userId: "u1",
  session: SESSION,
  images: { "/api/v1/content-assets/i1": "data:image/png;base64,AAAA" },
  pending: [],
  ...changes,
});

type Handler = (body: unknown) => Response;
let handlers: Record<string, Handler>;
let connected: boolean;

const problem = (status: number, code: string) =>
  Response.json({ title: "Erro", status, code, detail: "Erro" }, { status });

function connect(online: boolean) {
  connected = online;
  window.dispatchEvent(new Event(online ? "online" : "offline"));
}

function open(path: string) {
  render(
    <QueryClientProvider client={createQueryClient()}>
      <RouterProvider router={createMemoryRouter(routes, { initialEntries: [path] })} />
    </QueryClientProvider>,
  );
}

const press = (name: string) => fireEvent.click(screen.getByRole("button", { name }));
const choose = (name: string) => fireEvent.click(screen.getByRole("radio", { name }));

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=abc";
  connected = true;
  vi.spyOn(navigator, "onLine", "get").mockImplementation(() => connected);
  handlers = {
    "GET /me": () => Response.json(USER),
    "GET /me/gamification": () => problem(500, "INTERNAL_ERROR"),
    "POST /lessons/l1/sessions": () => Response.json(SESSION),
    "GET /content-assets/i1": () => new Response("imagem", { headers: { "Content-Type": "image/png" } }),
    "POST /auth/logout": () => new Response(null, { status: 204 }),
  };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      if (!connected) throw new TypeError("Failed to fetch");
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
  vi.restoreAllMocks();
});

test("baixa, responde sem internet e recebe a correção quando a conexão volta", async () => {
  open("/licoes/l1");
  fireEvent.click(await screen.findByRole("button", { name: "Baixar para estudar sem internet" }));
  expect(await screen.findByText(/Lição baixada/)).toBeVisible();
  expect((await findLesson("l1"))?.images["/api/v1/content-assets/i1"]).toMatch(/^data:image\/png;base64,/);

  act(() => connect(false));
  expect(screen.getByText(/Você está sem internet/)).toBeVisible();
  press("Ir para as questões");
  choose("Um");
  press("Responder");
  expect(await screen.findByText("Resposta guardada")).toBeVisible();
  expect(screen.getByRole("radio", { name: "Um" })).toBeDisabled();
  press("Continuar");
  expect(await screen.findByRole("heading", { name: "Questão 2" })).toBeVisible();
  choose("Dois");
  press("Responder");
  await screen.findByText("Resposta guardada");
  press("Continuar");
  expect(await screen.findByRole("heading", { name: "Você respondeu tudo!" })).toBeVisible();
  expect(screen.getByText(/2 respostas estão guardadas neste aparelho/)).toBeVisible();

  const sent: AttemptRequest[] = [];
  const corrected = { ...SESSION, questions: [answered("q1", 1, true), answered("q2", 2, false)] };
  handlers["POST /lesson-sessions/s1/attempts"] = (body) => {
    sent.push(body as AttemptRequest);
    return Response.json(result(sent.length === 1));
  };
  handlers["GET /lesson-sessions/s1"] = () => Response.json(corrected);
  handlers["POST /lessons/l1/sessions"] = () => Response.json(corrected);
  act(() => connect(true));
  expect(await screen.findByRole("heading", { name: "Suas respostas foram corrigidas" })).toBeVisible();
  expect(screen.getByText(/Você acertou 1 de 2/)).toBeVisible();
  expect(sent.map(({ questionId }) => questionId)).toEqual(["q1", "q2"]);
  expect((await findLesson("l1"))?.pending).toEqual([]);

  press("Tentar a que falta");
  expect(await screen.findByRole("heading", { name: "Questão 2" })).toBeVisible();
  expect(screen.getByText("Ainda não. Tente de novo.")).toBeVisible();
});

test("aberto sem internet, mostra as lições baixadas e as imagens guardadas", async () => {
  await saveLesson(saved());
  connected = false;
  open("/inicio");
  fireEvent.click(await screen.findByRole("link", { name: "Variáveis" }));
  expect(await screen.findByRole("heading", { level: 1, name: "Variáveis" })).toBeVisible();
  expect(screen.getByRole("img", { name: "Uma caixa" })).toHaveAttribute("src", "data:image/png;base64,AAAA");

  // A volta da conexão não tira a pessoa de onde ela está nem apaga o que ela marcou.
  press("Ir para as questões");
  choose("Um");
  act(() => connect(true));
  await waitFor(() => expect(screen.queryByText(/Você está sem internet/)).not.toBeInTheDocument());
  await waitFor(() => expect(fetch).toHaveBeenCalledWith(expect.objectContaining({ url: expect.stringMatching(/sessions$/) as string })));
  expect(screen.getByRole("radio", { name: "Um" })).toBeChecked();
});

test("lição que não foi baixada mantém a resposta na tela e avisa", async () => {
  open("/licoes/l1");
  fireEvent.click(await screen.findByRole("button", { name: "Ir para as questões" }));
  act(() => connect(false));
  choose("Um");
  press("Responder");
  expect(await screen.findByRole("alert")).toHaveTextContent("Verifique sua internet");
  expect(screen.getByRole("radio", { name: "Um" })).toBeChecked();
  expect(await savedLessons()).toEqual([]);
});

test("a solução e a explicação nunca ficam no aparelho", async () => {
  await saveLesson(saved({ session: { ...SESSION, questions: [answered("q1", 1, true)] } }));
  const { lastAttempt, resolved } = (await findLesson("l1"))!.session.questions[0]!;
  expect(resolved).toBe(true);
  expect(lastAttempt?.result).toMatchObject({ correct: true, solution: null, explanation: null });
});

test("sair da conta envia o que falta e apaga as lições", async () => {
  await saveLesson(saved({ pending: [attempt("q1")] }));
  let sent = 0;
  handlers["POST /lesson-sessions/s1/attempts"] = () => {
    sent++;
    return Response.json(result(true));
  };
  handlers["GET /lesson-sessions/s1"] = () => Response.json(SESSION);
  handlers["GET /me/dashboard"] = () => problem(500, "INTERNAL_ERROR");
  open("/inicio");
  fireEvent.click(await screen.findByRole("button", { name: "Sair" }));
  await waitFor(async () => expect(await savedLessons()).toEqual([]));
  expect(sent).toBe(1);
});

test("descarta o que a API recusa de vez e segue com as outras respostas", async () => {
  await saveLesson(saved({ pending: [attempt("q1"), attempt("q2")] }));
  const replies = [problem(409, "QUESTION_ALREADY_RESOLVED"), Response.json(result(true))];
  handlers["POST /lesson-sessions/s1/attempts"] = () => replies.shift()!;
  handlers["GET /lesson-sessions/s1"] = () => Response.json({ ...SESSION, objective: "Atualizado" });
  expect(await sendPending("u1")).toEqual(["l1"]);
  expect(replies).toEqual([]);
  expect(await findLesson("l1")).toMatchObject({ pending: [], session: { objective: "Atualizado" } });
});

test("com o login vencido ou a API fora do ar, a fila continua inteira", async () => {
  const pending = [attempt("q1"), attempt("q2")];
  await saveLesson(saved({ pending }));
  handlers["POST /lesson-sessions/s1/attempts"] = () => problem(401, "UNAUTHENTICATED");
  await expect(sendPending("u1")).rejects.toBeInstanceOf(ApiError);
  // Cai entre o envio e a leitura do estado oficial: a fila fica para reenviar com os mesmos códigos.
  handlers["POST /lesson-sessions/s1/attempts"] = () => Response.json(result(true));
  handlers["GET /lesson-sessions/s1"] = () => new Response(null, { status: 502 });
  await expect(sendPending("u1")).rejects.toBeInstanceOf(ApiError);
  expect((await findLesson("l1"))?.pending).toEqual(pending);
});

test("outra pessoa que entra no aparelho não vê nem envia as lições da anterior", async () => {
  await saveLesson(saved({ userId: "outra", pending: [attempt("q1")] }));
  open("/baixadas");
  expect(await screen.findByText(/Nenhuma lição baixada/)).toBeVisible();
  expect(await savedLessons()).toEqual([]);
});
