import { expect, test } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { EMAIL, expectNoSidewaysScroll, NEEDS_ADMIN, signInAsAdmin } from "./panel.ts";
import { seedJourney } from "./seed.ts";
import { createStudent, signIn } from "./student.ts";

/** Precisa do site montado (Docker ou vite preview): o npm run dev não tem service worker. */
test("baixa uma lição, estuda sem internet e conclui quando a conexão volta", async ({ page, browser, context }) => {
  test.skip(!EMAIL, NEEDS_ADMIN);
  test.slow();
  const code = randomUUID().slice(0, 8);
  const adminContext = await browser.newContext();
  const admin = await adminContext.newPage();
  await signInAsAdmin(admin);
  await seedJourney(admin, code);
  await adminContext.close();

  const email = await createStudent(page);
  await page.goto(`/jornadas/jornada-${code}`);
  await page.getByRole("link", { name: "Entrar para seguir esta jornada" }).click();
  await signIn(page, email);
  await page.getByRole("button", { name: "Seguir esta jornada" }).click();
  await page.getByRole("link", { name: "Começar a lição" }).click();
  await page.getByRole("radio", { name: "Do zero" }).check();
  await page.getByRole("button", { name: "Começar" }).click();
  await page.getByRole("button", { name: "Baixar para estudar sem internet" }).click();
  await expect(page.getByText("Lição baixada: ela abre sem internet.")).toBeVisible();
  await expectNoSidewaysScroll(page);

  // Só arquivos do site ficam no cache do navegador, nunca uma resposta da API.
  const cached = await page.evaluate(async () => {
    const urls: string[] = [];
    for (const name of await caches.keys()) {
      for (const request of await (await caches.open(name)).keys()) urls.push(new URL(request.url).pathname);
    }
    return urls;
  });
  expect(cached).toContain("/index.html");
  expect(cached.filter((path) => path.startsWith("/api"))).toEqual([]);

  // Modo avião: o app abre do zero, mostra o que foi baixado e deixa responder.
  await context.setOffline(true);
  await page.goto("/inicio");
  await expect(page.getByRole("heading", { level: 1, name: "Lições baixadas" })).toBeVisible();
  await expect(page.getByText("Você está sem internet.")).toBeVisible();
  await expectNoSidewaysScroll(page);
  await page.getByRole("link", { name: "Caixas com nome" }).click();
  await expect(page.getByRole("heading", { level: 1, name: "Caixas com nome" })).toBeVisible();
  await expect(page.getByText("int idade = 20;")).toBeVisible();
  await page.getByRole("button", { name: "Ir para as questões" }).click();
  await page.getByRole("radio", { name: "String" }).check();
  await page.getByRole("button", { name: "Responder" }).click();
  await expect(page.getByText("Resposta guardada")).toBeVisible();
  await expectNoSidewaysScroll(page);

  // Fechar o app não perde a resposta.
  await page.reload();
  await expect(page.getByRole("heading", { name: "Questão 2" })).toBeVisible();
  await page.getByLabel("Lacuna 1").fill("int");
  await page.getByLabel("Lacuna 2").fill("20");
  await page.getByRole("button", { name: "Responder" }).click();
  await page.getByRole("button", { name: "Continuar" }).click();
  const blocks = page.getByRole("list", { name: "Resposta da questão 3" }).getByRole("listitem");
  for (const [target, text] of ["int a = 1;", "a = a + 1;", "print(a);"].entries()) {
    const up = page.getByRole("button", { name: `Subir ${text}`, exact: true });
    for (let turn = 0; turn < 3; turn++) {
      if ((await blocks.nth(target).innerText()).includes(text)) break;
      await up.click();
    }
  }
  await page.getByRole("button", { name: "Responder" }).click();
  await page.getByRole("button", { name: "Continuar" }).click();
  await expect(page.getByRole("heading", { name: "Você respondeu tudo!" })).toBeVisible();
  await expectNoSidewaysScroll(page);

  await context.setOffline(false);
  await expect(page.getByRole("heading", { name: "Suas respostas foram corrigidas" })).toBeVisible();
  await expect(page.getByText("Você acertou 2 de 3.")).toBeVisible();
  await page.getByRole("button", { name: "Tentar a que falta" }).click();
  await expect(page.getByText("String guarda texto.")).toBeVisible();
  await page.getByRole("radio", { name: "int" }).check();
  await page.getByRole("button", { name: "Responder de novo" }).click();
  await page.getByRole("button", { name: "Continuar" }).click();
  await page.getByRole("button", { name: "Concluir a lição" }).click();
  await expect(page.getByRole("heading", { name: "Lição concluída!" })).toBeVisible();
  await expect(page.getByText("Nota 66%")).toBeVisible();

  // A lição concluída ainda abre para leitura, e sair da conta apaga tudo.
  await context.setOffline(true);
  await page.goto("/baixadas");
  await page.getByRole("link", { name: "Caixas com nome" }).click();
  await expect(page.getByText("Você já concluiu esta lição.")).toBeVisible();
  await context.setOffline(false);
  await page.goto("/inicio");
  await page.getByRole("button", { name: "Sair" }).click();
  await expect(page.getByRole("heading", { name: "Entrar" })).toBeVisible();
  await context.setOffline(true);
  await page.goto("/baixadas");
  await expect(page.getByText("Nenhuma lição baixada neste aparelho.")).toBeVisible();
  await context.setOffline(false);
});

test("o navegador reconhece o DevQuest como aplicativo", async ({ page }) => {
  await page.goto("/");
  const client = await page.context().newCDPSession(page);
  const { installabilityErrors } = await client.send("Page.getInstallabilityErrors");
  // A janela anônima do teste é o único impedimento.
  expect(installabilityErrors.filter(({ errorId }) => errorId !== "in-incognito")).toEqual([]);
});
