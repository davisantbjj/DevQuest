import { type ReactNode, useEffect } from "react";
import { type Menu, Shell } from "../shell/Shell.tsx";
import { BackLink } from "./Button.tsx";

type PageProps = {
  title: string;
  /** De onde a pessoa veio, acima do título. */
  back?: { to: string; label: string };
  /** Uma frase logo abaixo do título. */
  lead?: ReactNode;
  /** Botões da página inteira, à direita do título. */
  actions?: ReactNode;
  /** Um cabeçalho próprio, com o h1, no lugar do título simples. */
  header?: ReactNode;
  /** Para textos, formulários e questões, que cansam em linhas largas. */
  narrow?: boolean;
  menu?: Menu;
  children: ReactNode;
};

/** Uma página de dentro do site: o menu em volta e um título, que também vai para a aba. */
export function Page({ title, back, lead, actions, header, narrow = false, menu, children }: PageProps) {
  useEffect(() => {
    document.title = `${title} | DevQuest`;
  }, [title]);

  return (
    <Shell menu={menu}>
      <div className={`space-y-6 lg:space-y-8 ${narrow ? "mx-auto max-w-2xl" : ""}`}>
        {back && <BackLink to={back.to}>{back.label}</BackLink>}
        {header ?? (
          // No computador, a sequência e o XP ficam no canto de cima, à direita do título.
          <div
            className={`flex flex-wrap items-end justify-between gap-x-6 gap-y-4 ${menu || narrow || back ? "" : "lg:pr-56"}`}
          >
            <div className="min-w-0 space-y-2">
              <h1 className="text-3xl font-extrabold tracking-tight text-balance break-words lg:text-4xl">{title}</h1>
              {lead && <p className="max-w-2xl text-lg text-muted">{lead}</p>}
            </div>
            {actions && <div className="flex flex-wrap gap-3">{actions}</div>}
          </div>
        )}
        {children}
      </div>
    </Shell>
  );
}
