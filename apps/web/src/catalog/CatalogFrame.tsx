import type { ReactNode } from "react";
import { useSession } from "../session/session.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { Page } from "../ui/Page.tsx";

/** Moldura das páginas públicas do catálogo: quem não entrou ainda acha a porta. */
export function CatalogFrame({ title, wide, children }: { title: string; wide?: boolean; children: ReactNode }) {
  const { data: session } = useSession();
  const actions = session && (
    <ButtonLink to={session.user ? "/inicio" : "/entrar"} variant="secondary">
      {session.user ? "Início" : "Entrar"}
    </ButtonLink>
  );
  return (
    <Page title={title} wide={wide} actions={actions}>
      {children}
    </Page>
  );
}
