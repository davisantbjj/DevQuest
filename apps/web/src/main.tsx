import { QueryClientProvider } from "@tanstack/react-query";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { createBrowserRouter, RouterProvider } from "react-router";
import "./index.css";
import { watchInstall } from "./offline/install.ts";
import { registerWorker } from "./offline/worker.ts";
import { createQueryClient } from "./query-client.ts";
import { routes } from "./routes.tsx";

// Depois de uma versão nova do site, os arquivos antigos somem: recarregar busca os novos.
window.addEventListener("vite:preloadError", () => {
  // Sem internet, recarregar trocaria a página pela tela de erro do navegador.
  if (navigator.onLine) location.reload();
});
watchInstall();
registerWorker();

const queryClient = createQueryClient();
const router = createBrowserRouter(routes);

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  </StrictMode>,
);
