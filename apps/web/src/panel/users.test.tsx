import { QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";

const ADMIN = {
  id: "admin1",
  name: "Bia Lima",
  email: "bia@exemplo.com",
  roles: ["STUDENT", "ADMIN"],
  hasPassword: true,
  googleLinked: false,
  profile: null,
  pendingConsents: [],
};
const ANA = {
  id: "ana1",
  name: "Ana Souza",
  email: "ana@exemplo.com",
  status: "ACTIVE",
  roles: ["STUDENT"],
  createdAt: "2026-12-01T12:00:00Z",
};
const page = (items: object[]) => ({
  items,
  page: { page: 0, size: 20, totalItems: items.length, totalPages: items.length ? 1 : 0 },
});

type Handler = (body: unknown, url: URL) => Response;
let handlers: Record<string, Handler>;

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

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=abc";
  handlers = {
    "GET /me": () => Response.json(ADMIN),
    "GET /admin/users/ana1": () => Response.json(ANA),
  };
  vi.stubGlobal(
    "fetch",
    vi.fn(async (request: Request) => {
      const url = new URL(request.url);
      const key = `${request.method} ${url.pathname.replace("/api/v1", "")}`;
      const handler = handlers[key];
      if (!handler) throw new Error(`Sem resposta para ${key}`);
      return handler(request.method === "GET" ? null : await request.json().catch(() => null), url);
    }),
  );
});

afterEach(() => vi.unstubAllGlobals());

test("editor não vê usuários nem auditoria", async () => {
  handlers["GET /me"] = () => Response.json({ ...ADMIN, roles: ["STUDENT", "CONTENT_EDITOR"] });
  handlers["GET /admin/areas"] = () => Response.json([]);
  open("/painel/usuarios");
  expect(await screen.findByRole("heading", { name: "Você não tem acesso a esta página" })).toBeVisible();

  open("/painel/areas");
  expect(await screen.findByRole("link", { name: "Áreas" })).toBeVisible();
  expect(screen.queryByRole("link", { name: "Usuários" })).toBeNull();
});

test("a busca fica no endereço e a lista diz o papel e a situação", async () => {
  handlers["GET /admin/users"] = (_, url) =>
    Response.json(page(url.searchParams.get("q") === "ana" ? [{ ...ANA, status: "BLOCKED" }] : []));
  const router = open("/painel/usuarios");
  fireEvent.change(await screen.findByLabelText("Nome ou e-mail"), { target: { value: " ana " } });
  press("Buscar");
  expect(await screen.findByText("ana@exemplo.com · Aluno · Bloqueada")).toBeVisible();
  expect(router.state.location.search).toBe("?busca=ana");
});

test("muda os papéis e bloqueia com motivo", async () => {
  const roles = vi.fn<Handler>((body) =>
    Response.json({ ...ANA, roles: ["STUDENT", ...(body as { roles: string[] }).roles] }),
  );
  const block = vi.fn<Handler>(() => Response.json({ ...ANA, status: "BLOCKED" }));
  handlers["PUT /admin/users/ana1/roles"] = roles;
  handlers["PUT /admin/users/ana1/block"] = block;
  open("/painel/usuarios/ana1");
  fireEvent.click(await screen.findByRole("checkbox", { name: "Revisor" }));
  press("Salvar papéis");
  expect(await screen.findByText("Papéis salvos.")).toBeVisible();
  expect(roles.mock.calls[0]![0]).toEqual({ roles: ["CONTENT_REVIEWER"] });

  fireEvent.change(screen.getByLabelText("Motivo"), { target: { value: "Spam" } });
  press("Bloquear conta");
  expect(await screen.findByRole("button", { name: "Desbloquear conta" })).toBeVisible();
  expect(block.mock.calls[0]![0]).toEqual({ blocked: true, reason: "Spam" });
});

test("na própria conta não aparece o bloqueio, e o último administrador recebe a explicação", async () => {
  handlers["GET /admin/users/admin1"] = () => Response.json({ ...ANA, ...ADMIN });
  handlers["PUT /admin/users/admin1/roles"] = () =>
    Response.json({ status: 422, code: "LAST_ADMIN", detail: "Esta é a única conta." }, { status: 422 });
  open("/painel/usuarios/admin1");
  fireEvent.click(await screen.findByRole("checkbox", { name: "Administrador" }));
  expect(screen.queryByRole("button", { name: "Bloquear conta" })).toBeNull();
  press("Salvar papéis");
  expect(await screen.findByRole("alert")).toHaveTextContent("Esta é a única conta.");
});

test("a auditoria conta em português o que mudou", async () => {
  const entry = {
    actorId: "admin1",
    actorName: "Bia Lima",
    targetType: "USER",
    targetId: "ana1",
    createdAt: ANA.createdAt,
  };
  const list = vi.fn<Handler>(() =>
    Response.json(
      page([
        {
          ...entry,
          id: "1",
          action: "USER_ROLES_CHANGED",
          targetName: "Ana Souza",
          metadata: { before: ["STUDENT"], after: ["STUDENT", "CONTENT_EDITOR", "CONTENT_REVIEWER"] },
        },
        { ...entry, id: "2", action: "USER_BLOCKED", targetName: "Ana Souza", metadata: { reason: "Spam" } },
      ]),
    ),
  );
  handlers["GET /admin/audit-logs"] = list;
  open("/painel/auditoria?conta=ana1");
  expect(await screen.findByText("De Aluno para Editor e Revisor")).toBeVisible();
  expect(screen.getByText("Motivo: Spam")).toBeVisible();
  expect(within(screen.getByRole("list", { name: "Registros" })).getAllByRole("listitem")[0]).toHaveTextContent(
    "Bia Lima mudou os papéis de Ana Souza",
  );
  await waitFor(() => expect(list.mock.calls[0]![1].searchParams.get("targetId")).toBe("ana1"));
});
