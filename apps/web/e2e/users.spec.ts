import { expect, test } from "@playwright/test";
import { readFile } from "node:fs/promises";
import { EMAIL, expectNoSidewaysScroll, NEEDS_ADMIN, signInAsAdmin } from "./panel.ts";
import { createStudent, PASSWORD, signIn } from "./student.ts";

test("o administrador dá um papel e bloqueia, e a pessoa sai na hora", async ({ page, browser }) => {
  expect(EMAIL, NEEDS_ADMIN).toBeTruthy();
  const otherContext = await browser.newContext();
  const other = await otherContext.newPage();
  const email = await createStudent(other);
  await other.goto("/entrar");
  await signIn(other, email);
  await expect(other.getByRole("heading", { name: "Boas-vindas, Ana!" })).toBeVisible();

  await signInAsAdmin(page);
  await page.getByRole("link", { name: "Usuários" }).click();
  await page.getByLabel("Nome ou e-mail").fill(email);
  await page.getByRole("button", { name: "Buscar" }).click();
  await expect(page.getByText("1 conta", { exact: true })).toBeVisible();
  await expectNoSidewaysScroll(page);
  await page.getByRole("link", { name: "Ana Souza" }).click();
  await page.getByRole("checkbox", { name: "Editor" }).check();
  await page.getByRole("button", { name: "Salvar papéis" }).click();
  await expect(page.getByText("Papéis salvos.")).toBeVisible();
  await expectNoSidewaysScroll(page);

  // A sessão antiga caiu; a nova já entra no painel.
  await other.goto("/painel");
  await signIn(other, email);
  await expect(other.getByRole("heading", { name: "Painel" })).toBeVisible();
  await expect(other.getByRole("link", { name: "Usuários" })).toBeHidden();

  await page.getByLabel("Motivo").fill("Teste do navegador");
  await page.getByRole("button", { name: "Bloquear conta" }).click();
  await expect(page.getByRole("button", { name: "Desbloquear conta" })).toBeVisible();
  await other.reload();
  await signIn(other, email);
  await expect(other.getByRole("alert")).toHaveText("Esta conta está bloqueada.");
  await otherContext.close();

  await page.getByRole("link", { name: "Ver mudanças nesta conta" }).click();
  await expect(page.getByText("Motivo: Teste do navegador")).toBeVisible();
  await expect(page.getByText("De Aluno para Editor")).toBeVisible();
  await expectNoSidewaysScroll(page);
});

test("o aluno baixa os dados dele e exclui a conta", async ({ page }) => {
  const email = await createStudent(page);
  await page.goto("/entrar");
  await signIn(page, email);
  await page.getByRole("radio", { name: "Do zero" }).check();
  await page.getByRole("button", { name: "Começar" }).click();
  await page.getByRole("link", { name: "Ver ou mudar meu perfil" }).click();
  await page.getByRole("link", { name: "Baixar meus dados ou excluir a conta" }).click();

  const download = page.waitForEvent("download");
  await page.getByRole("button", { name: "Baixar meus dados" }).click();
  const file = await download;
  expect(file.suggestedFilename()).toBe("devquest-meus-dados.json");
  const data = JSON.parse(await readFile(await file.path(), "utf8")) as { conta: { email: string } };
  expect(data.conta.email).toBe(email);
  await expectNoSidewaysScroll(page);

  await page.getByLabel("Senha", { exact: true }).fill("senha errada mesmo");
  await page.getByLabel("Digite EXCLUIR para confirmar").fill("EXCLUIR");
  await page.getByRole("button", { name: "Excluir minha conta para sempre" }).click();
  await expect(page.getByText("Senha incorreta.")).toBeVisible();
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Excluir minha conta para sempre" }).click();
  await expect(page.getByRole("heading", { name: "Conta excluída" })).toBeVisible();

  await page.goto("/entrar");
  await signIn(page, email);
  await expect(page.getByRole("alert")).toHaveText("E-mail ou senha incorretos.");
});
