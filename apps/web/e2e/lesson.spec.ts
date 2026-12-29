import { expect, type Page, test } from "@playwright/test";
import { randomUUID } from "node:crypto";
import {
  addLesson,
  createPath,
  EMAIL,
  expectNoSidewaysScroll,
  NEEDS_ADMIN,
  publishFromDraft,
  signInAsAdmin,
} from "./panel.ts";

// Um PNG de verdade, de um ponto só.
const PNG = Buffer.from(
  "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==",
  "base64",
);

async function save(page: Page) {
  await page.getByRole("button", { name: "Salvar rascunho" }).click();
  await expect(page.getByText("Rascunho salvo.")).toBeVisible();
}

test("escreve, revisa, publica e corrige uma lição só pelo painel", async ({ page, browser, isMobile }) => {
  test.skip(!EMAIL, NEEDS_ADMIN);
  const code = randomUUID().slice(0, 8);
  const slug = `licoes-${code}`;
  const path = `Lições ${code}`;
  await signInAsAdmin(page);
  await createPath(page, { area: `Área ${code}`, path, slug });
  for (const [field, title] of [
    ["Novo módulo", "Começo"],
    ["Nova unidade em Começo", "Valores"],
  ] as const) {
    await page.getByLabel(field, { exact: true }).fill(title);
    await page.keyboard.press("Enter");
    await expect(page.getByRole("listitem", { name: title, exact: true })).toBeVisible();
  }
  await addLesson(page, "Valores", "Variáveis");
  await expectNoSidewaysScroll(page);
  await page.getByRole("link", { name: "Variáveis", exact: true }).click();

  // Vazia, ela não vai para a revisão, e o primeiro campo que falta recebe o foco.
  await page.getByRole("button", { name: "Enviar para revisão" }).click();
  await expect(page.getByLabel("Objetivo")).toBeFocused();
  await page.keyboard.type("Guardar um valor e usar depois.");

  const add = page.getByRole("group", { name: "Acrescentar bloco" });
  await add.getByRole("button", { name: "Texto" }).click();
  await page.keyboard.type("Uma variável é uma **caixa** com nome.");
  await add.getByRole("button", { name: "Código" }).click();
  await page.getByLabel("Linguagem").selectOption("Java");
  await page
    .getByLabel("Código", { exact: true })
    .fill('String mensagem = "Uma linha bem comprida, para o código precisar rolar para o lado no celular";');
  await add.getByRole("button", { name: "Imagem" }).click();
  await page
    .getByLabel("Imagem", { exact: true })
    .setInputFiles({ name: "caixa.png", mimeType: "image/png", buffer: PNG });
  await page.getByLabel("Texto alternativo").fill("Uma caixa com etiqueta");
  await page.getByLabel("Autoria e licença (opcional)").fill("Desenho: Ana, CC BY");
  await page.getByRole("button", { name: "Enviar imagem" }).click();
  await expect(page.getByLabel("Legenda (opcional)").last()).toHaveValue("Desenho: Ana, CC BY");
  await save(page);
  await expectNoSidewaysScroll(page);

  if (isMobile) await page.getByRole("button", { name: "Ver prévia" }).click();
  const lesson = page.getByRole("article");
  const image = lesson.getByRole("img", { name: "Uma caixa com etiqueta" });
  await expect(image).toBeVisible();
  // A imagem veio mesmo do servidor, e não só o endereço dela.
  await expect.poll(() => image.evaluate((node: HTMLImageElement) => node.naturalWidth)).toBe(1);
  await expect(lesson.getByText("caixa", { exact: true })).toBeVisible();
  await expectNoSidewaysScroll(page);

  // Ida e volta pela fila de revisão.
  await page.getByRole("button", { name: "Enviar para revisão" }).click();
  await page.getByRole("link", { name: "Revisão", exact: true }).click();
  await page.getByRole("listitem").filter({ hasText: path }).getByRole("link", { name: "Variáveis" }).click();
  await page.getByLabel("Comentário").fill("Falta dizer o que é um tipo.");
  await page.getByRole("button", { name: "Pedir mudanças" }).click();
  await expect(page.getByText("Falta dizer o que é um tipo.").first()).toBeVisible();
  await publishFromDraft(page);

  // Corrigir cria a versão 2, e a 1 continua no ar até a troca.
  await page.getByRole("button", { name: "Criar nova versão" }).click();
  await page.getByLabel("Título").fill("Variáveis e tipos");
  await save(page);
  await page.getByRole("link", { name: `Voltar para ${path}` }).click();
  await page.getByRole("button", { name: "Publicar" }).click();
  await expect(page.getByRole("link", { name: "Ver como visitante" })).toBeVisible();
  const visitorContext = await browser.newContext();
  const visitor = await visitorContext.newPage();
  await visitor.goto(`/trilhas/${slug}`);
  await expect(visitor.getByText("Variáveis 5 min")).toBeVisible();
  await expect(visitor.getByText("1 lição, 5 min")).toBeVisible();

  await page.getByRole("link", { name: "Variáveis e tipos" }).click();
  await publishFromDraft(page);
  await visitor.reload();
  await expect(visitor.getByText("Variáveis e tipos 5 min")).toBeVisible();

  await page.getByRole("button", { name: "Arquivar lição" }).click();
  await page.getByRole("button", { name: "Sim, arquivar" }).click();
  await expect(page.getByText("Esta lição está fora do ar.")).toBeVisible();
  await visitor.reload();
  await expect(visitor.getByText("Lições em breve")).toBeVisible();
  await visitorContext.close();
});
