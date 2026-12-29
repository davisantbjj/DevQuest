import { expect, type Page, test } from "@playwright/test";
import { randomUUID } from "node:crypto";

const MAIL_URL = process.env.E2E_MAIL_URL ?? "http://localhost:8025";
const PASSWORD = "uma senha comprida";

/** Lê o token do link no e-mail mais novo da caixa de testes (Mailpit). */
async function newestLink(page: Page, email: string, expectedMessages: number): Promise<string> {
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

  const hash = await newestLink(page, email, 1);
  await page.goto(`/confirmar-email${hash}`);
  await page.getByRole("button", { name: "Confirmar meu e-mail" }).click();
  await page.getByRole("link", { name: "Entrar" }).click();

  // Só pelo teclado.
  await page.getByLabel("E-mail").focus();
  await page.keyboard.type(email);
  await page.keyboard.press("Tab");
  await page.keyboard.type(PASSWORD);
  await page.keyboard.press("Enter");

  await expect(page.getByRole("heading", { name: "Boas-vindas, Ana!" })).toBeVisible();
  await page.getByRole("button", { name: "Começar" }).click();
  await expect(page.getByText("Escolha uma opção.").first()).toBeVisible();
  await page.getByRole("radio", { name: "Descobrir meu nível" }).check();
  await page.getByRole("radio", { name: "Já fiz exercícios simples" }).check();
  await page.getByRole("checkbox", { name: "Conseguir estágio ou emprego" }).check();
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Começar" }).click();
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

test("recuperar a senha derruba o outro aparelho", async ({ page, browser }) => {
  const email = `aluno-${randomUUID()}@exemplo.com`;
  const newPassword = "outra senha comprida";
  const signIn = async (target: Page, password: string) => {
    await target.goto("/entrar");
    await target.getByLabel("E-mail").fill(email);
    await target.getByLabel("Senha", { exact: true }).fill(password);
    await target.getByRole("button", { name: "Entrar" }).click();
  };

  await page.goto("/cadastro");
  await page.getByLabel("Nome").fill("Ana Souza");
  await page.getByLabel("E-mail").fill(email);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("checkbox").check();
  await page.getByRole("button", { name: "Criar conta" }).click();
  await page.goto(`/confirmar-email${await newestLink(page, email, 1)}`);
  await page.getByRole("button", { name: "Confirmar meu e-mail" }).click();
  await expect(page.getByRole("heading", { name: "E-mail confirmado" })).toBeVisible();

  const otherContext = await browser.newContext();
  const other = await otherContext.newPage();
  await signIn(other, PASSWORD);
  await other.getByRole("radio", { name: "Do zero" }).check();
  await other.getByRole("button", { name: "Começar" }).click();
  await expect(other.getByRole("heading", { name: "Olá, Ana!" })).toBeVisible();

  await page.goto("/entrar");
  await page.getByRole("link", { name: "Esqueci minha senha" }).click();
  // A tela de entrar também tem o campo "E-mail": sem esperar, o teste pode preencher o da tela que está saindo.
  await expect(page.getByRole("heading", { name: "Recuperar senha" })).toBeVisible();
  await page.getByLabel("E-mail").fill(email);
  await page.getByRole("button", { name: "Enviar link" }).click();
  await expect(page.getByRole("heading", { name: "Confira seu e-mail" })).toBeVisible();
  await page.goto(`/nova-senha${await newestLink(page, email, 2)}`);
  await page.getByLabel("Nova senha").fill(newPassword);
  await page.getByRole("button", { name: "Salvar nova senha" }).click();
  await expect(page.getByRole("heading", { name: "Senha trocada" })).toBeVisible();

  await other.reload();
  await expect(other.getByRole("heading", { name: "Entrar" })).toBeVisible();
  await otherContext.close();

  await signIn(page, newPassword);
  await expect(page.getByRole("heading", { name: "Olá, Ana!" })).toBeVisible();
  await page.getByRole("link", { name: "Ver ou mudar meu perfil" }).click();
  await expect(page.getByRole("radio", { name: "Do zero" })).toBeChecked();
  await expectNoSidewaysScroll(page);
});

test("senha errada não diz se a conta existe", async ({ page }) => {
  await page.goto("/entrar");
  await page.getByLabel("E-mail").fill(`ninguem-${randomUUID()}@exemplo.com`);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Entrar" }).click();
  await expect(page.getByRole("alert")).toHaveText("E-mail ou senha incorretos.");
});
