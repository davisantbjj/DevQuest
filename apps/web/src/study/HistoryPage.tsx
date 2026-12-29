import { useSearchParams } from "react-router";
import { useSession } from "../session/session.ts";
import { ButtonLink, TextLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { pageFrom, Pages } from "../ui/Pages.tsx";
import { useHistory } from "./study.ts";
import { XpTotal } from "./XpTotal.tsx";

/** O que o aluno já concluiu, do mais novo para o mais antigo. As datas seguem o fuso do perfil. */
export function HistoryPage() {
  const [params, setParams] = useSearchParams();
  const page = pageFrom(params);
  const history = useHistory(page);
  const timeZone = useSession().data?.user?.profile?.timezone;
  const date = new Intl.DateTimeFormat("pt-BR", { dateStyle: "short", timeStyle: "short", timeZone });
  return (
    <Page title="Seu histórico" actions={<XpTotal />}>
      <p>
        <TextLink to="/inicio">Voltar ao início</TextLink>
      </p>
      <Loaded query={history}>
        {({ items, page: info }) =>
          info.totalItems === 0 ? (
            <>
              <p>Você ainda não concluiu nenhuma lição.</p>
              <ButtonLink to="/trilhas">Ver as trilhas</ButtonLink>
            </>
          ) : (
            <>
              <ul aria-label="Lições concluídas" className="space-y-3">
                {items.map((item) => (
                  <li
                    key={item.lessonId + item.completedAt}
                    className="flex items-start justify-between gap-4 rounded-lg border border-line p-4"
                  >
                    <div className="min-w-0">
                      <p className="font-bold break-words">{item.title}</p>
                      <p className="text-sm break-words text-muted">{item.pathTitle}</p>
                      <p className="text-sm text-muted">
                        <time dateTime={item.completedAt}>{date.format(new Date(item.completedAt))}</time> · Nota{" "}
                        {item.score}%
                      </p>
                    </div>
                    <p className="shrink-0 font-bold">{item.xpEarned > 0 ? `+${item.xpEarned} XP` : "Sem XP"}</p>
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
