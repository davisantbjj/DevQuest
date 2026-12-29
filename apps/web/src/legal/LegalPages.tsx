import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";

function Draft() {
  return (
    <Notice>
      <p>
        Versão 0.1, provisória. O DevQuest ainda está em construção, e o texto definitivo será publicado antes da
        abertura ao público.
      </p>
    </Notice>
  );
}

export function TermsPage() {
  return (
    <Page title="Termos de uso">
      <Draft />
      <p>O DevQuest é uma plataforma de estudo em fase de testes. Recursos podem mudar ou ficar fora do ar.</p>
      <p>Use um e-mail seu, não compartilhe sua senha e não tente acessar a conta de outra pessoa.</p>
    </Page>
  );
}

export function PrivacyPage() {
  return (
    <Page title="Política de privacidade">
      <Draft />
      <p>Para criar sua conta, guardamos:</p>
      <ul className="list-disc space-y-2 pl-6">
        <li>seu nome e seu e-mail;</li>
        <li>um código calculado a partir da sua senha, nunca a senha;</li>
        <li>a versão e a data em que você aceitou estes textos.</li>
      </ul>
      <p>
        Usamos cookies só para manter você conectado e proteger os formulários. Para barrar tentativas repetidas de
        acesso, guardamos por algumas horas um código calculado a partir do seu e-mail e do endereço da sua conexão.
      </p>
    </Page>
  );
}
