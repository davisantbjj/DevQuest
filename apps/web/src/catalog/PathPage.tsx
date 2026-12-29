import { useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { TextLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { duration, isNotFound, LEVEL_NAMES, pathSize, usePath } from "./catalog.ts";
import { CatalogFrame } from "./CatalogFrame.tsx";

/** Mapa público da trilha. O estado de cada lição para o aluno entra na parte 6. */
export function PathPage() {
  const { slug = "" } = useParams();
  const query = usePath(slug);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <CatalogFrame title={query.data?.path.title ?? "Trilha"}>
      <p>
        <TextLink to="/trilhas">Ver todas as trilhas</TextLink>
      </p>
      <Loaded query={query}>
        {({ path, prerequisites, modules }) => (
          <>
            <p className="text-muted">
              {LEVEL_NAMES[path.difficulty]} · {pathSize(path)}
            </p>
            {path.description && <p className="break-words whitespace-pre-line">{path.description}</p>}
            {prerequisites.length > 0 && (
              <section className="space-y-2 rounded-lg bg-surface p-5">
                <h2 className="font-bold">Antes desta, recomendamos</h2>
                <ul className="list-disc space-y-1 pl-5">
                  {prerequisites.map((prerequisite) => (
                    <li key={prerequisite.id}>{prerequisite.title}</li>
                  ))}
                </ul>
              </section>
            )}
            <h2 className="text-xl font-bold">O que você vai estudar</h2>
            {modules.length === 0 && <p>Os módulos desta trilha ainda estão sendo preparados.</p>}
            <ol className="space-y-6">
              {modules.map((module, index) => (
                <li key={module.id} className="space-y-3 border-t border-line pt-5">
                  <h3 className="text-lg font-bold break-words">
                    {index + 1}. {module.title}
                  </h3>
                  <ul className="space-y-2">
                    {module.units.map((unit) => (
                      <li key={unit.id} aria-label={unit.title} className="space-y-1 break-words">
                        <span className={unit.lessons.length > 0 ? "font-semibold" : ""}>{unit.title}</span>
                        {unit.lessons.length > 0 && (
                          <ul className="space-y-1 pl-4">
                            {unit.lessons.map((lesson) => (
                              <li key={lesson.id}>
                                {lesson.title}{" "}
                                <span className="text-sm text-muted">{duration(lesson.estimatedMinutes)}</span>
                              </li>
                            ))}
                          </ul>
                        )}
                      </li>
                    ))}
                  </ul>
                </li>
              ))}
            </ol>
          </>
        )}
      </Loaded>
    </CatalogFrame>
  );
}
