import { QueryClientProvider } from "@tanstack/react-query";
import { cleanup, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { CURRENT_CONSENTS } from "../legal/versions.ts";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";
import { SESSION_KEY } from "../session/session.ts";

const PROFILE = {
  universityCourse: null,
  startingPoint: "FROM_SCRATCH",
  experienceLevel: "BEGINNER",
  goals: ["faculdade"],
  priorKnowledge: [],
  timezone: "America/Manaus",
  dailyGoalMinutes: 25,
};

const STUDENT = {
  id: "7b0c1a52-5c0c-4a39-9f0e-0f3c0a5b7f11",
  name: "Ana Souza",
  email: "ana@exemplo.com",
  roles: ["STUDENT"],
  hasPassword: true,
  googleLinked: false,
  profile: PROFILE,
  pendingConsents: [],
};

const STATS = {
  totalXp: 0,
  level: 1,
  levelTitle: "Iniciante",
  xpForCurrentLevel: 0,
  xpForNextLevel: 50,
  currentStreak: 0,
  longestStreak: 0,
  studiedToday: false,
};
const GIT = { id: "p1", slug: "git", title: "Git e GitHub", description: "", lessonCount: 3, enrollment: null };

type Handler = (body: unknown) => Response;
let handlers: Record<string, Handler>;

function problem(status: number, code: string, extra: object = {}, headers: Record<string, string> = {}) {
  return Response.json({ title: "Erro", status, code, ...extra }, { status, headers });
}

function open(path: string) {
  const client = createQueryClient();
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { client, router };
}

function type(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

function press(name: string) {
  fireEvent.click(screen.getByRole("button", { name }));
}

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=abc";
  handlers = {
    "GET /me": () => problem(401, "UNAUTHENTICATED"),
    "GET /auth/providers": () => Response.json({ google: false }),
    "GET /me/dashboard": () =>
      Response.json({ stats: STATS, journey: null, enrollments: [], missions: [], reviewsDue: 0 }),
    "GET /me/gamification": () => Response.json(STATS),
    "GET /me/level-assessments/latest": () => problem(404, "NOT_FOUND"),
    "GET /journeys": () => Response.json([]),
    "GET /learning-paths": () =>
      Response.json({ items: [GIT], page: 0, size: 100, totalItems: 1, totalPages: 1 }),
  };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const key = `${request.method} ${new URL(request.url).pathname.replace("/api/v1", "")}`;
      const handler = handlers[key];
      if (!handler) throw new Error(`Sem resposta para ${key}`);
      return handler(request.method === "GET" ? null : await request.json().catch(() => null));
    }),
  );
});

afterEach(() => vi.unstubAllGlobals());

test("o cadastro mostra cada erro no campo e leva o foco ao primeiro", async () => {
  handlers["POST /auth/register"] = () =>
    problem(400, "VALIDATION_FAILED", {
      errors: [
        { field: "password", message: "Senha curta." },
        { field: "email", message: "E-mail inválido." },
      ],
    });
  open("/cadastro");
  press("Criar conta");

  expect(await screen.findByText("Senha curta.")).toBeVisible();
  expect(screen.getByLabelText("E-mail")).toHaveAccessibleDescription("E-mail inválido.");
  expect(screen.getByLabelText("E-mail")).toHaveFocus();
});

test("o cadastro só envia o aceite marcado e depois manda conferir o e-mail", async () => {
  const register = vi.fn<Handler>(() => new Response(null, { status: 202 }));
  handlers["POST /auth/register"] = register;
  open("/cadastro");
  type("Nome", "Ana Souza");
  type("E-mail", "ana@exemplo.com");
  type("Senha", "uma senha comprida");
  press("Criar conta");
  await screen.findByRole("heading", { name: "Confira seu e-mail" });

  expect(register.mock.calls[0]![0]).toMatchObject({ name: "Ana Souza", consents: [] });
  expect(screen.getByText("ana@exemplo.com")).toBeVisible();
});

test("um link vencido oferece outro", async () => {
  handlers["POST /auth/verify-email"] = () => problem(410, "TOKEN_INVALID");
  handlers["POST /auth/verification-emails"] = () => new Response(null, { status: 202 });
  open("/confirmar-email#token-velho");
  press("Confirmar meu e-mail");

  await screen.findByRole("heading", { name: "Este link não vale mais" });
  type("E-mail", "ana@exemplo.com");
  press("Enviar outro link");
  expect(await screen.findByRole("status")).toHaveTextContent("o novo link chega");
});

test("o login leva para a página que a pessoa tentou abrir", async () => {
  // Como na API de verdade: depois do login, /me também passa a responder com a conta.
  const admin = { ...STUDENT, roles: ["STUDENT", "ADMIN"] };
  handlers["POST /auth/login"] = () => {
    handlers["GET /me"] = () => Response.json(admin);
    return Response.json(admin);
  };
  const { router } = open("/painel");
  await screen.findByRole("heading", { name: "Entrar" });
  expect(screen.queryByText(/sessão terminou/)).toBeNull();
  type("E-mail", "ana@exemplo.com");
  type("Senha", "uma senha comprida");
  press("Entrar");

  expect(await screen.findByRole("heading", { name: "Painel" })).toBeVisible();
  expect(router.state.location.pathname).toBe("/painel");
});

test("o login explica a espera e a conta não confirmada", async () => {
  handlers["POST /auth/login"] = () => problem(429, "TOO_MANY_REQUESTS", {}, { "Retry-After": "120" });
  open("/entrar");
  press("Entrar");
  expect(await screen.findByRole("alert")).toHaveTextContent("Tente de novo em 2 minutos");

  handlers["POST /auth/login"] = () => problem(403, "EMAIL_NOT_VERIFIED", { detail: "Confirme seu e-mail." });
  press("Entrar");
  expect(await screen.findByRole("button", { name: "Enviar outro link" })).toBeVisible();
});

test("aluno não abre o painel", async () => {
  handlers["GET /me"] = () => Response.json(STUDENT);
  open("/painel");

  expect(await screen.findByRole("heading", { name: "Você não tem acesso a esta página" })).toBeVisible();
});

test("sessão vencida avisa e volta para o login", async () => {
  handlers["GET /me"] = () => Response.json(STUDENT);
  const { client } = open("/inicio");
  await screen.findByRole("heading", { name: "Olá, Ana!" });

  handlers["GET /me"] = () => problem(401, "UNAUTHENTICATED");
  await client.invalidateQueries({ queryKey: SESSION_KEY });

  expect(await screen.findByRole("heading", { name: "Entrar" })).toBeVisible();
  expect(screen.getByRole("status")).toHaveTextContent("Sua sessão terminou");
});

test("sair leva ao login sem falar em sessão vencida", async () => {
  handlers["GET /me"] = () => Response.json(STUDENT);
  handlers["POST /auth/logout"] = () => new Response(null, { status: 204 });
  open("/inicio");
  await screen.findByRole("heading", { name: "Olá, Ana!" });
  handlers["GET /me"] = () => problem(401, "UNAUTHENTICATED");
  press("Sair");

  await screen.findByRole("heading", { name: "Entrar" });
  await waitFor(() => expect(screen.queryByText(/sessão terminou/)).toBeNull());
});

test("API fora do ar não desconecta: mostra o erro e deixa tentar de novo", async () => {
  handlers["GET /me"] = () => problem(500, "INTERNAL_ERROR");
  open("/inicio");
  expect(await screen.findByRole("alert")).toHaveTextContent("O DevQuest está com um problema");

  handlers["GET /me"] = () => Response.json(STUDENT);
  press("Tentar de novo");
  expect(await screen.findByRole("heading", { name: "Olá, Ana!" })).toBeVisible();
});

test("o botão do Google só aparece quando a API tem a credencial", async () => {
  handlers["GET /auth/providers"] = () => Response.json({ google: true });
  open("/entrar");

  expect(await screen.findByRole("link", { name: "Continuar com o Google" })).toHaveAttribute(
    "href",
    "/api/v1/auth/google",
  );
});

test("o login explica por que o Google não funcionou, sem repetir o que veio no endereço", async () => {
  open("/entrar?erro=google-cancelado");
  expect(await screen.findByRole("alert")).toHaveTextContent("Você saiu antes de terminar");
  cleanup();

  open("/entrar?erro=google-texto-de-um-estranho");
  expect(await screen.findByRole("alert")).toHaveTextContent("Não deu para entrar com o Google. Tente de novo.");
  cleanup();

  open("/entrar?erro=outra-coisa");
  await screen.findByRole("heading", { name: "Entrar" });
  expect(screen.queryByRole("alert")).toBeNull();
});

test("recuperar a senha não afirma que a conta existe", async () => {
  const request = vi.fn<Handler>(() => new Response(null, { status: 202 }));
  handlers["POST /auth/password-reset-requests"] = request;
  open("/recuperar-senha");
  type("E-mail", "ana@exemplo.com");
  press("Enviar link");

  await screen.findByRole("heading", { name: "Confira seu e-mail" });
  expect(screen.getByText(/Se houver uma conta/)).toBeVisible();
  expect(request.mock.calls[0]![0]).toEqual({ email: "ana@exemplo.com" });
});

test("trocar a senha desconecta este navegador também", async () => {
  handlers["GET /me"] = () => Response.json(STUDENT);
  const reset = vi.fn<Handler>(() => new Response(null, { status: 204 }));
  handlers["POST /auth/password-resets"] = reset;
  const { client } = open("/nova-senha#token-do-email");
  client.setQueryData(SESSION_KEY, { user: STUDENT, expired: false });
  type("Nova senha", "outra senha comprida");
  press("Salvar nova senha");

  await screen.findByRole("heading", { name: "Senha trocada" });
  expect(reset.mock.calls[0]![0]).toEqual({ token: "token-do-email", newPassword: "outra senha comprida" });
  expect(client.getQueryData(SESSION_KEY)).toEqual({ user: null, expired: false });
});

test("link de senha vencido ou incompleto leva a pedir outro", async () => {
  open("/nova-senha");
  expect(screen.getByRole("link", { name: "Pedir outro link" })).toHaveAttribute("href", "/recuperar-senha");
  cleanup();

  handlers["POST /auth/password-resets"] = () => problem(410, "TOKEN_INVALID");
  open("/nova-senha#velho");
  press("Salvar nova senha");
  expect(await screen.findByRole("heading", { name: "Este link não vale mais" })).toBeVisible();
});

test("quem entra pela primeira vez aceita os termos e responde às perguntas antes de estudar", async () => {
  let user = {
    ...STUDENT,
    profile: null as object | null,
    pendingConsents: [
      { document: "TERMS", version: "0.1" },
      { document: "PRIVACY", version: "0.4" },
    ],
  };
  handlers["GET /me"] = () => Response.json(user);
  const accept = vi.fn<Handler>(() => {
    user = { ...user, pendingConsents: [] };
    return new Response(null, { status: 204 });
  });
  const save = vi.fn<Handler>((body) => {
    user = { ...user, profile: body as object };
    return Response.json(body);
  });
  handlers["POST /me/consents"] = accept;
  handlers["PUT /me/profile"] = save;
  open("/inicio");

  await screen.findByRole("heading", { name: "Antes de começar" });
  press("Li e aceito");
  await screen.findByRole("heading", { name: "Boas-vindas, Ana!" });
  expect(accept.mock.calls[0]![0]).toEqual({ consents: CURRENT_CONSENTS });

  expect(screen.queryByText("Quanto você já programa?")).toBeNull();
  fireEvent.click(screen.getByRole("radio", { name: "Descobrir meu nível" }));
  fireEvent.click(screen.getByRole("radio", { name: "Já fiz exercícios simples" }));
  fireEvent.click(screen.getByRole("checkbox", { name: "Git e GitHub" }));
  press("Começar");

  // Quem quer descobrir o nível vai direto ao nivelamento, com o que já estudou marcado.
  expect(await screen.findByRole("button", { name: "Começar o nivelamento" })).toBeVisible();
  expect(screen.getByRole("checkbox", { name: "Git e GitHub" })).toBeChecked();
  expect(save.mock.calls[0]![0]).toEqual({
    universityCourse: null,
    startingPoint: "LEVEL_ASSESSMENT",
    experienceLevel: "BASIC",
    goals: [],
    priorKnowledge: ["git"],
    timezone: Intl.DateTimeFormat().resolvedOptions().timeZone,
    dailyGoalMinutes: 10,
  });
});

test("sem escolher como começar, o erro aparece e recebe o foco", async () => {
  handlers["GET /me"] = () => Response.json({ ...STUDENT, profile: null });
  handlers["PUT /me/profile"] = () =>
    problem(400, "VALIDATION_FAILED", { errors: [{ field: "startingPoint", message: "Escolha uma opção." }] });
  open("/inicio");
  await screen.findByRole("heading", { name: "Boas-vindas, Ana!" });
  press("Começar");

  const group = await screen.findByRole("radiogroup", { name: "Como você quer começar?" });
  await waitFor(() => expect(group).toHaveFocus());
  expect(group).toHaveAccessibleDescription("Escolha uma opção.");
});

test("termos novos bloqueiam até o painel, mas a configuração inicial não", async () => {
  const editor = { ...STUDENT, roles: ["STUDENT", "CONTENT_EDITOR"], profile: null };
  handlers["GET /me"] = () => Response.json(editor);
  open("/painel");
  expect(await screen.findByRole("heading", { name: "Painel" })).toBeVisible();
  cleanup();

  handlers["GET /me"] = () =>
    Response.json({ ...editor, profile: PROFILE, pendingConsents: [{ document: "PRIVACY", version: "0.4" }] });
  open("/painel");
  expect(await screen.findByRole("heading", { name: "Os termos mudaram" })).toBeVisible();
});

test("o perfil mostra o que está salvo, muda o nome e sai de todos os aparelhos", async () => {
  handlers["GET /me"] = () => Response.json(STUDENT);
  handlers["PATCH /me"] = (body) => Response.json({ ...STUDENT, ...(body as object) });
  const logoutAll = vi.fn<Handler>(() => new Response(null, { status: 204 }));
  handlers["POST /auth/logout-all"] = logoutAll;
  open("/perfil");
  await screen.findByRole("heading", { name: "Seu perfil" });

  expect(screen.getByRole("radio", { name: "Do zero" })).toBeChecked();
  expect(screen.getByRole("checkbox", { name: "Ir bem na faculdade" })).toBeChecked();
  expect(screen.getByLabelText("Quanto tempo você quer estudar por dia?")).toHaveValue("25");
  expect(screen.getByLabelText("Fuso horário")).toHaveValue("America/Manaus");

  type("Nome", "Bia Lima");
  press("Salvar nome");
  expect(await screen.findByText("Nome salvo.")).toBeVisible();

  handlers["GET /me"] = () => problem(401, "UNAUTHENTICATED");
  press("Sair de todos os aparelhos");
  await screen.findByRole("heading", { name: "Entrar" });
  expect(logoutAll).toHaveBeenCalledOnce();
});

test("excluir a conta mostra a senha errada no campo e, depois de excluir, não pede login", async () => {
  handlers["GET /me"] = () => Response.json(STUDENT);
  const remove = vi.fn<Handler>(() =>
    problem(422, "WRONG_PASSWORD", { errors: [{ field: "password", message: "Senha incorreta." }] }),
  );
  handlers["DELETE /me"] = remove;
  const { router } = open("/meus-dados");
  const password = await screen.findByLabelText("Senha");
  fireEvent.change(password, { target: { value: "errada" } });
  fireEvent.change(screen.getByLabelText("Digite EXCLUIR para confirmar"), { target: { value: "EXCLUIR " } });
  press("Excluir minha conta para sempre");
  await waitFor(() => expect(password).toHaveFocus());
  expect(password).toHaveAccessibleDescription("Senha incorreta.");
  expect(remove.mock.calls[0]![0]).toEqual({ confirmation: "EXCLUIR", password: "errada" });

  remove.mockImplementation(() => new Response(null, { status: 204 }));
  press("Excluir minha conta para sempre");
  expect(await screen.findByRole("heading", { name: "Conta excluída" })).toBeVisible();
  expect(router.state.location.pathname).toBe("/conta-excluida");
});

test("quem só usa o Google exclui a conta sem senha, mesmo sem aceitar os termos novos", async () => {
  handlers["GET /me"] = () =>
    Response.json({ ...STUDENT, hasPassword: false, pendingConsents: [{ document: "TERMS", version: "0.1" }] });
  open("/inicio");
  fireEvent.click(await screen.findByRole("link", { name: "Baixe seus dados ou exclua sua conta" }));
  expect(await screen.findByRole("heading", { name: "Excluir minha conta" })).toBeVisible();
  expect(screen.queryByLabelText("Senha")).toBeNull();
});
