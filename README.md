# DevQuest

Plataforma gamificada para aprender programação e Engenharia de Software. O projeto é construído em partes, e cada parte chega por um pull request.

Esta é a parte 0: a base. A página inicial mostra se a API e o banco respondem.

## Rodar tudo

Você só precisa do [Docker](https://docs.docker.com/get-started/get-docker/) com Compose.

```
git clone https://github.com/davisantbjj/DevQuest.git
cd DevQuest
docker compose up -d --build --wait
```

A primeira vez demora alguns minutos, porque baixa as imagens e as dependências. Depois abra:

| Endereço | O que é |
|---|---|
| http://localhost:3000 | DevQuest |
| http://localhost:8080/api/actuator/health | Situação da API e do banco |
| http://localhost:8025 | Caixa de e-mail de testes (Mailpit); nada sai para a internet |

Para parar, use `docker compose down`. Para apagar também os dados do banco, `docker compose down -v`.

Se uma porta já estiver em uso, copie `.env.example` para `.env` e troque o número. As senhas desse arquivo são só para desenvolvimento.

## Programar

Instale o [JDK 25](https://adoptium.net/temurin/releases/?version=25) e o [Node.js 24](https://nodejs.org). O Maven vem junto, pelo `mvnw`. No Windows, troque `./mvnw` por `mvnw.cmd`.

```
docker compose up -d db mail
npm install
```

Em um terminal, a API:

```
cd apps/api
./mvnw spring-boot:run
```

Em outro, a tela, que recarrega sozinha em http://localhost:5173:

```
npm run dev
```

Se a API do Docker estiver no ar, pare com `docker compose stop api` antes, porque as duas usam a porta 8080.

## Testar

| O que | Comando | Precisa de |
|---|---|---|
| API, com PostgreSQL real | `./mvnw verify` em `apps/api` | Docker ligado |
| Tela | `npm test` | |
| Estilo e tipos | `npm run lint` e `npm run typecheck` | |
| Navegador | `npm run e2e` | Tudo no ar com `docker compose up` |

Antes do primeiro teste de navegador, rode `npx playwright install chromium`. O GitHub Actions executa todos eles em cada pull request.

## Pastas

| Pasta | Conteúdo |
|---|---|
| `apps/api` | API em Java 25 e Spring Boot |
| `apps/web` | Tela em React e TypeScript |
| `packages/api-contracts` | `openapi.yaml`, o contrato da API, e o cliente TypeScript gerado dele |
| `infra` | Configuração do nginx |
| `docs/architecture` | [Decisões técnicas](docs/architecture/README.md) |
| `docs/uml` | [Diagramas, casos de uso e histórias](docs/uml/README.md) |

Depois de mudar o `openapi.yaml`, rode `npm run generate` e envie o arquivo gerado no mesmo commit.

## O que não entra aqui

Este repositório é público. Senhas, chaves, textos das lições e gabaritos ficam fora dele.
