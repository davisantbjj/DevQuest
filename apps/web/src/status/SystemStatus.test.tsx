import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen } from "@testing-library/react";
import { afterEach, expect, test, vi } from "vitest";
import { SystemStatus } from "./SystemStatus.tsx";

function health(database: "UP" | "DOWN") {
  return Response.json({ status: database, components: { db: { status: database } } }, {
    status: database === "UP" ? 200 : 503,
  });
}

function renderStatus() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <SystemStatus />
    </QueryClientProvider>,
  );
}

function stateOf(name: string) {
  return screen.getByText(name).nextElementSibling;
}

afterEach(() => vi.unstubAllGlobals());

test("mostra que a API e o banco respondem", async () => {
  vi.stubGlobal("fetch", vi.fn(async () => health("UP")));
  renderStatus();

  expect(await screen.findAllByText("Respondendo")).toHaveLength(2);
});

test("separa a queda do banco da queda da API", async () => {
  vi.stubGlobal("fetch", vi.fn(async () => health("DOWN")));
  renderStatus();

  await screen.findByText("API");
  expect(stateOf("API")).toHaveTextContent("Respondendo");
  expect(stateOf("Banco de dados")).toHaveTextContent("Sem resposta");
});

test("avisa quando a API não responde e permite tentar de novo", async () => {
  const fetchMock = vi.fn(async () => new Response("<h1>502</h1>", { status: 502 }));
  vi.stubGlobal("fetch", fetchMock);
  renderStatus();

  await screen.findByText("API");
  expect(stateOf("API")).toHaveTextContent("Sem resposta");
  expect(stateOf("Banco de dados")).toHaveTextContent("Sem informação");

  fetchMock.mockImplementation(async () => health("UP"));
  fireEvent.click(screen.getByRole("button", { name: "Verificar de novo" }));
  expect(await screen.findAllByText("Respondendo")).toHaveLength(2);
});
