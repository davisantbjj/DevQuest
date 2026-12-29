import { useSyncExternalStore } from "react";

/** Existe só no Chrome, no Edge e em parecidos, quando o site pode ser instalado e ainda não foi. */
type InstallPrompt = Event & { prompt: () => Promise<unknown> };

let prompt: InstallPrompt | null = null;
const listeners = new Set<() => void>();

function change(next: InstallPrompt | null) {
  prompt = next;
  for (const listener of listeners) listener();
}

/** O navegador avisa uma vez só, logo ao abrir o site: precisa ser chamado antes de a tela aparecer. */
export function watchInstall() {
  window.addEventListener("beforeinstallprompt", (event) => {
    event.preventDefault();
    change(event as InstallPrompt);
  });
  window.addEventListener("appinstalled", () => change(null));
}

/** Abre a pergunta do navegador, ou null se não der para instalar agora. */
export function useInstall(): (() => void) | null {
  const current = useSyncExternalStore(
    (listener) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    () => prompt,
  );
  if (!current) return null;
  return () => {
    // Cada aviso só serve para uma pergunta. Se a pessoa recusar, o navegador avisa de novo depois.
    change(null);
    void current.prompt();
  };
}

/** No iPhone e no iPad, a instalação é só pelo menu do navegador. */
export const installsFromMenu = "standalone" in navigator && !navigator.standalone;
