# DevQuest

Plataforma gamificada para aprender programação e Engenharia de Software. O projeto é construído em partes, e cada parte chega por um pull request.

Já funcionam:

- a base (parte 0);
- as contas (partes 1 e 2): cadastro, login com e-mail ou Google, recuperação de senha, papéis, configuração inicial e perfil;
- o catálogo (parte 3): trilhas e jornadas públicas, e o painel para montar áreas, trilhas, módulos e unidades;
- o editor de lições (parte 4): blocos de texto, código, imagem e destaque, com prévia, revisão, versões e publicação;
- as questões (parte 5): quatro formatos, com gabarito, dica, comentários, explicação e habilidades;
- o estudo (parte 6): começar uma trilha ou jornada, ver o mapa, ler a lição, responder com correção na hora e retomar em qualquer aparelho;
- a conclusão (parte 7): terminar a lição libera a próxima e rende XP, com nota, total no topo e histórico;
- a gamificação (partes 8 e 9): níveis, sequência, conquistas, missões e revisão espaçada;
- a tela inicial e o nivelamento (parte 10): próximo passo, desempenho por habilidade, descoberta do nível na entrada e teste para pular módulos;
- o aplicativo (parte 11): instalar pelo navegador, baixar lições, estudar sem internet e enviar as respostas quando a conexão voltar;
- os usuários e a LGPD (parte 12): papéis, bloqueio e auditoria no painel; baixar os próprios dados e excluir a conta.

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

Para criar uma conta, use **Criar conta** na página inicial e abra o link de confirmação na caixa de e-mail de testes.

### Entrar como administrador

Copie `.env.example` para `.env`, preencha `ADMIN_EMAIL` e `ADMIN_PASSWORD` e rode `docker compose up -d` de novo. A API cria a conta ao subir, já confirmada, e só se ainda não existir um administrador. Depois disso, trocar os valores não muda a conta.

### Montar uma trilha

Entre como administrador, abra **Painel** e crie nesta ordem: a área, a trilha e, dentro dela, os módulos e as unidades. Uma trilha só aparece em `/trilhas` depois que ela e a área estiverem publicadas, e ela só pode ser publicada com ao menos uma lição no ar.

### Escrever uma lição

Na página da trilha, use **Nova lição** dentro de uma unidade e abra o título. Preencha o objetivo, acrescente blocos e acompanhe a prévia ao lado. **Enviar para revisão** leva a lição para a página **Revisão**, onde ela passa pelas revisões técnica e pedagógica. Depois das duas, aparece **Publicar lição**.

Para corrigir uma lição que já está no ar, abra-a e use **Criar nova versão**: a atual continua valendo até a nova ser publicada.

Nas cinco trilhas-piloto, use os endereços `logica`, `git`, `web`, `sql` e `java`. São os mesmos códigos do perfil do aluno, e cada um tem ícone próprio.

### Estudar

Entre com uma conta de aluno, abra uma trilha em `/trilhas` e use **Começar a trilha**. O **Início** mostra sempre o próximo passo.

Depois de acertar todas as questões, use **Concluir a lição**. Ela rende o XP definido no editor (20, se ninguém mudar), mais 10 se tudo sair certo na primeira tentativa. Refazer melhora a nota, mas não rende XP de novo. O total no topo abre o histórico.

### Descobrir o nível e pular módulos

No primeiro acesso, escolha **Descobrir meu nível**, ou abra a mesma opção no **Início**. Para pular um módulo de uma trilha já começada, use o teste que aparece no mapa da trilha. Os dois precisam de lições publicadas com questões.

### Cuidar das contas

No **Painel**, o administrador tem **Usuários**, para dar papéis de editor, revisor ou administrador e bloquear contas, e **Auditoria**, com quem mudou o quê. Dê o papel de administrador a mais de uma pessoa: a última não pode perdê-lo.

Cada pessoa baixa os próprios dados ou exclui a conta em **Perfil**. A exclusão é imediata e não tem volta.

### Instalar e estudar sem internet

No Chrome ou no Edge, use **Instalar** no **Início** ou no menu do navegador. No iPhone, use **Compartilhar** e **Adicionar à Tela de Início**.

Dentro de uma lição, use **Baixar para estudar sem internet**. Sem conexão, o DevQuest abre direto nas lições baixadas. As respostas ficam guardadas no aparelho e são corrigidas quando a internet volta. Sair da conta apaga tudo o que foi baixado.

O navegador só permite isso em `localhost` ou em um endereço com HTTPS. Pelo IP do computador na rede de casa, o celular abre o site, mas não instala nem baixa lições.

### Ligar o login com Google

Sem a credencial, tudo funciona, menos o botão do Google, que fica escondido. Para ligar:

1. Abra o [Google Auth Platform](https://console.cloud.google.com/auth/overview) e crie um projeto. Informe o nome do app e um e-mail de contato, e escolha o público **Externo**.
2. Em **Clientes**, crie um cliente do tipo **Aplicativo da Web** com estes URIs de redirecionamento autorizados:
   - `http://localhost:3000/api/v1/auth/google/callback` (Docker)
   - `http://localhost:5173/api/v1/auth/google/callback` (`npm run dev`)
3. Copie a chave secreta na hora: o Google só a mostra ao criar o cliente. Copie `.env.example` para `.env`, se ainda não tiver um, e preencha `GOOGLE_CLIENT_ID` e `GOOGLE_CLIENT_SECRET`. O `.env` não vai para o Git.
4. Rode `docker compose up -d` de novo.

Se trocar `WEB_PORT`, cadastre no Google o endereço com a porta nova.

O DevQuest só pede nome, e-mail e perfil, por isso [não precisa cadastrar usuários de teste](https://support.google.com/cloud/answer/15549945) no Google.

### Parar

Para parar, use `docker compose down`. Para apagar também os dados do banco e as imagens das lições, `docker compose down -v`.

Se uma porta já estiver em uso, copie `.env.example` para `.env` e troque o número. As senhas desse arquivo são só para desenvolvimento.

## Pôr no ar

O passo a passo para um servidor, com HTTPS, e-mail, cópias de segurança e avisos, está em [infra/producao](infra/producao/README.md).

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

Nesse modo a API não lê o `.env`. Para ter um administrador ou o login com Google, defina as mesmas variáveis no terminal antes de subir a API.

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

Os testes que montam uma trilha precisam de um administrador: suba tudo com `ADMIN_EMAIL` e `ADMIN_PASSWORD` e defina as mesmas variáveis no terminal do teste. Sem elas, eles são pulados.

O teste sem internet precisa do site montado, porque `npm run dev` não tem service worker. Sem o Docker, rode `npm run build` e `npx vite preview` em `apps/web` e defina `E2E_URL=http://localhost:4173`.

Antes do primeiro teste de navegador, rode `npx playwright install chromium`. O GitHub Actions executa todos eles em cada pull request.

## Pastas

| Pasta | Conteúdo |
|---|---|
| `apps/api` | API em Java 25 e Spring Boot |
| `apps/web` | Tela em React e TypeScript |
| `packages/api-contracts` | `openapi.yaml`, o contrato da API, e o cliente TypeScript gerado dele |
| `infra` | Configuração do nginx e [arquivos de produção](infra/producao/README.md) |
| `docs/architecture` | [Decisões técnicas](docs/architecture/README.md) |
| `docs/uml` | [Diagramas, casos de uso e histórias](docs/uml/README.md) |

Depois de mudar o `openapi.yaml`, rode `npm run generate` e envie o arquivo gerado no mesmo commit.

## O que não entra aqui

Este repositório é público. Senhas, chaves, textos das lições e gabaritos ficam fora dele.
