import { expect, type Page, test } from "@playwright/test";
import { randomUUID } from "node:crypto";

const MAIL_URL = process.env.E2E_MAIL_URL ?? "http://localhost:8025";
const PASSWORD = "uma senha comprida";

/** Lê o link de confirmação na caixa de testes (Mailpit). */
async function confirmationLink(page: Page, email: string): Promise<string> {
  let text = "";
  await expect(async () => {
    const search = await page.request.get(`${MAIL_URL}/api/v1/search`, { params: { query: `to:"${email}"` } });
    const { messages } = (await search.json()) as { messages: { ID: string }[] };
    expect(messages).toHaveLength(1);
    const message = await page.request.get(`${MAIL_URL}/api/v1/message/${messages[0]!.ID}`);
    text = ((await message.json()) as { Text: string }).Text;
  }).toPass({ timeout: 10_000 });
  return new URL(/https?:\/\/\S+/.exec(text)![0]).hash;
}

async function expectNoSidewaysScroll(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false);
}

test("do cadastro à saída", async ({ page, context }) => {
  const email = `aluno-${randomUUID()}@exemplo.com`;

  await page.goto("/");
  await page.getByRole("link", { name: "Criar conta" }).click();
  await page.getByLabel("Nome").fill("Ana Souza");
  await page.getByLabel("E-mail").fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Criar conta" }).click();
  await expect(page.getByText("Aceite os termos e a política de privacidade.")).toBeVisible();
  await expectNoSidewaysScroll(page);

  await page.getByRole("checkbox").check();
  await page.getByRole("button", { name: "Criar conta" }).click();
  await expect(page.getByRole("heading", { name: "Confira seu e-mail" })).toBeVisible();
  await expectNoSidewaysScroll(page);

  const hash = await confirmationLink(page, email);
  await page.goto(`/confirmar-email${hash}`);
  await page.getByRole("button", { name: "Confirmar meu e-mail" }).click();
  await page.getByRole("link", { name: "Entrar" }).click();

  // Só pelo teclado.
  await page.getByLabel("E-mail").focus();
  await page.keyboard.type(email);
  await page.keyboard.press("Tab");
  await page.keyboard.type(PASSWORD);
  await page.keyboard.press("Enter");
  await expect(page.getByRole("heading", { name: "Olá, Ana!" })).toBeVisible();

  const session = (await context.cookies()).find((cookie) => cookie.name === "SESSION");
  expect(session).toMatchObject({ httpOnly: true, sameSite: "Lax" });

  await page.reload();
  await expect(page.getByRole("heading", { name: "Olá, Ana!" })).toBeVisible();
  await page.goto("/painel");
  await expect(page.getByRole("heading", { name: "Você não tem acesso a esta página" })).toBeVisible();

  await page.goto("/inicio");
  await page.getByRole("button", { name: "Sair" }).click();
  await expect(page.getByRole("heading", { name: "Entrar" })).toBeVisible();
  await page.goto("/inicio");
  await expect(page.getByRole("heading", { name: "Entrar" })).toBeVisible();

  // O link do e-mail não funciona duas vezes.
  await page.goto(`/confirmar-email${hash}`);
  await page.getByRole("button", { name: "Confirmar meu e-mail" }).click();
  await expect(page.getByRole("heading", { name: "Este link não vale mais" })).toBeVisible();
});

test("senha errada não diz se a conta existe", async ({ page }) => {
  await page.goto("/entrar");
  await page.getByLabel("E-mail").fill(`ninguem-${randomUUID()}@exemplo.com`);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Entrar" }).click();
  await expect(page.getByRole("alert")).toHaveText("E-mail ou senha incorretos.");
});
