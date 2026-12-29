import { QueryClientProvider } from "@tanstack/react-query";
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { createBrowserRouter, RouterProvider } from "react-router";
import "./index.css";
import { createQueryClient } from "./query-client.ts";
import { routes } from "./routes.tsx";

// Depois de uma versão nova do site, os arquivos antigos somem: recarregar busca os novos.
window.addEventListener("vite:preloadError", () => location.reload());

const queryClient = createQueryClient();
const router = createBrowserRouter(routes);

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>
  </StrictMode>,
);
