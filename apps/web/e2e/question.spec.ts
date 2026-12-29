import { expect, test } from "@playwright/test";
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

test("publica uma lição com os quatro formatos de questão", async ({ page, isMobile }) => {
  test.skip(!EMAIL, NEEDS_ADMIN);
  const code = randomUUID().slice(0, 8);
  const skill = `Usar variáveis ${code}`;
  await signInAsAdmin(page);
  await createPath(page, { area: `Área ${code}`, path: `Questões ${code}`, slug: `questoes-${code}` });

  const pathUrl = page.url();
  await page.getByRole("link", { name: "Habilidades" }).click();
  await page.getByRole("link", { name: "Nova habilidade" }).click();
  await page.getByLabel("Nome").fill(skill);
  await expect(page.getByLabel("Código")).toHaveValue(`usar-variaveis-${code}`);
  await page.getByLabel("Área").selectOption(`Área ${code}`);
  await page.getByRole("button", { name: "Salvar habilidade" }).click();
  await expect(page.getByRole("link", { name: skill })).toBeVisible();
  await expectNoSidewaysScroll(page);

  await page.goto(pathUrl);
  await page.getByLabel("Novo módulo", { exact: true }).fill("Começo");
  await page.keyboard.press("Enter");
  await page.getByLabel("Nova unidade em Começo", { exact: true }).fill("Valores");
  await page.keyboard.press("Enter");
  await addLesson(page, "Valores", "Variáveis");
  await page.getByRole("link", { name: "Variáveis", exact: true }).click();
  await page.getByLabel("Objetivo").fill("Guardar um valor.");
  await page
    .getByRole("group", { name: "Acrescentar bloco" })
    .getByRole("button", { name: "Texto" })
    .click();
  await page.keyboard.type("Uma variável é uma caixa com nome.");

  const add = page.getByRole("group", { name: "Acrescentar questão" });
  const question = (number: number) => page.getByRole("form", { name: "Lição" }).getByRole("group", { name: `Questão ${number}:` });

  await add.getByRole("button", { name: "Uma resposta certa" }).click();
  await page.keyboard.type("Qual tipo guarda um número inteiro?");
  // Sem o gabarito, a lição não vai para a revisão, e o foco vai para o que falta.
  await page.getByRole("button", { name: "Enviar para revisão" }).click();
  const single = question(1);
  await expect(single.getByText("Marque a resposta certa.")).toBeVisible();
  await single.getByLabel("Alternativa 1", { exact: true }).fill("`int`");
  await single.getByLabel("Alternativa 2", { exact: true }).fill("`String`");
  await single.getByLabel("Alternativa 3", { exact: true }).fill("`boolean`");
  await single.getByLabel("Comentário da alternativa 2 (opcional)").fill("`String` guarda texto.");
  await single.getByLabel("A alternativa 1 está certa").check();
  await single.getByLabel("Dica (opcional)").fill("O nome vem de *integer*.");
  await single.getByLabel("Explicação").fill("`int` é a abreviação de *integer*, inteiro em inglês.");
  await single.getByLabel("Habilidades (opcional)").selectOption(skill);

  await add.getByRole("button", { name: "Várias respostas certas" }).click();
  await page.keyboard.type("Quais nomes de variável são válidos?");
  const multiple = question(2);
  await multiple.getByLabel("Alternativa 1", { exact: true }).fill("`idade`");
  await multiple.getByLabel("Alternativa 2", { exact: true }).fill("`2nome`");
  await multiple.getByLabel("Alternativa 3", { exact: true }).fill("`nome2`");
  await multiple.getByLabel("A alternativa 1 está certa").check();
  await multiple.getByLabel("A alternativa 3 está certa").check();
  await multiple.getByLabel("Explicação").fill("Um nome não pode começar com número.");

  await add.getByRole("button", { name: "Preencher lacunas" }).click();
  await page.keyboard.type("Crie a variável `idade` com o valor 20.");
  const blank = question(3);
  const template = blank.getByLabel("Texto com lacunas");
  await blank.getByRole("button", { name: "Inserir lacuna" }).click();
  await expect(template).toBeFocused();
  await page.keyboard.type(" idade = ");
  await blank.getByRole("button", { name: "Inserir lacuna" }).click();
  await expect(template).toHaveValue("{{1}} idade = {{2}}");
  await page.keyboard.type(";");
  await expect(template).toHaveValue("{{1}} idade = {{2}};");
  await blank.getByLabel("Respostas aceitas na lacuna 1").fill("int\nlong");
  await blank.getByLabel("Respostas aceitas na lacuna 2").fill("20");
  await blank.getByLabel("Explicação").fill("Primeiro o tipo, depois o nome e o valor.");

  await add.getByRole("button", { name: "Ordenar blocos" }).click();
  await page.keyboard.type("Ponha o programa em ordem: ele mostra a soma.");
  const order = question(4);
  await order.getByLabel("Linguagem").selectOption("Java");
  const blocks = ["int a = 1;", "int b = 2;", "System.out.println(a + b);"];
  for (const [index, block] of blocks.entries()) {
    await order.getByRole("textbox", { name: `Bloco de ordenar ${index + 1}` }).fill(block);
  }
  await order.getByRole("button", { name: "Aceitar também outra ordem" }).click();
  await order.getByRole("button", { name: "Descer int a = 1;" }).click();
  await order.getByLabel("Explicação").fill("As variáveis precisam existir antes da soma.");
  await page.getByRole("button", { name: "Salvar rascunho" }).click();
  await expect(page.getByText("Rascunho salvo.")).toBeVisible();
  await expectNoSidewaysScroll(page);

  // Recarregada, a prévia mostra o que veio do banco, e dá para experimentar cada resposta.
  await page.reload();
  if (isMobile) await page.getByRole("button", { name: "Ver prévia" }).click();
  const lesson = page.getByRole("article");
  const preview = (number: number) => lesson.getByRole("region", { name: `Questão ${number}`, exact: true });
  await preview(1).getByRole("radio", { name: "int", exact: true }).check();
  await expect(preview(1).getByText("String guarda texto.")).toBeVisible();
  await expect(preview(1).getByText(skill)).toBeVisible();
  await preview(2).getByRole("checkbox", { name: "idade" }).check();
  await preview(2).getByRole("checkbox", { name: "nome2" }).check();
  await expect(preview(2).getByRole("checkbox", { name: "idade" })).toBeChecked();
  await preview(3).getByLabel("Lacuna 1").fill("int");
  await expect(preview(3).getByText("long")).toBeVisible();
  const last = preview(4).getByRole("list", { name: "Resposta da questão 4" }).getByRole("listitem").last();
  const text = await last.innerText();
  await last.getByRole("button", { name: /^Subir/ }).click();
  await expect(last).not.toHaveText(text, { useInnerText: true });
  await expectNoSidewaysScroll(page);
  if (isMobile) await page.getByRole("button", { name: "Escrever" }).click();

  await publishFromDraft(page);
  await expect(preview(4).getByText("As variáveis precisam existir antes da soma.")).toBeVisible();

  // A versão nova nasce com as mesmas questões.
  await page.getByRole("button", { name: "Criar nova versão" }).click();
  await expect(question(4).getByRole("textbox", { name: "Bloco de ordenar 3" })).toHaveValue("System.out.println(a + b);");
});
