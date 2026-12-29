import createClient, { type Middleware } from "openapi-fetch";
import type { components, paths } from "./schema.d.ts";

export type { components, operations, paths } from "./schema.d.ts";
export type Problem = components["schemas"]["Problem"];

const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

function readCookie(name: string): string | undefined {
  const entry = document.cookie.split("; ").find((cookie) => cookie.startsWith(`${name}=`));
  return entry && decodeURIComponent(entry.slice(name.length + 1));
}

/** O contrato exige o valor do cookie XSRF-TOKEN de volta no cabeçalho em todo pedido que altera dados. */
const csrf: Middleware = {
  onRequest({ request }) {
    const token = SAFE_METHODS.has(request.method) ? undefined : readCookie("XSRF-TOKEN");
    if (token) request.headers.set("X-XSRF-TOKEN", token);
    return request;
  },
};

/** Cliente da API com rotas, parâmetros e respostas tipados pelo openapi.yaml. */
export function createApiClient(options: { baseUrl?: string; fetch?: (request: Request) => Promise<Response> } = {}) {
  const client = createClient<paths>({ baseUrl: "/api/v1", ...options });
  client.use(csrf);
  return client;
}
