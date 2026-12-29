import { QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";
import { SESSION_KEY } from "../session/session.ts";

const STUDENT = {
  id: "7b0c1a52-5c0c-4a39-9f0e-0f3c0a5b7f11",
  name: "Ana Souza",
  email: "ana@exemplo.com",
  roles: ["STUDENT"],
  hasPassword: true,
  googleLinked: false,
  profile: null,
  pendingConsents: [],
};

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
  handlers = { "GET /me": () => problem(401, "UNAUTHENTICATED") };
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
  handlers["POST /auth/login"] = () => Response.json({ ...STUDENT, roles: ["STUDENT", "ADMIN"] });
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
