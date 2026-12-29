import { createApiClient } from "@devquest/api-contracts";
import { afterEach, expect, test, vi } from "vitest";

afterEach(() => {
  document.cookie = "XSRF-TOKEN=; max-age=0";
});

function clientWithSpy() {
  const send = vi.fn(async (request: Request) => {
    void request;
    return new Response(null, { status: 204 });
  });
  return { send, api: createApiClient({ baseUrl: "http://localhost/api/v1", fetch: send }) };
}

test("devolve o token CSRF nos pedidos que alteram dados", async () => {
  document.cookie = "XSRF-TOKEN=abc123";
  const { send, api } = clientWithSpy();

  await api.POST("/auth/verify-email", { body: { token: "t" } });

  const request = send.mock.calls[0]![0];
  expect(request.url).toBe("http://localhost/api/v1/auth/verify-email");
  expect(request.headers.get("X-XSRF-TOKEN")).toBe("abc123");
});

test("não envia o token em leituras", async () => {
  document.cookie = "XSRF-TOKEN=abc123";
  const { send, api } = clientWithSpy();

  await api.GET("/auth/csrf");

  expect(send.mock.calls[0]![0].headers.has("X-XSRF-TOKEN")).toBe(false);
});

test("busca o token antes do primeiro envio quando ainda não há cookie", async () => {
  const { send, api } = clientWithSpy();
  send.mockImplementationOnce(async () => {
    document.cookie = "XSRF-TOKEN=novo";
    return new Response(null, { status: 204 });
  });

  await api.POST("/auth/verify-email", { body: { token: "t" } });

  expect(send.mock.calls[0]![0].url).toBe("http://localhost/api/v1/auth/csrf");
  expect(send.mock.calls[1]![0].headers.get("X-XSRF-TOKEN")).toBe("novo");
});
