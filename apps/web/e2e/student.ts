import { expect, type Page } from "@playwright/test";
import { randomUUID } from "node:crypto";

const MAIL_URL = process.env.E2E_MAIL_URL ?? "http://localhost:8025";
export const PASSWORD = "uma senha comprida";

/** Lê o token do link no e-mail mais novo da caixa de testes (Mailpit). */
export async function newestLink(page: Page, email: string, expectedMessages: number): Promise<string> {
  let text = "";
  await expect(async () => {
    const search = await page.request.get(`${MAIL_URL}/api/v1/search`, { params: { query: `to:"${email}"` } });
    const { messages } = (await search.json()) as { messages: { ID: string }[] };
    expect(messages).toHaveLength(expectedMessages);
    const message = await page.request.get(`${MAIL_URL}/api/v1/message/${messages[0]!.ID}`);
    text = ((await message.json()) as { Text: string }).Text;
  }).toPass({ timeout: 10_000 });
  return new URL(/https?:\/\/\S+/.exec(text)![0]).hash;
}

export async function signIn(page: Page, email: string) {
  await page.getByLabel("E-mail").fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Entrar" }).click();
}

/** Usa um item do menu. No celular, alguns ficam atrás do botão "Mais". */
export async function fromMenu(page: Page, name: string, role: "link" | "button" = "link") {
  const item = page.getByRole("navigation").getByRole(role, { name, exact: true });
  const more = page.getByRole("button", { name: "Mais", exact: true });
  await expect(item.or(more).first()).toBeVisible();
  if (!(await item.isVisible())) await more.click();
  await item.click();
}

/** Conta nova e confirmada, ainda sem a configuração inicial. */
export async function createStudent(page: Page): Promise<string> {
  const email = `aluno-${randomUUID()}@exemplo.com`;
  await page.goto("/cadastro");
  await page.getByLabel("Nome").fill("Ana Souza");
  await page.getByLabel("E-mail").fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("checkbox").check();
  await page.getByRole("button", { name: "Criar conta" }).click();
  await expect(page.getByRole("heading", { name: "Confira seu e-mail" })).toBeVisible();
  await page.goto(`/confirmar-email${await newestLink(page, email, 1)}`);
  await page.getByRole("button", { name: "Confirmar meu e-mail" }).click();
  await expect(page.getByRole("link", { name: "Entrar" })).toBeVisible();
  return email;
}
