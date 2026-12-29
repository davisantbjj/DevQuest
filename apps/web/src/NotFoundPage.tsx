import { Link } from "react-router";

export function NotFoundPage() {
  return (
    <main className="mx-auto flex min-h-dvh max-w-xl flex-col items-start justify-center gap-4 px-6 text-slate-900">
      <h1 className="text-3xl font-bold">Página não encontrada</h1>
      <Link to="/" className="py-2 font-semibold text-teal-800 underline underline-offset-4">
        Voltar ao início
      </Link>
    </main>
  );
}
