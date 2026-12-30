import { Link, useSearchParams } from "react-router";
import { Button, TextLink } from "../ui/Button.tsx";
import { SelectField, TextField } from "../ui/fields.tsx";
import { CARD, CARD_LINK } from "../ui/Card.tsx";
import { Icon } from "../ui/Icon.tsx";
import { Loaded } from "../ui/Loaded.tsx";
import { Page } from "../ui/Page.tsx";
import { pageFrom, Pages } from "../ui/Pages.tsx";
import { count, type Level, LEVEL_NAMES, useAreas, useJourneys, usePaths } from "./catalog.ts";
import { PathCard } from "./PathCard.tsx";

const PAGE_SIZE = 20;

export function CatalogPage() {
  return (
    <Page title="Trilhas" lead="Escolha um assunto e avance uma lição curta por vez.">
      <Journeys />
      <Paths />
    </Page>
  );
}

function Journeys() {
  const { data: journeys } = useJourneys();
  // É um atalho: enquanto não houver jornada, ou se a busca falhar, as trilhas bastam.
  if (!journeys?.length) return null;
  return (
    <section aria-labelledby="journeys-title" className="space-y-4">
      <div>
        <h2 id="journeys-title" className="text-xl font-bold">
          Jornadas
        </h2>
        <p className="text-muted">Um caminho pronto, com as trilhas na ordem certa.</p>
      </div>
      <ul className="grid gap-4 md:grid-cols-2">
        {journeys.map((journey) => (
          <li key={journey.id}>
            <Link
              to={`/jornadas/${journey.slug}`}
              className={`flex h-full items-center gap-4 p-5 sm:gap-5 ${CARD_LINK}`}
            >
              <span className="inline-flex size-14 shrink-0 items-center justify-center rounded-2xl bg-on-brand text-brand">
                <Icon name="journey" className="size-8" />
              </span>
              <span className="min-w-0 flex-1 space-y-1">
                <span className="block text-lg leading-snug font-bold break-words">{journey.title}</span>
                <span className="block text-sm text-muted">{count(journey.pathCount, "trilha", "trilhas")}</span>
                {journey.description && <span className="line-clamp-2 block break-words">{journey.description}</span>}
              </span>
              <Icon name="next" className="size-5 text-muted" />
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
  const page = pageFrom(params);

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
        className={`grid items-end gap-4 p-5 md:grid-cols-[2fr_1fr_1fr_auto] ${CARD}`}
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
            <ul className="grid gap-5 sm:grid-cols-2 xl:grid-cols-3">
              {items.map((path) => (
                <li key={path.id}>
                  <PathCard path={path} />
                </li>
              ))}
            </ul>
            <Pages page={page} totalPages={info.totalPages} onChange={goTo} />
          </>
        )}
      </Loaded>
    </section>
  );
}
