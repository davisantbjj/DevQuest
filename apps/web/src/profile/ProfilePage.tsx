import { useMutation } from "@tanstack/react-query";
import type { ReactNode } from "react";
import { api, unwrap } from "../api.ts";
import { type Me, useLogout, useSession, useUpdateUser } from "../session/session.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { StudyFields } from "./StudyFields.tsx";
import { useSaveProfile } from "./useSaveProfile.ts";

export function ProfilePage() {
  const user = useSession().data?.user;
  if (!user) return null;
  return (
    <Page title="Seu perfil">
      <div className="grid items-start gap-6 lg:grid-cols-2 lg:gap-8">
        <StudySection user={user} />
        <div className="min-w-0 space-y-6 max-lg:order-first lg:space-y-8">
          <NameSection user={user} />
          <AccessSection user={user} />
          <Section title="Seus dados">
            <p>
              Veja tudo o que guardamos sobre você ou encerre sua conta.{" "}
              <TextLink to="/meus-dados">Baixar meus dados ou excluir a conta</TextLink>
            </p>
          </Section>
        </div>
      </div>
    </Page>
  );
}

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section className={`min-w-0 space-y-5 p-5 sm:p-6 ${CARD}`}>
      <h2 className="text-xl font-bold">{title}</h2>
      {children}
    </section>
  );
}

function NameSection({ user }: { user: Me }) {
  const updateUser = useUpdateUser();
  const { mutate, error, isPending, isSuccess } = useMutation({
    mutationFn: (name: string) => unwrap(api.PATCH("/me", { body: { name } })),
    onSuccess: updateUser,
  });
  return (
    <Section title="Nome e e-mail">
      <p>
        E-mail: <strong className="break-words">{user.email}</strong>
      </p>
      <Form error={error} pending={isPending} onSubmit={(data) => mutate(String(data.get("name")))}>
        <TextField
          label="Nome"
          name="name"
          autoComplete="name"
          defaultValue={user.name}
          error={fieldError(error, "name")}
        />
        <Button type="submit" pending={isPending}>
          {isPending ? "Salvando…" : "Salvar nome"}
        </Button>
        {isSuccess && <Notice tone="success">Nome salvo.</Notice>}
      </Form>
    </Section>
  );
}

function StudySection({ user }: { user: Me }) {
  const { mutate, error, isPending, isSuccess } = useSaveProfile();
  return (
    <Section title="Seus estudos">
      <Form error={error} pending={isPending} onSubmit={mutate}>
        <StudyFields profile={user.profile} error={error} />
        <Button type="submit" pending={isPending}>
          {isPending ? "Salvando…" : "Salvar estudos"}
        </Button>
        {isSuccess && <Notice tone="success">Estudos salvos.</Notice>}
      </Form>
    </Section>
  );
}

function AccessSection({ user }: { user: Me }) {
  const { mutate, error, isPending } = useLogout("/auth/logout-all");
  return (
    <Section title="Acesso à conta">
      <p>
        {user.googleLinked && user.hasPassword && "Você entra com o Google ou com a senha."}
        {user.googleLinked && !user.hasPassword && "Você entra com o Google."}
        {!user.googleLinked && "Você entra com e-mail e senha."}{" "}
        <TextLink to="/recuperar-senha">{user.hasPassword ? "Trocar a senha" : "Criar uma senha"}</TextLink>
      </p>
      <p>Usou um computador que não é seu? Saia de todos os aparelhos, inclusive deste.</p>
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button variant="secondary" pending={isPending} onClick={() => mutate()}>
        {isPending ? "Saindo…" : "Sair de todos os aparelhos"}
      </Button>
    </Section>
  );
}
