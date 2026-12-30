import { type FormEvent, useEffect, useRef, useState } from "react";
import { useParams } from "react-router";
import { ApiError } from "../api.ts";
import { count, isNotFound } from "../catalog/catalog.ts";
import { type Answer, emptyAnswer } from "../lesson/answers.ts";
import { QuestionView } from "../lesson/QuestionView.tsx";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { Button, ButtonLink, TextLink } from "../ui/Button.tsx";
import { CARD } from "../ui/Card.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { LogoMark } from "../ui/Logo.tsx";
import { Notice } from "../ui/Notice.tsx";
import { Page } from "../ui/Page.tsx";
import { whatIsMissing } from "./answering.ts";
import { NextLessonLink } from "./NextLessonLink.tsx";
import { type PlacementResult, type PlacementTest, usePlacementTest, useSubmitTest } from "./placement.ts";

const REFUSED = ["NOT_ENROLLED", "PLACEMENT_COOLDOWN", "MODULE_ALREADY_DONE", "NO_PUBLISHED_QUESTIONS"];

/** O teste para pular um módulo. Abrir a página já abre ou retoma o teste. */
export function ModuleTestPage() {
  const { moduleId = "" } = useParams();
  const query = usePlacementTest(moduleId);
  if (query.data) return <ModuleTest key={query.data.id} test={query.data} />;
  if (isNotFound(query.error)) return <NotFoundPage />;
  if (query.error instanceof ApiError && REFUSED.includes(query.error.code)) {
    return (
      <Page narrow title="Este teste não está disponível agora">
        <p>{query.error.message}</p>
        <ButtonLink to="/inicio">Voltar ao início</ButtonLink>
      </Page>
    );
  }
  return (
    <Page narrow title="Teste do módulo">
      <Loaded query={query}>{() => null}</Loaded>
    </Page>
  );
}

function ModuleTest({ test }: { test: PlacementTest }) {
  const submit = useSubmitTest(test.id);
  return (
    <Page
      title={`Teste do módulo ${test.moduleTitle}`}
      back={{ to: `/trilhas/${test.pathSlug}`, label: "Voltar para a trilha" }}
      narrow
    >
      {submit.data ? <Result test={test} result={submit.data} /> : <Questions test={test} submit={submit} />}
    </Page>
  );
}

function Questions({ test, submit }: { test: PlacementTest; submit: ReturnType<typeof useSubmitTest> }) {
  const { questions, passingScore } = test;
  const { mutate, error, isPending } = submit;
  const [answers, setAnswers] = useState<Record<string, Answer>>(() =>
    Object.fromEntries(questions.map((question) => [question.id, emptyAnswer(question.body)])),
  );
  const [warned, setWarned] = useState(false);

  const given = questions.map(({ id, type }) => {
    const answer = answers[id]!;
    return { questionId: id, answer: whatIsMissing(type, answer) ? null : answer };
  });
  const blank = given.filter(({ answer }) => answer === null).length;

  const send = (event: FormEvent) => {
    event.preventDefault();
    if (isPending) return;
    if (blank > 0 && !warned) setWarned(true);
    else mutate(given);
  };

  return (
    <form noValidate className="space-y-6" onSubmit={send}>
      <p>
        O teste tem {count(questions.length, "questão", "questões")}, sem dica e com uma tentativa. Acertando{" "}
        {passingScore}% ou mais, você fica dispensado das lições deste módulo.
      </p>
      {questions.map((question) => (
        <QuestionView
          key={question.id}
          heading="h2"
          number={question.position}
          question={question}
          answer={answers[question.id]!}
          onChange={(answer) => {
            setAnswers((all) => ({ ...all, [question.id]: answer }));
            setWarned(false);
          }}
          locked={isPending}
        />
      ))}
      {warned && (
        <p role="alert" className="font-semibold text-danger">
          {count(blank, "questão está sem resposta e conta", "questões estão sem resposta e contam")} como erro. Para
          entregar assim mesmo, use o botão de novo.
        </p>
      )}
      {error && <Notice tone="error">{error.message}</Notice>}
      <Button type="submit" pending={isPending}>
        {isPending ? "Corrigindo…" : "Entregar o teste"}
      </Button>
    </form>
  );
}

function Result({ test, result }: { test: PlacementTest; result: PlacementResult }) {
  const { score, passed, skippedLessons, lessonsToStudy, nextLesson } = result;
  const title = useRef<HTMLHeadingElement>(null);

  useEffect(() => {
    title.current?.focus({ preventScroll: true });
    window.scrollTo?.(0, 0);
  }, []);

  return (
    <>
      <section aria-labelledby="test-title" className="space-y-4 rounded-3xl bg-brand p-6 text-on-brand sm:p-8">
        <LogoMark className="size-16" />
        <h2 id="test-title" ref={title} tabIndex={-1} className="text-2xl font-extrabold tracking-tight outline-none">
          {passed ? "Módulo dispensado!" : "Ainda não foi desta vez."}
        </h2>
        <p>
          Você acertou <strong>{score}%</strong>.{" "}
          {passed
            ? `${count(skippedLessons, "lição ficou dispensada", "lições ficaram dispensadas")}, sem XP. Se quiser o XP, é só abrir e concluir.`
            : `Para pular o módulo, é preciso ${test.passingScore}%. Dá para tentar de novo amanhã.`}
        </p>
        {passed && nextLesson && (
          <>
            <p className="break-words">
              Próxima lição: <strong>{nextLesson.title}</strong>
            </p>
            <NextLessonLink lesson={nextLesson} pathSlug={test.pathSlug} variant="onBrand" />
          </>
        )}
        {!(passed && nextLesson) && (
          <ButtonLink to={`/trilhas/${test.pathSlug}`} variant="onBrand">
            Ver a trilha
          </ButtonLink>
        )}
      </section>
      {lessonsToStudy.length > 0 && (
        <section aria-labelledby="study-title" className="space-y-3">
          <h2 id="study-title" className="text-xl font-bold">
            {passed ? "Vale a pena rever" : "O que estudar"}
          </h2>
          <ul aria-labelledby="study-title" className="space-y-2">
            {lessonsToStudy.map((lesson) => (
              <li key={lesson.id} className={`p-4 font-semibold break-words ${CARD}`}>
                {lesson.state === "LOCKED" ? (
                  lesson.title
                ) : (
                  <TextLink to={`/licoes/${lesson.id}`}>{lesson.title}</TextLink>
                )}
              </li>
            ))}
          </ul>
        </section>
      )}
    </>
  );
}
