import { MutationCache, onlineManager, QueryCache, QueryClient } from "@tanstack/react-query";
import { ApiError } from "./api.ts";
import { SESSION_KEY } from "./session/session.ts";

export function createQueryClient(): QueryClient {
  // Qualquer pedido que descubra a sessão vencida faz a tela conferir quem está conectado.
  function onError(error: Error) {
    if (error instanceof ApiError && error.code === "UNAUTHENTICATED") {
      void client.invalidateQueries({ queryKey: SESSION_KEY });
    }
  }

  // Ele supõe que há internet. Em uma página aberta sem ela, a volta da conexão passaria despercebida.
  onlineManager.setOnline(navigator.onLine);

  const client: QueryClient = new QueryClient({
    queryCache: new QueryCache({ onError }),
    mutationCache: new MutationCache({ onError }),
    defaultOptions: {
      // Sem internet, o padrão deixaria tudo parado em "Carregando…". Assim o pedido falha e a tela mostra o que tem.
      mutations: { networkMode: "always" },
      queries: {
        networkMode: "always",
        refetchOnReconnect: true,
        retry: (failures, error) =>
          navigator.onLine && failures < 2 && error instanceof ApiError && (error.code === "OFFLINE" || error.code === "UNAVAILABLE"),
      },
    },
  });
  return client;
}
