import { MutationCache, QueryCache, QueryClient } from "@tanstack/react-query";
import { ApiError } from "./api.ts";
import { SESSION_KEY } from "./session/session.ts";

export function createQueryClient(): QueryClient {
  // Qualquer pedido que descubra a sessão vencida faz a tela conferir quem está conectado.
  function onError(error: Error) {
    if (error instanceof ApiError && error.code === "UNAUTHENTICATED") {
      void client.invalidateQueries({ queryKey: SESSION_KEY });
    }
  }

  const client: QueryClient = new QueryClient({
    queryCache: new QueryCache({ onError }),
    mutationCache: new MutationCache({ onError }),
    defaultOptions: {
      queries: {
        retry: (failures, error) =>
          failures < 2 && error instanceof ApiError && (error.code === "OFFLINE" || error.code === "UNAVAILABLE"),
      },
    },
  });
  return client;
}
