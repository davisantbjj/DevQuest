import createClient, { type Middleware } from "openapi-fetch";
import type { components, paths } from "./schema.d.ts";

export type { components, operations, paths } from "./schema.d.ts";
export type Problem = components["schemas"]["Problem"];

const SAFE_METHODS = new Set(["GET", "HEAD", "OPTIONS"]);

function readCookie(name: string): string | undefined {
  const entry = document.cookie.split("; ").find((cookie) => cookie.startsWith(`${name}=`));
  return entry && decodeURIComponent(entry.slice(name.length + 1));
}

type Fetch = (request: Request) => Promise<Response>;

/** O contrato exige o valor do cookie XSRF-TOKEN de volta no cabeçalho em todo pedido que altera dados. */
function csrf(baseUrl: string, send: Fetch): Middleware {
  return {
    async onRequest({ request }) {
      if (SAFE_METHODS.has(request.method)) return request;
      // Sem o cookie (primeira visita ou cookies apagados), pede um antes.
      if (!readCookie("XSRF-TOKEN")) {
        await send(new Request(`${baseUrl}/auth/csrf`));
      }
      const token = readCookie("XSRF-TOKEN");
      if (token) request.headers.set("X-XSRF-TOKEN", token);
      return request;
    },
  };
}

/** Cliente da API com rotas, parâmetros e respostas tipados pelo openapi.yaml. */
export function createApiClient(options: { baseUrl?: string; fetch?: Fetch } = {}) {
  const baseUrl = options.baseUrl ?? `${location.origin}/api/v1`;
  const send: Fetch = options.fetch ?? ((request) => fetch(request));
  const client = createClient<paths>({ baseUrl, fetch: send });
  client.use(csrf(baseUrl, send));
  return client;
}
