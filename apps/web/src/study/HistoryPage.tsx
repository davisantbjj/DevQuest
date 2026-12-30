import { useSearchParams } from "react-router";
import { useSession } from "../session/session.ts";
import { ButtonLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Empty } from "../ui/Empty.tsx";
import { Page } from "../ui/Page.tsx";
import { pageFrom, Pages } from "../ui/Pages.tsx";
import { useHistory } from "./study.ts";

/** O que o aluno já concluiu, do mais novo para o mais antigo. As datas seguem o fuso do perfil. */
export function HistoryPage() {
  const [params, setParams] = useSearchParams();
  const page = pageFrom(params);
  const history = useHistory(page);
  const timeZone = useSession().data?.user?.profile?.timezone;
  const date = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short", timeZone });
  return (
    <Page title="Seu histórico" lead="O que você já concluiu, do mais novo para o mais antigo.">
      <Loaded query={history}>
        {({ items, page: info }) =>
          info.totalItems === 0 ? (
            <Empty action={<ButtonLink to="/trilhas">Ver as trilhas</ButtonLink>}>
              <p>Você ainda não concluiu nenhuma lição.</p>
            </Empty>
          ) : (
            <>
              <ul aria-label="Lições concluídas" className={`divide-y divide-line ${CARD}`}>
                {items.map((item) => (
                  <li key={item.lessonId + item.completedAt} className="flex items-center gap-4 p-4 sm:px-6">
                    <Icon name="correct" className="size-7 text-accent" />
                    <div className="min-w-0 flex-1">
                      <p className="font-bold break-words">{item.title}</p>
                      <p className="text-sm break-words text-muted">{item.pathTitle}</p>
                      <p className="text-sm text-muted">
                        <time dateTime={item.completedAt}>{date.format(new Date(item.completedAt))}</time> · Nota{" "}
                        {item.score}%
                      </p>
                    </div>
                    <p
                      className={`shrink-0 rounded-full px-3 py-1 text-sm font-bold ${item.xpEarned > 0 ? "bg-surface" : "text-muted"}`}
                    >
                      {item.xpEarned > 0 ? `+${item.xpEarned} XP` : "Sem XP"}
                    </p>
                  </li>
                ))}
              </ul>
              <p className="text-sm text-muted">Cada lição rende XP só na primeira vez.</p>
              <Pages page={page} totalPages={info.totalPages} onChange={(to) => setParams({ pagina: String(to) })} />
            </>
          )
        }
      </Loaded>
    </Page>
  );
}
