import { Button } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { installsFromMenu, useInstall } from "./install.ts";

/** Só aparece em um aparelho que pode instalar o DevQuest e ainda não instalou. */
export function InstallCard() {
  const install = useInstall();
  if (!install && !installsFromMenu) return null;
  return (
    <section aria-labelledby="install-title" className={`space-y-3 p-5 sm:p-6 ${CARD}`}>
      <h2 id="install-title" className="text-xl font-bold">
        Instale o DevQuest
      </h2>
      <p>Ele abre em uma tela própria, com ícone ao lado dos seus aplicativos.</p>
      {install ? (
        <Button variant="secondary" onClick={install}>
          Instalar
        </Button>
      ) : (
        <p>
          Toque em <strong>Compartilhar</strong> no navegador e depois em <strong>Adicionar à Tela de Início</strong>.
        </p>
      )}
    </section>
  );
}
