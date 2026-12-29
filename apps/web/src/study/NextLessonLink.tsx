import type { LessonNode } from "./study.ts";
import { ButtonLink } from "../ui/Button.tsx";

type NextLessonProps = { lesson: LessonNode; pathSlug: string };

/** O botão do próximo passo. Se só restam lições bloqueadas, leva ao mapa, que diz o que falta. */
export function NextLessonLink({ lesson, pathSlug }: NextLessonProps) {
  if (lesson.state === "LOCKED") return <ButtonLink to={`/trilhas/${pathSlug}`}>Ver o que falta</ButtonLink>;
  return (
    <ButtonLink to={`/licoes/${lesson.id}`}>{lesson.state === "IN_PROGRESS" ? "Continuar" : "Começar"} a lição</ButtonLink>
  );
}
