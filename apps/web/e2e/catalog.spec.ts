import { expect, type Page, test } from "@playwright/test";
import { randomUUID } from "node:crypto";

const EMAIL = process.env.ADMIN_EMAIL ?? "";
const PASSWORD = process.env.ADMIN_PASSWORD ?? "";

async function expectNoSidewaysScroll(page: Page) {
  expect(await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth)).toBe(false);
}

async function signInAsAdmin(page: Page) {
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

test("monta uma trilha só pelo painel e o visitante a encontra", async ({ page, browser, isMobile }) => {
  test.skip(!EMAIL, "Defina ADMIN_EMAIL e ADMIN_PASSWORD, os mesmos usados para subir a API.");
  const code = randomUUID().slice(0, 8);
  const area = `Programação ${code}`;
  const path = `Lógica ${code}`;
  const slug = `logica-${code}`;
  const unitsOf = (module: string) =>
    page.getByRole("listitem", { name: module, exact: true }).getByRole("listitem");
  const add = async (field: string, title: string) => {
    await page.getByLabel(field, { exact: true }).fill(title);
    await page.keyboard.press("Enter");
    await expect(page.getByRole("listitem", { name: title, exact: true })).toBeVisible();
  };

  await signInAsAdmin(page);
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

  await add("Novo módulo", "Primeiros passos");
  await add("Novo módulo", "Decisões");
  await add("Nova unidade em Primeiros passos", "Variáveis");
  await add("Nova unidade em Primeiros passos", "Contas");
  await expectNoSidewaysScroll(page);

  // Pelo teclado: a unidade desce e passa para o módulo seguinte.
  const down = page.getByRole("button", { name: "Mover Contas para baixo" });
  await down.focus();
  await page.keyboard.press("Enter");
  await expect(unitsOf("Decisões")).toHaveText([/Contas/]);
  await expect(down).toBeFocused();

  if (!isMobile) {
    // Arrastando pela alça, de volta para antes de Variáveis.
    const saved = page.waitForResponse((response) => response.url().endsWith("/structure"));
    await page
      .locator('[data-handle="Contas"]')
      .dragTo(page.getByRole("listitem", { name: "Variáveis", exact: true }), { targetPosition: { x: 40, y: 4 } });
    expect((await saved).status()).toBe(200);
    await expect(unitsOf("Primeiros passos")).toHaveText([/Contas/, /Variáveis/]);
  }
  const order = isMobile ? ["Variáveis"] : ["Contas", "Variáveis"];

  const visitorContext = await browser.newContext();
  const visitor = await visitorContext.newPage();
  await visitor.goto(`/trilhas/${slug}`);
  await expect(visitor.getByRole("heading", { name: "Página não encontrada" })).toBeVisible();

  await page.getByRole("button", { name: "Publicar" }).click();
  await expect(page.getByRole("link", { name: "Ver como visitante" })).toBeVisible();

  await visitor.goto("/");
  await visitor.getByRole("link", { name: "Ver as trilhas" }).click();
  await visitor.getByLabel("Buscar").fill(`logica ${code}`);
  await visitor.getByRole("button", { name: "Buscar" }).click();
  await visitor.getByRole("link", { name: path }).click();
  await expect(visitor.getByRole("heading", { name: path })).toBeVisible();
  const firstModule = visitor.getByRole("listitem").filter({ has: visitor.getByRole("heading", { name: /1\. / }) });
  await expect(firstModule.getByRole("listitem")).toHaveText(order);
  await expectNoSidewaysScroll(visitor);
  await visitorContext.close();

  await page.getByRole("button", { name: "Arquivar" }).click();
  await expect(page.getByRole("button", { name: "Arquivar" })).toHaveCount(0);
  await page.goto(`/trilhas/${slug}`);
  await expect(page.getByRole("heading", { name: "Página não encontrada" })).toBeVisible();
});
