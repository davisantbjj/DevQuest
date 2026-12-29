import { Button } from "./Button.tsx";

type PagesProps = { page: number; totalPages: number; onChange: (page: number) => void };

/** Anterior e próxima. A primeira página é a 1; com uma página só, não aparece. */
export function Pages({ page, totalPages, onChange }: PagesProps) {
  if (totalPages <= 1) return null;
  return (
    <nav aria-label="Páginas" className="flex flex-wrap items-center gap-4">
      <Button variant="secondary" pending={page <= 1} onClick={() => onChange(page - 1)}>
        Anterior
      </Button>
      <span>
        Página {page} de {totalPages}
      </span>
      <Button variant="secondary" pending={page >= totalPages} onClick={() => onChange(page + 1)}>
        Próxima
      </Button>
    </nav>
  );
}

/** Lê a página do endereço (?pagina=2). */
export function pageFrom(params: URLSearchParams): number {
  return Math.max(1, Math.trunc(Number(params.get("pagina"))) || 1);
}
