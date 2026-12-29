import { createApiClient, type Problem } from "@devquest/api-contracts";

export const api = createApiClient();

/** Erro da API. A tela decide pelo code; a mensagem já vem pronta para mostrar. */
export class ApiError extends Error {
  readonly code: string;
  readonly fields: Readonly<Record<string, string>>;

  constructor(code: string, message: string, fields: Record<string, string> = {}) {
    super(message);
    this.name = "ApiError";
    this.code = code;
    this.fields = fields;
  }
}

type Result<T> = { data?: T; error?: unknown; response: Response };

/** Devolve os dados da resposta ou lança ApiError. */
export async function unwrap<T>(request: Promise<Result<T>>): Promise<T> {
  let result: Result<T>;
  try {
    result = await request;
  } catch (cause) {
    // Pedido cancelado não é falha: o TanStack Query trata.
    if (cause instanceof DOMException && cause.name === "AbortError") throw cause;
    throw new ApiError("OFFLINE", "Não foi possível falar com o DevQuest. Verifique sua internet e tente de novo.");
  }
  if (result.response.ok) return result.data as T;
  throw toApiError(result.error, result.response);
}

function toApiError(body: unknown, response: Response): ApiError {
  // Um 502 do proxy traz HTML, não o formato de erro da API.
  const problem: Partial<Problem> = typeof body === "object" && body !== null ? body : {};
  if (!problem.code || response.status >= 500) {
    return new ApiError(problem.code ?? "UNAVAILABLE", "O DevQuest está com um problema. Tente de novo em instantes.");
  }
  if (response.status === 429) {
    return new ApiError(problem.code, `Muitas tentativas. Tente de novo em ${waitText(response)}.`);
  }
  const fields: Record<string, string> = {};
  for (const { field, message } of problem.errors ?? []) fields[field] ??= message;
  return new ApiError(problem.code, problem.detail ?? "Confira os dados e tente de novo.", fields);
}

function waitText(response: Response): string {
  const seconds = Number(response.headers.get("Retry-After")) || 60;
  if (seconds < 60) return seconds === 1 ? "1 segundo" : `${seconds} segundos`;
  const minutes = Math.ceil(seconds / 60);
  return minutes === 1 ? "1 minuto" : `${minutes} minutos`;
}
