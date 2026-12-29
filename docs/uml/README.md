# Diagramas UML do DevQuest

- [Histórias de usuário](historias.md)
- [Casos de uso](casos-de-uso.md)

Os arquivos `.puml` são a fonte, e os `.svg` são gerados a partir deles. Para gerar de novo com o [PlantUML](https://plantuml.com):

```
java -jar plantuml.jar -tsvg antes-mvp/*.puml depois-do-mvp/*.puml
```

## Antes: MVP (partes 0 a 13)

### Atores e áreas do DevQuest (MVP)

Quando codar: parte 1 a 12.

![Atores e áreas do DevQuest (MVP)](antes-mvp/01-casos-de-uso-atores.svg)

### Casos de uso: conta e perfil

Quando codar: parte 1, 2 e 12.

![Casos de uso: conta e perfil](antes-mvp/02-casos-de-uso-conta.svg)

### Casos de uso: estudo e progresso

Quando codar: parte 3 e 6 a 11.

![Casos de uso: estudo e progresso](antes-mvp/03-casos-de-uso-estudo.svg)

### Casos de uso: painel

Quando codar: parte 3, 4, 5 e 12.

![Casos de uso: painel](antes-mvp/04-casos-de-uso-painel.svg)

### Classes: conta e perfil (identity)

Quando codar: parte 1 e 2.

![Classes: conta e perfil (identity)](antes-mvp/05-classes-conta.svg)

### Classes: catálogo (content)

Quando codar: parte 3.

![Classes: catálogo (content)](antes-mvp/06-classes-catalogo.svg)

### Classes: lição, revisão editorial e questões (content)

Quando codar: parte 4 e 5.

![Classes: lição, revisão editorial e questões (content)](antes-mvp/07-classes-licao.svg)

### Classes: estudo e progresso (assessment e progress)

Quando codar: parte 6 e 7.

![Classes: estudo e progresso (assessment e progress)](antes-mvp/08-classes-estudo.svg)

### Classes: nivelamento e teste de módulo (assessment)

Quando codar: parte 10.

![Classes: nivelamento e teste de módulo (assessment)](antes-mvp/09-classes-nivelamento.svg)

### Classes: XP, nível, sequência e conquistas (gamification)

Quando codar: parte 7 e 8.

![Classes: XP, nível, sequência e conquistas (gamification)](antes-mvp/10-classes-gamificacao.svg)

### Classes: missões, revisão e auditoria

Quando codar: parte 9 (auditoria: 3).

![Classes: missões, revisão e auditoria](antes-mvp/11-classes-missoes-revisao.svg)

### Sequência: criar conta e confirmar e-mail (UC01, UC02)

Quando codar: parte 1.

![Sequência: criar conta e confirmar e-mail (UC01, UC02)](antes-mvp/12-sequencia-cadastro.svg)

### Sequência: entrar com Google (UC04)

Quando codar: parte 2.

![Sequência: entrar com Google (UC04)](antes-mvp/13-sequencia-google.svg)

### Sequência: estudar e responder (UC16, UC17)

Quando codar: parte 6 (agenda de revisão: 9).

![Sequência: estudar e responder (UC16, UC17)](antes-mvp/14-sequencia-responder.svg)

### Sequência: concluir a lição e ganhar XP (UC18)

Quando codar: parte 7 (sequência: 8; missões: 9).

![Sequência: concluir a lição e ganhar XP (UC18)](antes-mvp/15-sequencia-concluir.svg)

### Sequência: nivelamento geral (UC13)

Quando codar: parte 10.

![Sequência: nivelamento geral (UC13)](antes-mvp/16-sequencia-nivelamento.svg)

### Sequência: estudar sem internet (UC24)

Quando codar: parte 11.

![Sequência: estudar sem internet (UC24)](antes-mvp/17-sequencia-offline.svg)

### Estados: versão da lição (LessonVersion.status)

Quando codar: parte 4.

![Estados: versão da lição (LessonVersion.status)](antes-mvp/18-estados-licao-editorial.svg)

### Estados: lição para o aluno (LessonNode.state)

Quando codar: parte 6 e 7 (dispensa: 10).

![Estados: lição para o aluno (LessonNode.state)](antes-mvp/19-estados-licao-aluno.svg)

### Estados: conta (User.status)

Quando codar: parte 1, 2 e 12.

![Estados: conta (User.status)](antes-mvp/20-estados-conta.svg)

### Estados: questão na revisão espaçada (ReviewItem)

Quando codar: parte 9.

![Estados: questão na revisão espaçada (ReviewItem)](antes-mvp/21-estados-revisao.svg)

### Atividades: entrada do aluno (UC07, UC13, UC14, UC15)

Quando codar: parte 2, 6 e 10.

![Atividades: entrada do aluno (UC07, UC13, UC14, UC15)](antes-mvp/22-atividades-entrada.svg)

### Atividades: do rascunho à lição publicada (UC28 a UC32)

Quando codar: parte 4 e 5.

![Atividades: do rascunho à lição publicada (UC28 a UC32)](antes-mvp/23-atividades-editorial.svg)

### Pacotes: módulos do backend e dependências

Quando codar: parte 0 em diante.

![Pacotes: módulos do backend e dependências](antes-mvp/24-pacotes.svg)

### Componentes do MVP

Quando codar: parte 0 em diante.

![Componentes do MVP](antes-mvp/25-componentes.svg)

### Implantação do MVP em produção

Quando codar: parte 13 (homologação: 7).

![Implantação do MVP em produção](antes-mvp/26-implantacao.svg)

## Depois do MVP (partes 14 a 21)

### Depois do MVP: laboratório e projetos (partes 14 a 18)

Quando codar: parte 14 a 16 e 18.

![Depois do MVP: laboratório e projetos (partes 14 a 18)](depois-do-mvp/01-casos-de-uso-laboratorio.svg)

### Depois do MVP: ranking, turmas, planos e tutora (partes 19 a 21)

Quando codar: parte 19 a 21.

![Depois do MVP: ranking, turmas, planos e tutora (partes 19 a 21)](depois-do-mvp/02-casos-de-uso-comunidade.svg)

### Proposta de classes: laboratório e explicação de erros (partes 14 e 15)

Quando codar: parte 14 e 15.

![Proposta de classes: laboratório e explicação de erros (partes 14 e 15)](depois-do-mvp/03-classes-laboratorio.svg)

### Depois do MVP: corrigir código do aluno (UC38, UC39; partes 14 e 15)

Quando codar: parte 14 e 15.

![Depois do MVP: corrigir código do aluno (UC38, UC39; partes 14 e 15)](depois-do-mvp/04-sequencia-codigo.svg)

### Depois do MVP: envio de código (SubmissionStatus)

Quando codar: parte 14.

![Depois do MVP: envio de código (SubmissionStatus)](depois-do-mvp/05-estados-envio.svg)

### Depois do MVP: perguntar à tutora com IA (UC47, parte 21)

Quando codar: parte 21.

![Depois do MVP: perguntar à tutora com IA (UC47, parte 21)](depois-do-mvp/06-sequencia-tutora.svg)

### Depois do MVP: o que se soma à arquitetura

Quando codar: parte 14 e 19 a 21.

![Depois do MVP: o que se soma à arquitetura](depois-do-mvp/07-componentes.svg)
