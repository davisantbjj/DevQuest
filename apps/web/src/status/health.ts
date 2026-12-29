export type SystemHealth = { api: boolean; database: boolean };

type HealthBody = { components?: { db?: { status?: string } } };

/**
 * O Actuator responde 503 quando o banco cai, com o mesmo corpo JSON. Um 502 ou 504 do proxy não traz
 * esse corpo: nesse caso é a API que não respondeu.
 */
export async function fetchHealth(signal?: AbortSignal): Promise<SystemHealth> {
  try {
    const response = await fetch("/api/actuator/health", { signal });
    const body = (await response.json()) as HealthBody;
    const database = body.components?.db?.status;
    return { api: database !== undefined, database: database === "UP" };
  } catch {
    return { api: false, database: false };
  }
}
