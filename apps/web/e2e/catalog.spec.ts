import { expect, test } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { addLesson, createPath, EMAIL, expectNoSidewaysScroll, NEEDS_ADMIN, publishFromDraft, signInAsAdmin } from "./panel.ts";

test("monta uma trilha só pelo painel e o visitante a encontra", async ({ page, browser, isMobile }) => {
  test.skip(!EMAIL, NEEDS_ADMIN);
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
  await createPath(page, { area, path, slug });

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
    // Arrastando pela alça, de volta para antes de Variáveis. A janela alta mostra a árvore inteira: o dragTo do
    // Playwright solta no lugar errado quando precisa rolar a página no meio do caminho.
    await page.setViewportSize({ width: 1280, height: 1600 });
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

  // Sem lição no ar, a trilha não pode ser publicada.
  await page.getByRole("button", { name: "Publicar" }).click();
  await expect(page.getByRole("alert")).toContainText("Publique ao menos uma lição");
  await addLesson(page, "Variáveis", "Caixas com nome");
  await page.getByRole("link", { name: "Caixas com nome" }).click();
  await page.getByLabel("Objetivo").fill("Guardar um valor");
  await page.getByRole("button", { name: "Texto", exact: true }).click();
  await page.getByLabel("Texto", { exact: true }).fill("Uma variável guarda um valor.");
  await publishFromDraft(page);
  await page.getByRole("link", { name: `Voltar para ${path}` }).click();
  await page.getByRole("button", { name: "Publicar" }).click();
  await expect(page.getByRole("link", { name: "Ver como visitante" })).toBeVisible();

  await visitor.goto("/");
  await visitor.getByRole("link", { name: "Ver as trilhas" }).click();
  await visitor.getByLabel("Buscar").fill(`logica ${code}`);
  await visitor.getByRole("button", { name: "Buscar" }).click();
  await visitor.getByRole("link", { name: path }).click();
  await expect(visitor.getByRole("heading", { name: path })).toBeVisible();
  const firstModule = visitor.getByRole("listitem").filter({ has: visitor.getByRole("heading", { name: /1\. / }) });
  for (const unit of order) {
    await expect(firstModule.getByRole("listitem", { name: unit, exact: true })).toBeVisible();
  }
  await expect(firstModule.getByRole("listitem", { name: "Variáveis", exact: true })).toContainText("Caixas com nome 5 min");
  await expectNoSidewaysScroll(visitor);
  await visitorContext.close();

  await page.getByRole("button", { name: "Arquivar" }).click();
  await expect(page.getByRole("button", { name: "Arquivar" })).toHaveCount(0);
  await page.goto(`/trilhas/${slug}`);
  await expect(page.getByRole("heading", { name: "Página não encontrada" })).toBeVisible();
});
