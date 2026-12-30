import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { currentVersion } from "./versions.ts";

function Draft({ version }: { version: string }) {
  return (
    <Notice>
      <p>
        Versão {version}, provisória. O DevQuest ainda está em construção, e o texto definitivo será publicado antes da
        abertura ao público.
      </p>
    </Notice>
  );
}

export function TermsPage() {
  return (
    <Page narrow title="Termos de uso">
      <Draft version={currentVersion("TERMS")} />
      <p>O DevQuest é uma plataforma de estudo em fase de testes. Recursos podem mudar ou ficar fora do ar.</p>
      <p>Use um e-mail seu, não compartilhe sua senha e não tente acessar a conta de outra pessoa.</p>
    </Page>
  );
}

export function PrivacyPage() {
  return (
    <Page narrow title="Política de privacidade">
      <Draft version={currentVersion("PRIVACY")} />
      <p>Para criar sua conta, guardamos:</p>
      <ul className="list-disc space-y-2 pl-6">
        <li>seu nome e seu e-mail;</li>
        <li>um código calculado a partir da sua senha, nunca a senha;</li>
        <li>a versão e a data em que você aceitou estes textos;</li>
        <li>
          o que você responde sobre seus estudos: curso, experiência, objetivos, tempo por dia e fuso horário. O curso é
          opcional.
        </li>
        <li>o que você estuda: lições, respostas, notas, XP e conquistas.</li>
      </ul>
      <p>
        Se você entra com o Google, recebemos dele seu nome, seu e-mail e o código da sua conta, e guardamos os três.
        Não recebemos sua senha nem acessamos mais nada na sua conta do Google.
      </p>
      <p>
        Usamos cookies só para manter você conectado e proteger os formulários. Para barrar tentativas repetidas de
        acesso, guardamos por algumas horas um código calculado a partir do seu e-mail e do endereço da sua conexão.
      </p>
      <p>
        Quando você baixa uma lição, ela e as respostas que ainda não foram enviadas ficam guardadas só no seu aparelho.
        Sair da conta apaga tudo.
      </p>
      <p>
        No seu perfil, você pode baixar tudo o que guardamos sobre você e excluir sua conta quando quiser. A exclusão
        apaga na hora seus dados pessoais, seu XP, suas conquistas e o texto das suas respostas. Ficam só acertos, notas
        e datas de estudo, sem nada que diga de quem eram, para melhorarmos as lições.
      </p>
      <p>
        Quem administra o DevQuest vê seu nome, seu e-mail e a situação da sua conta. Se ela for bloqueada, guardamos o
        motivo.
      </p>
    </Page>
  );
}
