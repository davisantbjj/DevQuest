import { Link, useSearchParams } from "react-router";
import { Button, TextLink } from "../ui/Button.tsx";
import { SelectField, TextField } from "../ui/fields.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { count, type Level, LEVEL_NAMES, useAreas, useJourneys, usePaths } from "./catalog.ts";
import { CatalogFrame } from "./CatalogFrame.tsx";
import { PathCard } from "./PathCard.tsx";

const PAGE_SIZE = 20;

export function CatalogPage() {
  return (
    <CatalogFrame title="Trilhas" wide>
      <Journeys />
      <Paths />
    </CatalogFrame>
  );
}

function Journeys() {
  const { data: journeys } = useJourneys();
  // É um atalho: enquanto não houver jornada, ou se a busca falhar, as trilhas bastam.
  if (!journeys?.length) return null;
  return (
    <section aria-labelledby="journeys-title" className="space-y-4">
      <h2 id="journeys-title" className="text-xl font-bold">
        Jornadas
      </h2>
      <p className="text-muted">Um caminho pronto, com as trilhas na ordem certa.</p>
      <ul className="grid gap-4 md:grid-cols-2">
        {journeys.map((journey) => (
          <li key={journey.id}>
            <Link
              to={`/jornadas/${journey.slug}`}
              className="block h-full space-y-1.5 rounded-lg bg-surface p-5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-focus"
            >
              <span className="block text-lg font-bold break-words underline-offset-4 hover:underline">
                {journey.title}
              </span>
              <span className="block text-sm text-muted">{count(journey.pathCount, "trilha", "trilhas")}</span>
              {journey.description && <span className="block break-words">{journey.description}</span>}
            </Link>
          </li>
        ))}
      </ul>
    </section>
  );
}

/** Os filtros ficam no endereço, para o botão Voltar e os links funcionarem. */
function Paths() {
  const [params, setParams] = useSearchParams();
  const q = params.get("busca") ?? "";
  const area = params.get("area") ?? "";
  const level = params.get("nivel") ?? "";
  const page = Math.max(1, Math.trunc(Number(params.get("pagina"))) || 1);

  const { data: areas = [] } = useAreas();
  // O endereço usa nomes legíveis; um valor desconhecido é ignorado.
  const areaId = areas.find((option) => option.slug === area)?.id;
  const difficulty = level in LEVEL_NAMES ? (level as Level) : undefined;
  const paths = usePaths({
    ...(q && { q }),
    ...(areaId && { areaId }),
    ...(difficulty && { difficulty }),
    page: page - 1,
    size: PAGE_SIZE,
  });

  const goTo = (target: number) => {
    const next = new URLSearchParams(params);
    next.set("pagina", String(target));
    setParams(next);
  };

  return (
    <section aria-labelledby="paths-title" className="space-y-5">
      <h2 id="paths-title" className="text-xl font-bold">
        Todas as trilhas
      </h2>
      <form
        key={params.toString() + areas.length}
        role="search"
        className="grid items-end gap-4 md:grid-cols-[2fr_1fr_1fr_auto]"
        onSubmit={(event) => {
          event.preventDefault();
          const next = new URLSearchParams();
          for (const [name, value] of new FormData(event.currentTarget)) {
            if (String(value).trim()) next.set(name, String(value).trim());
          }
          setParams(next);
        }}
      >
        <TextField label="Buscar" name="busca" type="search" maxLength={100} defaultValue={q} />
        <SelectField
          label="Área"
          name="area"
          defaultValue={area}
          options={[
            { value: "", label: "Todas" },
            ...areas.map((option) => ({ value: option.slug, label: option.title })),
          ]}
        />
        <SelectField
          label="Nível"
          name="nivel"
          defaultValue={level}
          options={[
            { value: "", label: "Todos" },
            ...Object.entries(LEVEL_NAMES).map(([value, label]) => ({ value, label })),
          ]}
        />
        <Button type="submit">Buscar</Button>
      </form>
      <Loaded query={paths}>
        {({ items, page: info }) => (
          <>
            <p role="status" className="text-muted">
              {info.totalItems > 0 && count(info.totalItems, "trilha encontrada", "trilhas encontradas")}
              {info.totalItems === 0 && (q || areaId || difficulty) && "Nenhuma trilha combina com esses filtros."}
              {info.totalItems === 0 &&
                !(q || areaId || difficulty) &&
                "As primeiras trilhas ainda estão sendo construídas."}
            </p>
            {params.size > 0 && (
              <p>
                <TextLink to="/trilhas">Ver todas as trilhas</TextLink>
              </p>
            )}
            <ul className="grid gap-4 md:grid-cols-2">
              {items.map((path) => (
                <li key={path.id}>
                  <PathCard path={path} />
                </li>
              ))}
            </ul>
            {info.totalPages > 1 && (
              <nav aria-label="Páginas" className="flex flex-wrap items-center gap-4">
                <Button variant="secondary" pending={page <= 1} onClick={() => goTo(page - 1)}>
                  Anterior
                </Button>
                <span>
                  Página {page} de {info.totalPages}
                </span>
                <Button variant="secondary" pending={page >= info.totalPages} onClick={() => goTo(page + 1)}>
                  Próxima
                </Button>
              </nav>
            )}
          </>
        )}
      </Loaded>
    </section>
  );
}
