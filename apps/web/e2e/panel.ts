import { expect, type Page } from "@playwright/test";

export const EMAIL = process.env.ADMIN_EMAIL ?? "";
const PASSWORD = process.env.ADMIN_PASSWORD ?? "";

export async function expectNoSidewaysScroll(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false);
}

export async function signInAsAdmin(page: Page) {
  await page.goto("/painel");
  await page.getByLabel("E-mail").fill(EMAIL);
  await page.getByLabel("Senha", { exact: true }).fill(PASSWORD);
  await page.getByRole("button", { name: "Entrar" }).click();
  const accept = page.getByRole("button", { name: "Li e aceito" });
  const panel = page.getByRole("heading", { name: "Painel" });
  await expect(accept.or(panel)).toBeVisible();
  if (await accept.isVisible()) await accept.click();
  await expect(panel).toBeVisible();
}

export const NEEDS_ADMIN = "Defina ADMIN_EMAIL e ADMIN_PASSWORD, os mesmos usados para subir a API.";

/** Área publicada e trilha em rascunho, criadas pela tela. Termina na página da trilha. */
export async function createPath(page: Page, { area, path, slug }: { area: string; path: string; slug: string }) {
  await page.getByRole("link", { name: "Áreas" }).click();
  await page.getByRole("link", { name: "Nova área" }).click();
  await page.getByLabel("Título").fill(area);
  await page.getByLabel("Situação").selectOption("Publicada");
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Salvar área" }).click();
  await expect(page.getByRole("link", { name: area })).toBeVisible();

  await page.getByRole("link", { name: "Trilhas", exact: true }).click();
  await page.getByRole("link", { name: "Nova trilha" }).click();
  await page.getByLabel("Título").fill(path);
  await expect(page.getByLabel("Endereço")).toHaveValue(slug);
  await page.getByLabel("Área").selectOption(area);
  await page.getByRole("button", { name: "Criar trilha" }).click();
  await expect(page.getByRole("heading", { name: path })).toBeVisible();
}

export async function addLesson(page: Page, unit: string, title: string) {
  await page.getByRole("button", { name: `Nova lição em ${unit}`, exact: true }).click();
  await page.getByLabel(`Título da nova lição em ${unit}`).fill(title);
  await page.keyboard.press("Enter");
  await expect(page.getByRole("link", { name: title, exact: true })).toBeVisible();
}

/** Com o rascunho aberto e preenchido: envia, aprova nas duas revisões e publica. */
export async function publishFromDraft(page: Page) {
  await page.getByRole("button", { name: "Enviar para revisão" }).click();
  for (const stage of ["Revisão técnica", "Revisão pedagógica"]) {
    await expect(page.getByRole("heading", { name: stage })).toBeVisible();
    await page.getByRole("button", { name: "Aprovar" }).click();
  }
  await page.getByRole("button", { name: "Publicar lição" }).click();
  await expect(page.getByRole("button", { name: "Criar nova versão" })).toBeVisible();
}
