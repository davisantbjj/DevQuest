import type { ComponentProps } from "react";
import { ButtonLink } from "../ui/Button.tsx";
import type { LessonNode } from "./study.ts";

type NextLessonProps = { lesson: LessonNode; pathSlug: string; variant?: ComponentProps<typeof ButtonLink>["variant"] };

/** O botão do próximo passo. Se só restam lições bloqueadas, leva ao mapa, que diz o que falta. */
export function NextLessonLink({ lesson, pathSlug, variant }: NextLessonProps) {
  if (lesson.state === "LOCKED") {
    return (
      <ButtonLink to={`/trilhas/${pathSlug}`} variant={variant}>
        Ver o que falta
      </ButtonLink>
    );
  }
  return (
    <ButtonLink to={`/licoes/${lesson.id}`} variant={variant}>
      {lesson.state === "IN_PROGRESS" ? "Continuar" : "Começar"} a lição
    </ButtonLink>
  );
}
