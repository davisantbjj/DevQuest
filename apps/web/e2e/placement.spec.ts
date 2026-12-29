import { expect, type Locator, test } from "@playwright/test";
import { randomUUID } from "node:crypto";
import { EMAIL, expectNoSidewaysScroll, NEEDS_ADMIN, signInAsAdmin } from "./panel.ts";
import { seedJourney } from "./seed.ts";
import { createStudent, signIn } from "./student.ts";

const MODULES = [
  { title: "Primeiros passos", lessons: ["Caixas com nome"] },
  { title: "Decisões", lessons: ["Se e senão"] },
  { title: "Repetição", lessons: ["De novo e de novo"] },
];

/** Resolve qualquer uma das três questões do seed. */
async function solve(question: Locator) {
  if (await question.getByText("Qual tipo guarda").isVisible()) {
    await question.getByRole("radio", { name: "int", exact: true }).check();
  } else if (await question.getByText("Crie a variável").isVisible()) {
    await question.getByLabel("Lacuna 1").fill("int");
    await question.getByLabel("Lacuna 2").fill("20");
  } else {
    const blocks = question.getByRole("list", { name: /Resposta da questão/ }).getByRole("listitem");
    for (const [target, text] of ["int a = 1;", "a = a + 1;", "print(a);"].entries()) {
      for (let turn = 0; turn < 3; turn++) {
        if ((await blocks.nth(target).innerText()).includes(text)) break;
        await question.getByRole("button", { name: `Subir ${text}`, exact: true }).click();
      }
    }
  }
}

test("faz o nivelamento, começa adiantado e pula um módulo pelo teste", async ({ page, browser }) => {
  test.skip(!EMAIL, NEEDS_ADMIN);
  test.slow();
  const code = randomUUID().slice(0, 8);
  const adminContext = await browser.newContext();
  const admin = await adminContext.newPage();
  await signInAsAdmin(admin);
  await seedJourney(admin, code, MODULES);
  await adminContext.close();
  const email = await createStudent(page);
  await page.goto("/inicio");
  await signIn(page, email);
  await page.getByRole("radio", { name: "Descobrir meu nível" }).check();
  await page.getByRole("radio", { name: "Já fiz exercícios simples" }).check();
  await page.getByRole("button", { name: "Começar" }).click();

  // São três módulos: a busca começa no do meio. Dois acertos sobem, um "Não sei" desce.
  await page.getByRole("checkbox", { name: `Lógica ${code}` }).check();
  await expectNoSidewaysScroll(page);
  await page.getByRole("button", { name: "Começar o nivelamento" }).click();
  for (const number of [1, 2]) {
    await expect(page.getByRole("heading", { name: `Questão ${number}` })).toBeVisible();
    await expectNoSidewaysScroll(page);
    await solve(page.getByRole("main"));
    await page.getByRole("button", { name: "Responder" }).click();
  }
  await expect(page.getByRole("heading", { name: "Questão 3" })).toBeVisible();
  await page.getByRole("button", { name: "Não sei" }).click();

  await expect(page.getByRole("heading", { name: /Seu nível geral/ })).toBeVisible();
  await expect(page.getByText("2 de 3 módulos dominados")).toBeVisible();
  await expect(page.getByLabel(`Onde começar em Lógica ${code}`)).toContainText("Repetição (sugerido)");
  await expectNoSidewaysScroll(page);
  await page.getByLabel(`Onde começar em Lógica ${code}`).selectOption({ label: "Decisões" });
  await page.getByRole("button", { name: "Começar daqui" }).click();
  await expect(page.getByText(/1 lição foi dispensada/)).toBeVisible();
  await expectNoSidewaysScroll(page);
  await page.getByRole("link", { name: "Ir para o início" }).click();
  await expect(page.getByRole("region", { name: "Seu próximo passo" })).toContainText("Se e senão");
  await expectNoSidewaysScroll(page);

  // O teste do módulo dispensa o seguinte.
  await page.goto(`/trilhas/trilha-${code}`);
  await expect(page.getByText(/^Dispensada/)).toBeVisible();
  await expectNoSidewaysScroll(page);
  await page.getByRole("link", { name: "Fazer o teste do módulo Decisões" }).click();
  await expect(page.getByRole("heading", { name: "Teste do módulo Decisões" })).toBeVisible();
  await expectNoSidewaysScroll(page);
  const questions = page.getByRole("region", { name: /^Questão / });
  await expect(questions).toHaveCount(3);
  for (const question of await questions.all()) await solve(question);
  await page.getByRole("button", { name: "Entregar o teste" }).click();
  await expect(page.getByRole("heading", { name: "Módulo dispensado!" })).toBeVisible();
  await expect(page.getByText("Próxima lição: De novo e de novo")).toBeVisible();
  await expectNoSidewaysScroll(page);
  await page.getByRole("link", { name: "Voltar para a trilha" }).click();
  await expect(page.getByText(/^Dispensada/)).toHaveCount(2);

  // Testes não contam no desempenho: só as lições.
  await page.goto("/desempenho");
  await expect(page.getByText(/Quando você responder às questões das lições/)).toBeVisible();
  await expectNoSidewaysScroll(page);
});
