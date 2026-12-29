import { QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import { createMemoryRouter, RouterProvider } from "react-router";
import { afterEach, beforeEach, expect, test, vi } from "vitest";
import { createQueryClient } from "../query-client.ts";
import { routes } from "../routes.tsx";

const EDITOR = {
  id: "7b0c1a52-5c0c-4a39-9f0e-0f3c0a5b7f11",
  name: "Bia Lima",
  email: "bia@exemplo.com",
  roles: ["STUDENT", "CONTENT_EDITOR"],
  hasPassword: true,
  googleLinked: false,
  profile: null,
  pendingConsents: [],
};
const AREA = { id: "area1", slug: "programacao", title: "Programação", description: "", status: "PUBLISHED" };
const unit = (id: string, title: string) => ({ id, title, lessons: [] });
const PATH = {
  id: "p1",
  areaId: "area1",
  slug: "logica",
  title: "Lógica",
  description: "",
  difficulty: "BEGINNER",
  status: "DRAFT",
  prerequisitePathIds: [],
  modules: [
    { id: "m1", title: "Começo", units: [unit("u1", "Variáveis"), unit("u2", "Contas")] },
    { id: "m2", title: "Decisões", units: [] },
  ],
};
const SUMMARY = {
  id: "p1",
  slug: "logica",
  title: "Lógica",
  description: "",
  areaId: "area1",
  difficulty: "BEGINNER",
  estimatedMinutes: 0,
  lessonCount: 0,
  enrollment: null,
};

type Handler = (body: unknown, url: URL) => Response | Promise<Response>;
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
const moduleUnits = (title: string) =>
  within(screen.getByRole("listitem", { name: title }))
    .queryAllByRole("listitem")
    .map((item) => item.getAttribute("aria-label"));

beforeEach(() => {
  document.cookie = "XSRF-TOKEN=abc";
  handlers = {
    "GET /me": () => Response.json(EDITOR),
    "GET /admin/areas": () => Response.json([AREA]),
    "GET /admin/learning-paths": () => Response.json([PATH]),
    "GET /admin/learning-paths/p1": () => Response.json(PATH),
    "GET /learning-areas": () => Response.json([AREA]),
    "GET /journeys": () => Response.json([]),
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

test("mover muda a tela na hora, mantém o foco e envia cada ordem em fila", async () => {
  let saved = PATH;
  handlers["GET /admin/learning-paths/p1"] = () => Response.json(saved);
  const releases: (() => void)[] = [];
  const sent: string[] = [];
  handlers["PUT /admin/learning-paths/p1/structure"] = async (body) => {
    const { modules } = body as { modules: { id: string; units: { id: string }[] }[] };
    sent.push(modules.map((module) => `${module.id}:${module.units.map((item) => item.id).join(",")}`).join(" "));
    await new Promise<void>((resolve) => releases.push(resolve));
    const all = PATH.modules.flatMap((module) => module.units);
    saved = {
      ...PATH,
      modules: modules.map((module) => ({
        ...PATH.modules.find((item) => item.id === module.id)!,
        units: module.units.map((item) => all.find((other) => other.id === item.id)!),
      })),
    };
    return Response.json(saved);
  };
  open("/painel/trilhas/p1");
  await screen.findByRole("heading", { name: "Módulos, unidades e lições" });
  expect(screen.getByRole("button", { name: "Mover Variáveis para cima" })).toHaveAttribute("aria-disabled", "true");

  press("Mover Variáveis para baixo");
  await waitFor(() => expect(moduleUnits("Começo")).toEqual(["Contas", "Variáveis"]));
  press("Mover Variáveis para baixo");
  await waitFor(() => expect(moduleUnits("Decisões")).toEqual(["Variáveis"]));
  expect(screen.getByRole("button", { name: "Mover Variáveis para baixo" })).toHaveFocus();
  expect(screen.getByText("Variáveis agora é a unidade 1 de Decisões.")).toBeInTheDocument();

  await waitFor(() => expect(sent).toEqual(["m1:u2,u1 m2:"]));
  releases[0]!();
  await waitFor(() => expect(sent).toEqual(["m1:u2,u1 m2:", "m1:u2 m2:u1"]));
  expect(moduleUnits("Decisões")).toEqual(["Variáveis"]);
  releases[1]!();
  await waitFor(() => expect(moduleUnits("Decisões")).toEqual(["Variáveis"]));
});

test("ordem recusada volta ao que está salvo e explica", async () => {
  handlers["PUT /admin/learning-paths/p1/structure"] = () =>
    problem(409, "STRUCTURE_MISMATCH", { detail: "A trilha mudou." });
  open("/painel/trilhas/p1");
  await screen.findByRole("heading", { name: "Módulos, unidades e lições" });
  press("Mover Variáveis para baixo");

  expect(await screen.findByRole("alert")).toHaveTextContent("A trilha mudou.");
  await waitFor(() => expect(moduleUnits("Começo")).toEqual(["Variáveis", "Contas"]));
});

test("só item vazio pode ser apagado, e renomear devolve o foco", async () => {
  handlers["PATCH /admin/units/u1"] = () => new Response(null, { status: 204 });
  open("/painel/trilhas/p1");
  await screen.findByRole("heading", { name: "Módulos, unidades e lições" });
  expect(screen.queryByRole("button", { name: "Apagar Começo" })).toBeNull();
  expect(screen.getByRole("button", { name: "Apagar Decisões" })).toBeVisible();

  press("Renomear Variáveis");
  expect(screen.getByLabelText("Novo nome da unidade")).toHaveFocus();
  press("Salvar nome");
  await waitFor(() => expect(screen.getByRole("button", { name: "Renomear Variáveis" })).toHaveFocus());
});

test("editor não publica", async () => {
  open("/painel/trilhas/p1");
  await screen.findByText("Só um administrador pode publicar a trilha.");
  expect(screen.queryByRole("button", { name: "Publicar" })).toBeNull();
});

test("revisor vê a trilha sem botões de mudança", async () => {
  handlers["GET /me"] = () => Response.json({ ...EDITOR, roles: ["STUDENT", "CONTENT_REVIEWER"] });
  open("/painel/trilhas/p1");
  await screen.findByRole("heading", { name: "Módulos, unidades e lições" });
  for (const name of [/Mover/, /Renomear/, /Apagar/, /Criar/, /Salvar/, /Nova lição/]) {
    expect(screen.queryByRole("button", { name })).toBeNull();
  }
});

test("o endereço acompanha o título até a pessoa mexer nele", async () => {
  const save = vi.fn<Handler>(() => problem(409, "SLUG_TAKEN", { detail: "Este endereço já está em uso." }));
  handlers["POST /admin/areas"] = save;
  open("/painel/areas/nova");
  const title = await screen.findByLabelText("Título");
  const slug = screen.getByLabelText("Endereço");
  fireEvent.change(title, { target: { value: "Programação" } });
  expect(slug).toHaveValue("programacao");
  fireEvent.change(slug, { target: { value: "prog" } });
  fireEvent.change(title, { target: { value: "Programação básica" } });
  expect(slug).toHaveValue("prog");

  press("Salvar área");
  expect(await screen.findByRole("alert")).toHaveTextContent("Este endereço já está em uso.");
  expect(save.mock.calls[0]![0]).toEqual({
    title: "Programação básica",
    slug: "prog",
    description: "",
    status: "DRAFT",
  });
});

test("a jornada guarda as trilhas na ordem escolhida", async () => {
  handlers["GET /admin/learning-paths"] = () =>
    Response.json([PATH, { ...PATH, id: "p2", slug: "git", title: "Git", status: "PUBLISHED" }]);
  handlers["GET /admin/journeys"] = () => Response.json([]);
  const save = vi.fn<Handler>((body) => Response.json({ id: "j1", ...(body as object) }, { status: 201 }));
  handlers["POST /admin/journeys"] = save;
  const router = open("/painel/jornadas/nova");
  fireEvent.change(await screen.findByLabelText("Título"), { target: { value: "Do zero" } });
  fireEvent.change(screen.getByLabelText("Acrescentar trilha"), { target: { value: "p1" } });
  fireEvent.change(screen.getByLabelText("Acrescentar trilha"), { target: { value: "p2" } });
  press("Mover Git para cima");
  press("Salvar jornada");

  await waitFor(() => expect(router.state.location.pathname).toBe("/painel/jornadas"));
  expect(save.mock.calls[0]![0]).toMatchObject({ slug: "do-zero", pathIds: ["p2", "p1"] });
});

test("o catálogo é público e põe os filtros no endereço", async () => {
  handlers["GET /me"] = () => problem(401, "UNAUTHENTICATED");
  const list = vi.fn<Handler>((_, url) =>
    Response.json(
      url.searchParams.get("q") === "xyz"
        ? { items: [], page: { page: 0, size: 20, totalItems: 0, totalPages: 0 } }
        : { items: [SUMMARY], page: { page: 0, size: 20, totalItems: 1, totalPages: 1 } },
    ),
  );
  handlers["GET /learning-paths"] = list;
  const router = open("/trilhas?area=programacao&nivel=BEGINNER");

  expect(await screen.findByRole("link", { name: /Lógica/ })).toHaveAttribute("href", "/trilhas/logica");
  expect(screen.getByText(/Lições em breve/)).toBeVisible();
  await waitFor(() => {
    const query = list.mock.calls.at(-1)![1].searchParams;
    expect(query.get("areaId")).toBe("area1");
    expect(query.get("difficulty")).toBe("BEGINNER");
  });
  expect(await screen.findByRole("link", { name: "Entrar" })).toBeVisible();

  fireEvent.change(screen.getByLabelText("Buscar"), { target: { value: "xyz" } });
  press("Buscar");
  expect(await screen.findByText("Nenhuma trilha combina com esses filtros.")).toBeVisible();
  expect(router.state.location.search).toBe("?busca=xyz&area=programacao&nivel=BEGINNER");
});

test("trilha que não existe ou não foi publicada mostra página não encontrada", async () => {
  handlers["GET /learning-paths/rascunho"] = () => problem(404, "NOT_FOUND");
  open("/trilhas/rascunho");
  expect(await screen.findByRole("heading", { name: "Página não encontrada" })).toBeVisible();
});
