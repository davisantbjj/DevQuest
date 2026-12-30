import type { components } from "@devquest/api-contracts";
import type { ReactNode } from "react";
import { duration } from "../catalog/catalog.ts";
import { Icon } from "../ui/Icon.tsx";
import { LANGUAGES } from "./languages.ts";
import { CODE_BOX, Markdown } from "./Markdown.tsx";

type Schemas = components["schemas"];
export type ContentBlock = Schemas["ContentBlock"];

const TONES = {
  INFO: { label: "Saiba mais", icon: "lesson", style: "border-line bg-surface" },
  TIP: { label: "Dica", icon: "correct", style: "border-success bg-success-soft" },
  WARNING: { label: "Atenção", icon: "warning", style: "border-danger bg-danger-soft" },
} as const;

type LessonViewProps = {
  lesson: Pick<Schemas["LessonSession"], "title" | "objective" | "estimatedMinutes" | "content" | "references">;
  /** h1 quando a lição é a página inteira. */
  heading?: "h1" | "h2";
  /** As questões, que vêm entre o conteúdo e as referências. */
  children?: ReactNode;
};

/** A lição como o aluno a vê. A prévia do painel e a tela de estudo usam este mesmo componente. */
export function LessonView({ lesson, heading: Heading = "h2", children }: LessonViewProps) {
  const references = lesson.references.filter((reference) => reference.url);
  return (
    <article className="min-w-0 space-y-6">
      <header className="space-y-2">
        <Heading className="text-2xl font-extrabold tracking-tight text-balance break-words lg:text-3xl">
          {lesson.title}
        </Heading>
        <p className="text-sm text-muted">{duration(lesson.estimatedMinutes)}</p>
        {lesson.objective && <p className="text-lg break-words">{lesson.objective}</p>}
      </header>
      {lesson.content.map((block, index) => (
        // A ordem é a identidade do bloco: nada aqui guarda estado.
        <Block key={index} block={block} />
      ))}
      {children}
      {references.length > 0 && (
        <section className="space-y-2 border-t border-line pt-5">
          <h3 className="font-bold">Para saber mais</h3>
          <ul className="list-disc space-y-1 pl-6">
            {references.map((reference, index) => (
              <li key={index} className="break-words">
                {/^https?:\/\//i.test(reference.url) ? (
                  <a
                    href={reference.url}
                    target="_blank"
                    rel="noreferrer"
                    className="rounded font-semibold text-link underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
                  >
                    {reference.title || reference.url}
                  </a>
                ) : (
                  reference.title
                )}
              </li>
            ))}
          </ul>
        </section>
      )}
    </article>
  );
}

function Block({ block }: { block: ContentBlock }) {
  switch (block.type) {
    case "TEXT":
      return <Markdown>{block.markdown}</Markdown>;
    case "CODE":
      return (
        <figure className="space-y-2">
          <p className="text-sm font-semibold text-muted">{LANGUAGES[block.language] ?? block.language}</p>
          <pre tabIndex={0} className={CODE_BOX}>
            <code>{block.code}</code>
          </pre>
          <Caption>{block.caption}</Caption>
        </figure>
      );
    case "IMAGE":
      return block.url ? (
        <figure className="space-y-2">
          {/* Fundo branco: uma imagem transparente com traço escuro some no tema escuro. */}
          <img src={block.url} alt={block.altText} className="mx-auto max-h-[32rem] max-w-full rounded-lg bg-white" />
          <Caption>{block.caption}</Caption>
        </figure>
      ) : null;
    case "CALLOUT": {
      const tone = TONES[block.tone];
      return (
        <aside aria-label={tone.label} className={`space-y-2 rounded-xl border p-4 sm:p-5 ${tone.style}`}>
          <p className="flex items-center gap-2 font-bold">
            <Icon name={tone.icon} className="size-5" />
            {tone.label}
          </p>
          <Markdown>{block.markdown}</Markdown>
        </aside>
      );
    }
  }
}

function Caption({ children }: { children?: string }) {
  return children ? <figcaption className="text-sm break-words text-muted">{children}</figcaption> : null;
}
