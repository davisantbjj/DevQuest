import { useParams } from "react-router";
import { NotFoundPage } from "../NotFoundPage.tsx";
import { TextLink } from "../ui/Button.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { isNotFound, useJourney } from "./catalog.ts";
import { CatalogFrame } from "./CatalogFrame.tsx";
import { PathCard } from "./PathCard.tsx";

export function JourneyPage() {
  const { slug = "" } = useParams();
  const query = useJourney(slug);
  if (isNotFound(query.error)) return <NotFoundPage />;
  return (
    <CatalogFrame title={query.data?.journey.title ?? "Jornada"}>
      <p>
        <TextLink to="/trilhas">Ver todas as trilhas</TextLink>
      </p>
      <Loaded query={query}>
        {({ journey, paths }) => (
          <>
            {journey.description && <p className="break-words whitespace-pre-line">{journey.description}</p>}
            <h2 className="text-xl font-bold">Trilhas, na ordem de estudo</h2>
            <ol className="space-y-4">
              {paths.map((path) => (
                <li key={path.id}>
                  <PathCard path={path} />
                </li>
              ))}
            </ol>
          </>
        )}
      </Loaded>
    </CatalogFrame>
  );
}
