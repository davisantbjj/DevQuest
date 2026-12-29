import { LogoutButton } from "../session/LogoutButton.tsx";
import { TextLink } from "../ui/Button.tsx";
import { Page } from "../ui/Page.tsx";

/** Entrada do painel. O catálogo e o editor de lições chegam nas partes 3 e 4. */
export function PanelPage() {
  return (
    <Page title="Painel" actions={<LogoutButton />}>
      <p>Aqui você vai montar as trilhas e escrever as lições. Essas ferramentas ainda estão sendo construídas.</p>
      <TextLink to="/inicio">Voltar ao início</TextLink>
    </Page>
  );
}
