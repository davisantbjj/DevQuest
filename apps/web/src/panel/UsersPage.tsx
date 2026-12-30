import { useParams, useSearchParams } from "react-router";
import { ApiError } from "../api.ts";
import { count } from "../catalog/catalog.ts";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { type Role, useSession } from "../session/session.ts";
import { Button, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { CheckboxGroup, TextField } from "../ui/fields.tsx";
import { fieldError, Form } from "../ui/Form.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Notice } from "../ui/Notice.tsx";
import { pageFrom, Pages } from "../ui/Pages.tsx";
import { TextArea } from "../ui/TextArea.tsx";
import { ItemList, ItemRow, PanelFrame } from "./PanelFrame.tsx";
import {
  ACCOUNT_STATUS_NAMES,
  type AdminUser,
  roleList,
  useSetBlocked,
  useSetRoles,
  useUser,
  useUsers,
} from "./users.ts";

/** A primeira letra do nome, para achar a pessoa na lista com os olhos. */
function Initial({ name }: { name: string }) {
  return (
    <span
      aria-hidden="true"
      className="inline-flex size-11 shrink-0 items-center justify-center rounded-full bg-brand font-bold text-on-brand"
    >
      {name.trim().charAt(0).toUpperCase()}
    </span>
  );
}

const DATE = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short" });

export function UsersPage() {
  const [params, setParams] = useSearchParams();
  const q = params.get("busca") ?? "";
  const page = pageFrom(params);
  const users = useUsers(q, page);
  return (
    <PanelFrame title="Usuários">
      <form
        key={q}
        role="search"
        className={`grid items-end gap-4 p-5 sm:grid-cols-[1fr_auto] ${CARD}`}
        onSubmit={(event) => {
          event.preventDefault();
          const typed = String(new FormData(event.currentTarget).get("busca")).trim();
          setParams(typed ? { busca: typed } : {});
        }}
      >
        <TextField label="Nome ou e-mail" name="busca" type="search" maxLength={100} defaultValue={q} />
        <Button type="submit">Buscar</Button>
      </form>
      <Loaded query={users}>
        {({ items, page: info }) => (
          <>
            <p role="status" className="text-muted">
              {info.totalItems === 0 ? "Ninguém combina com essa busca." : count(info.totalItems, "conta", "contas")}
            </p>
            <ItemList>
              {items.map((user) => (
                <ItemRow
                  key={user.id}
                  to={`/painel/usuarios/${user.id}`}
                  title={user.name}
                  leading={<Initial name={user.name} />}
                  detail={[
                    user.email,
                    roleList(user.roles),
                    user.status !== "ACTIVE" && ACCOUNT_STATUS_NAMES[user.status],
                  ]
                    .filter(Boolean)
                    .join(" · ")}
                />
              ))}
            </ItemList>
            <Pages
              page={page}
              totalPages={info.totalPages}
              onChange={(target) => setParams({ ...(q && { busca: q }), pagina: String(target) })}
            />
          </>
        )}
      </Loaded>
    </PanelFrame>
  );
}

export function UserPage() {
  const id = useParams().id!;
  const query = useUser(id);
  const me = useSession().data?.user;
  if (query.error instanceof ApiError && ["NOT_FOUND", "INVALID_REQUEST"].includes(query.error.code)) {
    return <NotFoundPage />;
  }
  return (
    <PanelFrame title={query.data?.name ?? "Usuário"} back={{ to: "/painel/usuarios", label: "Voltar aos usuários" }}>
      <Loaded query={query}>
        {(user) => (
          <div className="grid items-start gap-6 xl:grid-cols-[21rem_minmax(0,1fr)] xl:gap-8">
            <div className={`space-y-5 p-5 sm:p-6 ${CARD}`}>
              <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-2">
                <dt className="text-muted">E-mail</dt>
                <dd className="min-w-0 break-words">{user.email}</dd>
                <dt className="text-muted">Conta</dt>
                <dd>{ACCOUNT_STATUS_NAMES[user.status]}</dd>
                <dt className="text-muted">Criada em</dt>
                <dd>{DATE.format(new Date(user.createdAt))}</dd>
              </dl>
              <p className="flex flex-col items-start gap-3 border-t border-line pt-5">
                <TextLink to={`/painel/auditoria?conta=${id}`}>Ver mudanças nesta conta</TextLink>
                <TextLink to={`/painel/auditoria?autor=${id}`}>Ver o que esta pessoa fez</TextLink>
              </p>
            </div>
            <div className="min-w-0 space-y-6">
              {user.status === "PENDING_VERIFICATION" ? (
                <p>Os papéis e o bloqueio ficam disponíveis depois que a pessoa confirmar o e-mail.</p>
              ) : (
                <>
                  <RolesSection user={user} own={user.id === me?.id} />
                  {user.id !== me?.id && <BlockSection user={user} />}
                </>
              )}
            </div>
          </div>
        )}
      </Loaded>
    </PanelFrame>
  );
}

const STAFF_OPTIONS: { value: Role; label: string; hint: string }[] = [
  { value: "CONTENT_EDITOR", label: "Editor", hint: "Monta trilhas e escreve lições." },
  { value: "CONTENT_REVIEWER", label: "Revisor", hint: "Aprova ou devolve lições." },
  { value: "ADMIN", label: "Administrador", hint: "Faz tudo isso, publica e cuida das contas." },
];

function RolesSection({ user, own }: { user: AdminUser; own: boolean }) {
  const { mutate, error, isPending, isSuccess } = useSetRoles(user.id);
  return (
    <section aria-labelledby="roles-title" className={`space-y-5 p-5 sm:p-6 ${CARD}`}>
      <h2 id="roles-title" className="text-xl font-bold">
        Papéis
      </h2>
      <Form error={error} pending={isPending} onSubmit={(data) => mutate(data.getAll("roles") as Role[])}>
        <CheckboxGroup
          legend="O que esta pessoa faz no painel"
          hint={`Sem nenhum marcado, ela é só aluna ou aluno. Ao mudar, ${own ? "você precisa" : "ela precisa"} entrar de novo.`}
          name="roles"
          options={STAFF_OPTIONS}
          defaultValues={user.roles}
        />
        <Button type="submit" pending={isPending}>
          {isPending ? "Salvando…" : "Salvar papéis"}
        </Button>
        {isSuccess && <Notice tone="success">Papéis salvos.</Notice>}
      </Form>
    </section>
  );
}

function BlockSection({ user }: { user: AdminUser }) {
  const { mutate, error, isPending } = useSetBlocked(user.id);
  const blocked = user.status === "BLOCKED";
  return (
    <section aria-labelledby="block-title" className={`space-y-5 p-5 sm:p-6 ${CARD}`}>
      <h2 id="block-title" className="text-xl font-bold">
        {blocked ? "Conta bloqueada" : "Bloquear a conta"}
      </h2>
      <p>
        {blocked
          ? "A pessoa não consegue entrar. O progresso dela está guardado."
          : "A pessoa sai de todos os aparelhos na hora e não entra até ser desbloqueada. Nada é apagado."}
      </p>
      <Form
        key={user.status}
        error={error}
        pending={isPending}
        onSubmit={(data) => mutate({ blocked: !blocked, reason: String(data.get("reason") ?? "") })}
      >
        {!blocked && (
          <TextArea
            label="Motivo"
            hint="Fica na auditoria. A pessoa o recebe se baixar os dados dela."
            name="reason"
            maxLength={500}
            rows={2}
            error={fieldError(error, "reason")}
          />
        )}
        <Button type="submit" variant="secondary" pending={isPending}>
          {isPending ? "Salvando…" : blocked ? "Desbloquear conta" : "Bloquear conta"}
        </Button>
      </Form>
    </section>
  );
}
