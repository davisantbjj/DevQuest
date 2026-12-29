/**
 * O service worker guarda só os arquivos do site (vite.config.ts), nunca respostas da API. Com npm run dev ele não
 * existe.
 */
let worker: Promise<void> = Promise.resolve();

export const canStudyOffline = "indexedDB" in globalThis && (!import.meta.env.PROD || "serviceWorker" in navigator);

export function registerWorker() {
  if (!import.meta.env.PROD || !("serviceWorker" in navigator)) return;
  worker = navigator.serviceWorker.register("/sw.js").then(activated);
  // Quem baixa uma lição fica sabendo da falha; para os outros, o site funciona igual.
  worker.catch(() => undefined);
}

/** Espera os arquivos do site estarem guardados: sem eles, a lição baixada não abre sem internet. */
export function siteSaved(): Promise<void> {
  return worker;
}

function activated({ active, waiting, installing }: ServiceWorkerRegistration): Promise<void> {
  const next = installing ?? waiting;
  if (active || !next) return Promise.resolve();
  return new Promise((resolve, reject) => {
    const check = () => {
      if (next.state === "activated") resolve();
      if (next.state === "redundant") reject(new Error("O service worker não foi instalado."));
    };
    next.addEventListener("statechange", check);
    check();
  });
}
