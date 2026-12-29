# Decisões técnicas

## Um repositório, uma API

Tela, API e contrato ficam juntos, para que uma mudança que passa pelos três chegue em um só pull request. A API é um monólito modular: um único programa, dividido em pacotes com fronteiras testadas.

## Módulos da API

| Módulo | Responsabilidade |
|---|---|
| `identity` | Contas, sessão, perfil, papéis e consentimentos |
| `content` | Catálogo, lições, versões, questões e habilidades |
| `assessment` | Sessões de estudo, correção, revisão, nivelamento e desempenho |
| `progress` | Matrícula, jornada do aluno e mapa da trilha |
| `gamification` | XP, níveis, sequência, missões e conquistas |
| `administration` | Usuários e auditoria |
| `dashboard` | Tela inicial do aluno, só leitura |
| `shared` | Erros e log; não depende de nenhum módulo |

As setas permitidas estão no [diagrama de pacotes](../uml/antes-mvp/24-pacotes.svg). `ModuleDependenciesTest` falha se dois módulos dependerem um do outro em círculo.

O plano original listava seis módulos, com `learning`. Seguimos o diagrama, que é mais novo: `learning` virou `content`, e `dashboard` existe para juntar dados de vários módulos sem criar um ciclo.

## Contrato primeiro

O `openapi.yaml` descreve a API inteira do MVP, inclusive o que ainda não foi programado: `x-part` diz em que parte cada operação chega. O cliente TypeScript é gerado dele, e o CI falha se o arquivo gerado estiver velho.

O TypeScript está na versão 5.9 porque o gerador ainda não aceita uma mais nova.

## Erros

Todo erro sai como `application/problem+json` (RFC 9457), com um `code` estável. A tela decide pelo `code`, nunca pelo texto. Para um erro de regra, lance `ApiException` com o código previsto no contrato. Erros inesperados viram `INTERNAL_ERROR`, sem revelar a causa.

## Log sem dados pessoais

Cada pedido gera uma linha com método, modelo da rota, status e duração. O endereço real, os parâmetros, o corpo e o IP ficam de fora, porque podem conter e-mail ou token. O PostgreSQL também é impedido de repetir os valores da linha nas mensagens de erro. No Docker, o log sai em JSON (formato ECS). O cabeçalho `X-Request-Id` liga uma resposta às linhas de log dela.

Ao escrever um log novo, use o id do usuário, nunca nome ou e-mail.

## Banco

PostgreSQL 16, com migrações do Flyway em `apps/api/src/main/resources/db/migration`. Cada parte traz as próprias migrações. Depois que uma entra na `main`, ela não muda mais.

## Situação do sistema

`/api/actuator/health` é o único endpoint do Actuator aberto, e mostra só se a API e o banco respondem.
