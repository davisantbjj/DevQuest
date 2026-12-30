import { useMutation } from "@tanstack/react-query";
import { useNavigate } from "react-router";
import { api, unwrap } from "../api.ts";
import { LogoutButton } from "../session/LogoutButton.tsx";
import { type Me, useForgetSession, useSession } from "../session/session.ts";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { PasswordField, TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";

/** Baixar os dados e excluir a conta. Abre mesmo para quem não aceitou os termos novos: sair é um direito. */
export function OwnDataPage() {
  const user = useSession().data?.user;
  if (!user) return null;
  return (
    <Page title="Seus dados" actions={<LogoutButton />}>
      <p>
        <TextLink to={user.pendingConsents.length > 0 ? "/inicio" : "/perfil"}>Voltar</TextLink>
      </p>
      <DownloadSection />
      <DeleteSection user={user} />
    </Page>
  );
}

function DownloadSection() {
  const { mutate, error, isPending, isSuccess } = useMutation({
    mutationFn: () => unwrap(api.GET("/me/export", { parseAs: "blob" })),
    onSuccess: (file) => save(file as unknown as Blob, "devquest-meus-dados.json"),
  });
  return (
    <section aria-labelledby="download-title" className="space-y-5 border-t border-line pt-6">
      <h2 id="download-title" className="text-xl font-semibold">
        Baixar meus dados
      </h2>
      <p>
        Um arquivo com tudo o que o DevQuest guarda sobre você: cadastro, perfil, lições, respostas, XP e conquistas. O
        formato é JSON, que abre em qualquer editor de texto.
      </p>
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button variant="secondary" pending={isPending} onClick={() => mutate()}>
        {isPending ? "Preparando…" : "Baixar meus dados"}
      </Button>
      {isSuccess && <Notice tone="success">Arquivo baixado.</Notice>}
    </section>
  );
}

function save(file: Blob, name: string) {
  const link = document.createElement("a");
  link.href = URL.createObjectURL(file);
  link.download = name;
  link.click();
  // O navegador ainda pode estar lendo o arquivo logo depois do clique.
  setTimeout(() => URL.revokeObjectURL(link.href), 10_000);
}

function DeleteSection({ user }: { user: Me }) {
  const navigate = useNavigate();
  const forgetSession = useForgetSession();
  const { mutate, error, isPending } = useMutation({
    mutationFn: (body: { confirmation: "EXCLUIR"; password?: string }) => unwrap(api.DELETE("/me", { body })),
    onSuccess: async () => {
      // Sai desta página antes de esquecer a sessão, senão a proteção das rotas levaria para a tela de entrar.
      await navigate("/conta-excluida", { replace: true, flushSync: true });
      await forgetSession();
    },
  });
  return (
    <section aria-labelledby="delete-title" className="space-y-5 border-t border-line pt-6">
      <h2 id="delete-title" className="text-xl font-semibold">
        Excluir minha conta
      </h2>
      <p>
        A exclusão acontece na hora e <strong>não pode ser desfeita</strong>.
      </p>
      <ul className="list-disc space-y-2 pl-6">
        <li>Apagamos seu nome, e-mail, senha, perfil, XP, sequência, conquistas e o texto das suas respostas.</li>
        <li>Ficam só acertos, notas e datas de estudo, sem nada que diga que eram seus.</li>
        {user.roles.some((role) => role !== "STUDENT") && (
          <li>As lições que você escreveu continuam no DevQuest, sem o seu nome.</li>
        )}
      </ul>
      <Form
        error={error}
        pending={isPending}
        onSubmit={(data) =>
          mutate({
            // A API confere a palavra; o tipo só aceita a certa.
            confirmation: String(data.get("confirmation")).trim() as "EXCLUIR",
            ...(user.hasPassword && { password: String(data.get("password")) }),
          })
        }
      >
        {user.hasPassword && (
          <PasswordField
            label="Senha"
            name="password"
            autoComplete="current-password"
            error={fieldError(error, "password")}
          />
        )}
        <TextField
          label="Digite EXCLUIR para confirmar"
          name="confirmation"
          autoComplete="off"
          autoCapitalize="characters"
          spellCheck={false}
          error={fieldError(error, "confirmation")}
        />
        <Button type="submit" variant="secondary" pending={isPending}>
          {isPending ? "Excluindo…" : "Excluir minha conta para sempre"}
        </Button>
      </Form>
    </section>
  );
}

export function AccountDeletedPage() {
  return (
    <Page title="Conta excluída">
      <p>Seus dados pessoais foram apagados, e enviamos um e-mail confirmando. Se quiser voltar, crie uma conta nova.</p>
      <ButtonLink to="/">Ir para a página inicial</ButtonLink>
    </Page>
  );
}
