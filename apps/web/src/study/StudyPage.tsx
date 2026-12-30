import { useEffect, useRef, useState } from "react";
import { Link, useParams } from "react-router";
import { ApiError } from "../api.ts";
import { count, isNotFound } from "../catalog/catalog.ts";
import { LessonView } from "../lesson/LessonView.tsx";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { useKeepDownload } from "../offline/downloads.ts";
import { DownloadLesson } from "../offline/DownloadLesson.tsx";
import { Button, ButtonLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { ProgressBar } from "../ui/ProgressBar.tsx";
import { LessonResult } from "./LessonResult.tsx";
import { QuestionStep } from "./QuestionStep.tsx";
import { type OpenLesson, useComplete, useLesson } from "./study.ts";

/** A lição do aluno. Abrir a página já abre ou retoma a passagem. */
export function StudyPage() {
  const { lessonId = "" } = useParams();
  const query = useLesson(lessonId);
  if (query.data) return <Study key={query.data.id} session={query.data} />;
  if (isNotFound(query.error)) return <NotFoundPage />;
  const code = query.error instanceof ApiError ? query.error.code : "";
  if (code === "LESSON_LOCKED" || code === "NOT_ENROLLED") {
    return (
      <Page narrow title={code === "LESSON_LOCKED" ? "Esta lição está bloqueada" : "Comece a trilha primeiro"}>
        <p>{query.error?.message}</p>
        <ButtonLink to="/trilhas">Ver as trilhas</ButtonLink>
      </Page>
    );
  }
  return (
    <Page narrow title="Lição">
      <Loaded query={query}>{() => null}</Loaded>
    </Page>
  );
}

const READING = -1;

/** Etapas: a leitura, cada questão e o fim. Quem já respondeu algo volta para a primeira questão pendente. */
function firstStep(session: OpenLesson): number {
  const started = session.pending.length > 0 || session.questions.some((question) => question.attempts > 0);
  return started && !session.completedAt ? nextPending(session, 0) : READING;
}

/** A próxima questão a responder. A que espera correção não conta. */
function nextPending({ questions, pending }: OpenLesson, from: number): number {
  const open = questions.map(({ id, resolved }) => !resolved && !pending.some(({ questionId }) => questionId === id));
  const later = open.indexOf(true, from);
  if (later >= 0) return later;
  const earlier = open.indexOf(true);
  return earlier >= 0 ? earlier : questions.length;
}

function Study({ session }: { session: OpenLesson }) {
  const { questions } = session;
  const [step, setStep] = useState(() => firstStep(session));
  const complete = useComplete(session);
  const result = complete.data;
  const content = useRef<HTMLElement>(null);
  const stage = result ? "result" : step;
  const shownStage = useRef<typeof stage>(stage);
  const resolved = questions.filter((question) => question.resolved).length;
  const question = questions[step];
  useKeepDownload(session);

  useEffect(() => {
    document.title = `${session.title} | DevQuest`;
  }, [session.title]);

  // Ao trocar de etapa, o leitor de tela e a rolagem vão para o começo dela.
  useEffect(() => {
    if (shownStage.current === stage) return;
    shownStage.current = stage;
    content.current?.focus({ preventScroll: true });
    window.scrollTo?.(0, 0);
  }, [stage]);

  return (
    <div className="min-h-dvh pb-12">
      <header className="sticky top-0 z-10 border-b border-line bg-page">
        <div className="mx-auto flex min-h-16 max-w-5xl items-center gap-4 px-5 py-2 sm:px-8">
          <Link
            to={`/trilhas/${session.pathSlug}`}
            aria-label={`Sair da lição e voltar para ${session.pathTitle}`}
            className="-ml-2 inline-flex size-11 shrink-0 items-center justify-center rounded-lg hover:bg-surface focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
          >
            <svg
              aria-hidden="true"
              viewBox="0 0 24 24"
              className="size-6"
              stroke="currentColor"
              strokeWidth="2.6"
              strokeLinecap="round"
            >
              <path d="M5 5l14 14M19 5L5 19" />
            </svg>
          </Link>
          {questions.length > 0 && (
            <>
              <ProgressBar
                label="Progresso da lição"
                value={resolved}
                max={questions.length}
                text={`${resolved} de ${count(questions.length, "questão resolvida", "questões resolvidas")}`}
              />
              <span aria-hidden="true" className="font-bold">
                {resolved} de {questions.length}
              </span>
            </>
          )}
        </div>
      </header>
      <main
        ref={content}
        tabIndex={-1}
        className="mx-auto max-w-3xl scroll-mt-20 space-y-6 px-4 py-6 outline-none sm:px-8 lg:py-10"
      >
        {result && <LessonResult session={session} result={result} />}
        {stage === READING && (
          <>
            <div className={`p-5 sm:p-8 lg:p-10 ${CARD}`}>
              <LessonView heading="h1" lesson={session} />
            </div>
            <div className="flex flex-wrap items-start justify-between gap-4">
              {session.completedAt ? (
                <Notice>Você já concluiu esta lição. Para refazer, abra com internet.</Notice>
              ) : questions.length === 0 ? (
                <Finish complete={complete} />
              ) : (
                <Button onClick={() => setStep(nextPending(session, 0))}>
                  {resolved > 0 ? "Voltar às questões" : "Ir para as questões"}
                </Button>
              )}
              <DownloadLesson session={session} />
            </div>
          </>
        )}
        {!result && step !== READING && (
          <div className="flex flex-wrap items-center justify-between gap-3">
            <h1 className="min-w-0 text-lg font-bold break-words">{session.title}</h1>
            <Button variant="secondary" onClick={() => setStep(READING)}>
              Rever a leitura
            </Button>
          </div>
        )}
        {!result && question && (
          <QuestionStep
            key={question.id}
            session={session}
            question={question}
            number={step + 1}
            waiting={session.pending.find(({ questionId }) => questionId === question.id)}
            onContinue={() => setStep(nextPending(session, step + 1))}
            onAlreadyCompleted={() => complete.mutate()}
          />
        )}
        {questions.length > 0 && stage === questions.length && (
          <End session={session} complete={complete} onRetry={() => setStep(nextPending(session, 0))} />
        )}
      </main>
    </div>
  );
}

type FinishProps = { complete: ReturnType<typeof useComplete>; variant?: "primary" | "onBrand" };

function Finish({ complete, variant }: FinishProps) {
  const { mutate, error, isPending } = complete;
  return (
    <div className="space-y-4">
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button variant={variant} pending={isPending} onClick={() => mutate()}>
        {isPending ? "Concluindo…" : "Concluir a lição"}
      </Button>
    </div>
  );
}

/** O fim das questões. Quem respondeu sem internet espera a correção aqui e volta ao que errou. */
function End({
  session,
  complete,
  onRetry,
}: {
  session: OpenLesson;
  complete: FinishProps["complete"];
  onRetry: () => void;
}) {
  const { questions, pending } = session;
  if (pending.length > 0) {
    return (
      <section aria-labelledby="end-title" className={`space-y-4 p-6 sm:p-8 ${CARD}`}>
        <Icon name="offline" className="size-10" />
        <h2 id="end-title" className="text-2xl font-extrabold tracking-tight">
          Você respondeu tudo!
        </h2>
        <p role="status">
          {count(pending.length, "resposta está guardada", "respostas estão guardadas")} neste aparelho. Quando a
          conexão voltar, elas são corrigidas e você pode concluir a lição.
        </p>
      </section>
    );
  }
  const wrong = questions.filter((question) => !question.resolved).length;
  if (wrong > 0) {
    return (
      <section aria-labelledby="end-title" className={`space-y-4 p-6 sm:p-8 ${CARD}`}>
        <h2 id="end-title" className="text-2xl font-extrabold tracking-tight">
          Suas respostas foram corrigidas
        </h2>
        <p role="status">
          Você acertou {questions.length - wrong} de {questions.length}.{" "}
          {wrong === 1 ? "Falta acertar uma questão." : `Faltam ${wrong} questões.`}
        </p>
        <Button onClick={onRetry}>{wrong === 1 ? "Tentar a que falta" : "Tentar as que faltam"}</Button>
      </section>
    );
  }
  return <AllCorrect complete={complete} />;
}

function AllCorrect({ complete }: { complete: FinishProps["complete"] }) {
  return (
    <section aria-labelledby="end-title" className="space-y-4 rounded-3xl bg-brand p-6 text-on-brand sm:p-8">
      <LogoMark className="size-16" />
      <h2 id="end-title" className="text-2xl font-extrabold tracking-tight">
        Você acertou todas as questões!
      </h2>
      <p>Conclua a lição para ganhar o XP e liberar a próxima.</p>
      <Finish complete={complete} variant="onBrand" />
    </section>
  );
}
