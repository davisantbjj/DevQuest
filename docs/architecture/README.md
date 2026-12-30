# Decisões técnicas

## Um repositório, uma API

Tela, API e contrato ficam juntos, para que uma mudança que passa pelos três chegue em um só pull request. A API é um monólito modular: um único programa, dividido em pacotes com fronteiras testadas.

## Módulos da API

| Módulo | Responsabilidade |
|---|---|
| `identity` | Contas, sessão, perfil, papéis e consentimentos |
| `content` | Catálogo, lições, versões, questões e habilidades |
| `assessment` | Sessões de estudo, correção, revisão, nivelamento e desempenho |
| `progress` | Matrícula, jornada do aluno, mapa da trilha e resumo de cada lição |
| `gamification` | XP, níveis, sequência, missões e conquistas |
| `administration` | Busca de usuários e auditoria |
| `dashboard` | Tela inicial do aluno, só leitura |
| `shared` | Erros, log e busca; não depende de nenhum módulo |

As setas permitidas estão no [diagrama de pacotes](../uml/antes-mvp/24-pacotes.svg). `ModuleDependenciesTest` falha se dois módulos dependerem um do outro em círculo.

O plano original listava seis módulos, com `learning`. Seguimos o diagrama, que é mais novo: `learning` virou `content`, e `dashboard` existe para juntar dados de vários módulos sem criar um ciclo.

## Contrato primeiro

O `openapi.yaml` descreve a API inteira do MVP, inclusive o que ainda não foi programado: `x-part` diz em que parte cada operação chega. O cliente TypeScript é gerado dele, e o CI falha se o arquivo gerado estiver velho.

O TypeScript está na versão 5.9 porque o gerador ainda não aceita uma mais nova.

## Erros

Todo erro sai como `application/problem+json` (RFC 9457), com um `code` estável. A tela decide pelo `code`, nunca pelo texto. Para um erro de regra, lance `ApiException` com o código previsto no contrato. Erros inesperados viram `INTERNAL_ERROR`, sem revelar a causa.

## Contas e sessão

A sessão fica no PostgreSQL (Spring Session) e o navegador guarda só o código dela, em um cookie `HttpOnly` e `SameSite=Lax`, por 30 dias. Não usamos JWT: assim dá para encerrar uma sessão na hora. O atributo `Secure` entra quando o pedido chega por HTTPS, o que depende de o proxy enviar `X-Forwarded-Proto`.

A sessão guarda os papéis do usuário. Quem mudar um papel ou bloquear uma conta precisa encerrar as sessões dela, como faz `UserAdministration`.

Todo pedido que altera dados devolve o cookie `XSRF-TOKEN` no cabeçalho `X-XSRF-TOKEN`. O cliente TypeScript faz isso sozinho.

`SecurityConfig` exige login em tudo o que não está na lista de endereços livres, e um papel da equipe em `/api/v1/admin/**`. Cada operação do painel ainda precisa do próprio `@PreAuthorize`, com os papéis de `x-roles` no contrato.

- **Senha:** Argon2id. O banco nunca vê a senha.
- **Links por e-mail:** o de confirmação vale 24 horas e o de nova senha, 30 minutos. Cada um funciona uma vez só, e o banco guarda apenas o hash. O token vai depois do `#`, parte do endereço que não chega a nenhum servidor nem ao log. A confirmação pede um clique, porque antivírus de e-mail abrem os links sozinhos.
- **Quem tem conta:** cadastro, reenvio, recuperação de senha e login respondem igual para e-mail conhecido e desconhecido. Só o dono do e-mail é avisado.
- **E-mails:** saem depois da transação e fora do pedido. Se o envio falhar, o log registra e a pessoa pede outro link. Os textos não repetem o nome digitado, para que ninguém use o cadastro para mandar recados a terceiros.

- **Nova senha:** a troca encerra todas as sessões e avisa o dono por e-mail. Também confirma uma conta pendente, porque abrir o link prova que o e-mail é da pessoa, e cria a primeira senha de quem só usa o Google.

### Login com Google

O login acontece no servidor (`GoogleLogin`), com `state`, `nonce` e PKCE. O id_token tem assinatura, emissor, destinatário e validade conferidos, e os tokens do Google são descartados. A volta usa um endereço fixo, montado com `WEB_URL`. Os testes usam um Google simulado (`FakeGoogle`).

| Situação de quem chega pelo Google | O que acontece |
|---|---|
| Conta já ligada | Entra, mesmo que o e-mail do Google tenha mudado |
| Mesmo e-mail, conta confirmada | Liga o Google, mantém a senha e avisa por e-mail |
| Mesmo e-mail, conta não confirmada | Liga o Google e apaga senha, nome e aceites do cadastro, que pode ter sido feito por outra pessoa |
| Mesmo e-mail, mas ligado a outro Google | Recusa |
| E-mail novo | Cria a conta ativa e sem senha |
| E-mail que o Google não confirmou, ou conta bloqueada | Recusa |

`Sessions.open` é o único lugar que troca a sessão no login. A troca automática do Spring fica desligada, porque as duas juntas fariam o código antigo ser reaproveitado.

### Primeiro acesso

Depois do login, a tela pede o aceite dos termos, se houver versão nova, e a configuração inicial, uma vez só. O painel exige os termos, mas não a configuração. A pessoa escolhe entre começar do zero, descobrir o nível ou escolher as trilhas; a resposta fica em `student_profiles.starting_point`, e quem quer descobrir o nível segue direto para o [nivelamento](#nivelamento). Os códigos de objetivos e assuntos ficam em `apps/web/src/profile/options.ts`: os textos podem mudar, os códigos não.

### Limites

| Limite | Antes da primeira espera |
|---|---|
| Login, por e-mail e rede | 5 erros |
| Login, por e-mail | 50 erros |
| Login, por rede | 100 erros |
| Senha ao excluir a conta | 5 erros |
| E-mails enviados, por endereço | 5 |
| E-mails enviados, por rede | 100 |

A espera começa em 30 segundos e dobra até 15 minutos; uma hora sem tentativas zera a conta. Os limites por rede são altos porque uma turma inteira pode usar a mesma conexão.

As versões dos termos ficam em `application.yml` e em `apps/web/src/legal/versions.ts`, e precisam ser iguais.

## Catálogo

O visitante só vê uma trilha se ela e a área dela estiverem publicadas, e uma jornada se tiver ao menos uma trilha visível. O resto responde 404, como se não existisse. O editor monta e altera; só o administrador publica ou arquiva uma trilha; o revisor só lê.

- **Ordem:** a tela envia a árvore inteira da trilha na nova ordem. Se faltar ou sobrar um item, a API recusa com `STRUCTURE_MISMATCH`, porque outra pessoa mudou a trilha nesse meio-tempo. Quem muda a árvore segura a linha da trilha até o fim da transação.
- **Pré-requisitos:** um ciclo, direto ou indireto, é recusado com `PREREQUISITE_CYCLE`.
- **Publicar:** a trilha precisa de ao menos uma lição no ar. Duração e quantidade contam só essas lições.

## Lições

A lição (`lessons`) é só o lugar na trilha. O conteúdo fica nas versões (`lesson_versions`), em blocos gravados como JSON (`ContentBlock`). Cada lição tem no máximo uma versão no ar e uma em preparo.

| De | Para | Quem |
|---|---|---|
| Rascunho | Revisão técnica | Editor; exige objetivo e todos os blocos preenchidos |
| Revisão técnica | Revisão pedagógica, ou rascunho com comentário | Revisor |
| Revisão pedagógica | Aprovada, ou rascunho com comentário | Revisor |
| Aprovada | Publicada, ou rascunho com comentário | Administrador |
| Publicada | Arquivada, quando outra versão entra no lugar ou a lição é arquivada | Administrador |

O administrador pode fazer tudo. Fora do rascunho, um gatilho do banco impede mudar o conteúdo.

- **Duas pessoas editando:** salvar envia o `lockVersion` lido ao abrir. Se alguém salvou antes, a API recusa com `STALE_VERSION`, e o texto continua na tela de quem perdeu a vez.
- **Aprovar a própria lição:** pode, porque hoje uma pessoa só cuida de tudo. Com mais gente, use `ALLOW_SELF_REVIEW=false`.
- **Lição arquivada:** volta ao ar quando uma versão nova dela é publicada.
- **Pré-requisitos:** `LessonOrder` junta os pré-requisitos extras com a ordem das trilhas e recusa qualquer círculo, que trancaria as lições para sempre. Confere também ao reordenar.
- **Markdown:** a API recusa HTML, imagem no meio do texto e links que não sejam http, https ou mailto. A tela também nunca interpreta HTML. São duas barreiras independentes.
- **Uma tela só:** `LessonView` desenha a lição na prévia e para o aluno.

### Questões

As questões fazem parte da versão: são salvas com o rascunho, congelam com ele e são copiadas para a versão seguinte. `body` guarda o que o aluno pode ver, e `answer_key`, o gabarito. O gabarito e a explicação só podem sair da API depois da resposta.

| Formato | `body` | `answer_key` |
|---|---|---|
| `SINGLE_CHOICE`, `MULTIPLE_CHOICE` | Alternativas | As certas e o comentário de cada uma |
| `FILL_BLANK` | Texto com `{{1}}`, `{{2}}`… | Respostas aceitas em cada lacuna |
| `ORDER_BLOCKS` | Blocos | Uma ou mais ordens aceitas |

- **Duas cobranças:** `QuestionRules.mismatches` recusa o salvamento de um gabarito sem sentido, como uma alternativa certa que não existe (`ANSWER_KEY_INVALID`). `QuestionRules.missing` só cobra o que falta escrever ao enviar para revisão. A dica, os comentários e as habilidades são opcionais, e uma lição pode não ter questões.
- **`question_key`:** é o mesmo em todas as versões da questão, e nenhuma outra lição pode usá-lo. O histórico e a revisão do aluno vão seguir esse código.
- **Correção:** `Grader` não usa banco nem rede. Nas lacunas, ignora espaços sobrando e aspas curvas do teclado do celular; maiúsculas contam, a não ser que o editor diga o contrário. Ao ordenar, trocar entre si dois blocos iguais não é erro. Em um erro, só comenta as alternativas erradas que foram marcadas, para não entregar o gabarito.
- **Embaralhar:** o banco guarda os blocos na ordem certa. `StudyQuestion.body` embaralha blocos e alternativas, sempre do mesmo jeito em cada passagem pela lição, e evita entregar os blocos já em uma ordem aceita.
- **Uma tela só:** os componentes de `AnswerField` servem à prévia e ao aluno.

### Imagens

PNG, JPEG ou WebP de até 2 MB, reconhecidos pelos primeiros bytes do arquivo. Ficam na pasta `ASSETS_DIR` (no Docker, o volume `asset-data`), que precisa entrar no backup junto com o banco. Quando houver nuvem, só `AssetStore` muda. A equipe vê todas; o aluno, só as que estão em uma versão que já foi ao ar.

### Auditoria

Cada mudança publica um `ContentChanged`, e `AuditLog` o grava em `audit_logs` na mesma transação: ou ficam a mudança e o registro, ou nenhum dos dois. Fora de uma transação, a mudança falha. Assim, `content` não depende de `administration`. As contas fazem o mesmo com `AccountChanged`.

## Usuários

Só o administrador vê as contas e a auditoria. As mudanças ficam em `identity` (`UserAdministration`), porque mexem com papéis e sessões; a consulta fica em `administration`.

- **Sessões:** mudar papéis ou bloquear encerra todas as sessões da pessoa, depois que a transação termina. Encerrar antes deixaria um login simultâneo entrar com os papéis antigos.
- **Último administrador:** a única conta de administrador ativa não perde o papel, não é bloqueada nem se exclui (`LAST_ADMIN`). Essas mudanças acontecem uma por vez, para dois administradores não tirarem o papel um do outro ao mesmo tempo.
- **E-mail não confirmado:** a conta não ganha papel nem é bloqueada, porque o cadastro pode ter sido feito por outra pessoa.
- **Bloqueio:** exige um motivo, guardado na auditoria. A pessoa bloqueada não entra e, por isso, não consegue baixar os dados nem excluir a conta sozinha: o pedido dela precisa chegar por um contato, que entra na parte 13.
- **Nomes na auditoria:** `metadata` nunca leva nome ou e-mail de alguém. O nome vem de `users` na hora de mostrar e some quando a conta é excluída.

## Dados pessoais (LGPD)

Cada módulo que guarda algo de uma pessoa implementa `PersonalData`, com duas operações: `export` monta a parte dele no arquivo que a pessoa baixa, e `erase` apaga o que a identifica. `OwnData` junta todos. `OwnDataTest` lista as tabelas ligadas a `users` e falha se aparecer uma nova sem destino definido.

| Na exclusão | O quê |
|---|---|
| Apagado | Nome, e-mail, senha, ligação com o Google, perfil, aceites, papéis, links de e-mail, XP, sequência, dias, conquistas, missões, jornada e revisões marcadas |
| Esvaziado | O texto de cada resposta, que pode ter algo digitado pela pessoa, e o motivo de um bloqueio |
| Mantido | Matrículas, passagens, notas, acertos e datas, ligados a um código sem dono; o conteúdo escrito e os registros da auditoria, em nome de "Conta excluída" |

- **Confirmação:** a palavra EXCLUIR e a senha, se houver, com limite de 5 tentativas. Tudo acontece na hora, em uma transação, e um e-mail avisa. Não há prazo para voltar atrás.
- **Arquivo:** os campos têm nomes em português. As respostas trazem o texto que o aluno viu, nunca o gabarito, e um teste ainda aberto não mostra a correção.
- **Termos novos:** `/meus-dados` abre mesmo para quem não os aceitou.
- **Cópias de segurança:** restaurar uma cópia traz de volta quem excluiu a conta depois dela. `restaurar.sh` descobre quem são, e `RestoredAccounts` refaz a exclusão ao subir a API.

## Estudo

`content` entrega o catálogo como o visitante o vê, e `progress` junta a ele a matrícula e o estado de cada lição. Por isso `/learning-paths` e `/journeys/{slug}` são atendidos por `progress`. As respostas ficam em `assessment`.

- **Lição liberada:** abre quando a anterior da trilha e os pré-requisitos extras estão concluídos ou dispensados (`LessonMap`). Lição fora do ar não conta. Quem já abriu uma lição não a perde se outra entrar antes dela.
- **Trilha e jornada:** o pré-requisito entre trilhas só avisa. Uma jornada fica ativa por vez, e as trilhas dela começam sozinhas; as outras exigem **Começar a trilha**.
- **Passagem pela lição (`lesson_sessions`):** fica presa à versão que o aluno abriu, mesmo que outra seja publicada. Abrir de novo retoma a mesma passagem.
- **O que o aluno pode ver:** só `LessonSessions.result` decide. A dica vem no primeiro erro; a explicação e a solução, no acerto ou no terceiro erro. Ver a solução não resolve a questão: é preciso responder certo.
- **Reenvio:** cada resposta leva um código gerado no navegador (`clientAttemptId`). Repetir o código devolve o mesmo resultado, sem contar outra tentativa. A passagem fica travada durante a correção, para dois envios simultâneos não se misturarem.

### Concluir e ganhar XP

`LessonCompletions` conclui a passagem em uma transação só: nota, resumo da lição (`lesson_progress`), trilha e XP. Ou fica tudo, ou nada. O pedido não tem corpo, porque nada do que vale ponto vem do navegador.

- **Nota:** percentual de acerto na primeira tentativa, arredondado para baixo, para 100 significar tudo certo. Uma lição sem questões fica com 100.
- **XP:** o valor da lição, mais 10 com nota 100. Só na primeira conclusão, mesmo que a lição ganhe uma versão nova. Lição sem questões não leva o bônus, e a que vale 0 não paga nada.
- **Livro-razão (`xp_transactions`):** cada ganho é uma linha que não muda. A chave (`lesson:<id>`) é única por aluno e impede pagar duas vezes. O total em `student_stats` anda junto, na mesma transação. `source_id` guarda a passagem que rendeu o XP.
- **Repetir o pedido:** devolve o resultado gravado. O que aconteceu em cada conclusão é reconhecido pela hora exata dela, igual na passagem, no resumo da lição e na trilha.
- **Trilha concluída:** continua concluída quando ganha uma lição nova.

### Nível, sequência e conquistas

Tudo acontece na mesma transação que conclui a lição, depois do XP.

- **Nível:** não é guardado. Sai do XP total pela tabela `level_rules`, que pode ser ajustada: o nível n pede 10 × (n − 1) × (n + 3) XP, até o 20.
- **Sequência:** uma lição concluída, nova ou refeita, ou cinco questões revisadas contam o dia, mesmo sem render XP. O dia segue o fuso do perfil, ou o de São Paulo para quem não tem perfil. A sequência vale até o fim do dia seguinte; o zero é calculado na leitura (`Streak.on`), sem tarefa noturna.
- **Mudança de fuso:** vale para os próximos dias. Os dias gravados não mudam, e estudar em um dia que já contou, ou antes dele, não altera a sequência.
- **Conquistas:** ficam em `achievements`, com uma medida e uma meta. Cada uma é entregue uma vez e nunca é tirada. Abrir a lista também entrega o que já foi merecido, para uma conquista criada depois do estudo.
- **Quem mede:** `gamification` não depende de `assessment`. Ele declara `StudyTotals`, e `assessment` responde com `StudyRecord`.
- **Lição perfeita:** a mesma regra do bônus de XP: tudo certo de primeira, na primeira passagem, em uma lição com questões.
- **Habilidade dominada:** 80% de acerto na primeira tentativa, em pelo menos 10 questões diferentes. De cada questão vale a passagem mais recente, para que refazer a lição permita recuperar a habilidade.
- **Quem já estudava:** a `V08` monta os dias e a sequência a partir de `lesson_sessions`.

### Missões

- **Período:** o dia, ou a semana que começa na segunda-feira, no fuso do perfil. Cada missão é criada na primeira consulta ou atividade do período, com a meta e o XP copiados do modelo (`mission_templates`).
- **Progresso:** sai sempre de `daily_activity`, então recalcular não conta nada duas vezes, e o que foi estudado antes de a missão existir também vale. Lição refeita conta, como na sequência.
- **Recompensa:** entra no livro-razão com a chave `mission:<id>`, na mesma transação da atividade que cumpriu a missão. Não entra em `xpEarned`, que é só da lição: vem em `completedMissions`.
- **Missão de revisão:** a do dia só é criada quando há questões para cumpri-la, somando as já revisadas hoje e as que faltam.
- **Pedidos simultâneos:** tudo o que rende XP começa travando a linha do aluno em `student_stats` (`Streaks.hold`), para um esperar o outro.

### Revisão espaçada

Errar uma questão na primeira tentativa, na lição, marca a revisão dela para o dia seguinte (`review_items`). Cada acerto na revisão leva a próxima vez a 3, 7, 14 e 30 dias; um erro, na revisão ou de primeira ao refazer a lição, volta para o dia seguinte.

- **Versão:** a fila segue o `question_key` e mostra a questão como está no ar. A que saiu da lição, ou cuja trilha saiu do ar, espera sem aparecer. Quem já estava com a versão anterior na tela ainda pode responder.
- **Uma resposta por vez:** certa ou errada, ela traz a solução e a próxima data. Responder antes do dia dá `REVIEW_NOT_DUE`, e reenviar o mesmo `clientAttemptId` devolve o mesmo resultado.
- **XP:** revisar não paga por questão; o XP vem da missão. Cinco revisões também contam o dia na sequência.
- **Quem já estudava:** a `V09` monta a fila a partir dos erros já gravados.

### Nivelamento

Quem já estudou uma trilha descobre o nível e começa adiantado. As regras ficam em `LevelSearch` (a busca) e `LevelAssessments` (o que vai para o banco).

- **Busca:** cada trilha marcada é uma busca binária entre os módulos, a partir do meio. Dois acertos seguidos em um módulo sobem; o primeiro erro ou "Não sei" desce. Dominar um módulo vale também para os anteriores. Módulo sem questões não é testado, e com uma questão só basta acertá-la.
- **Nível:** nenhum módulo dominado é iniciante, até metade é básico, mais da metade é intermediário e todos é avançado. O nível geral soma os módulos de todas as trilhas. As trilhas não marcadas ficam como iniciante, sem perguntas.
- **Retomar e refazer:** o nivelamento aberto continua em qualquer aparelho. Depois de terminar, refazer só em 7 dias; quem encerrou sem responder nada recomeça na hora. A correção não aparece durante o teste.
- **Ponto de partida:** o aluno confirma o sugerido ou escolhe um módulo anterior, nunca um posterior. Só as trilhas marcadas ganham matrícula, e as lições antes do começo ficam dispensadas. Nada que já estava aberto volta a ser bloqueado.
- **Jornada sugerida:** a que ele já segue ou a que tem mais das trilhas marcadas (no empate, a mais completa). Sem nenhuma, ele segue por conta própria.

### Teste do módulo

Para pular um módulo de uma trilha já começada (`PlacementTests`). São até 10 questões, sorteadas entre as lições do módulo, e 80% de acerto dispensa as lições que faltam. Quem não passa tenta de novo no dia seguinte, no fuso do perfil. Reenviar as respostas devolve o mesmo resultado.

**Lição dispensada** (`SKIPPED`) libera a seguinte e conta para terminar a trilha, mas não rende XP. Ela continua aberta: quem a conclui ganha o XP normal. Trilha com lição dispensada não dá a conquista de trilha completa. Nivelamento e teste não contam para XP, sequência, missões, revisão nem desempenho.

### Tela inicial e desempenho

`GET /me/dashboard` traz tudo o que o início mostra em um pedido só. O próximo passo vem da jornada; sem ela, de uma trilha em andamento que tenha lição para abrir.

O desempenho (`GET /me/skills`) conta só a primeira tentativa em cada questão, na passagem mais recente pela lição. Uma habilidade é dominada com 80% de acerto em pelo menos 10 questões, a mesma regra da conquista.

## Aplicativo e estudo sem internet

O site é um PWA: instala pelo navegador e abre sem conexão. O código fica em `apps/web/src/offline`. Há dois lugares de armazenamento, e a diferença entre eles é o que protege os dados:

| Onde | O que guarda | Quando some |
|---|---|---|
| Cache do service worker | Só os arquivos do site, iguais para todos | Ao publicar uma versão nova |
| IndexedDB (`devquest`) | As lições que a pessoa mandou baixar e as respostas que ela ainda não enviou | Ao remover a lição, sair da conta ou entrar com outra |

- **Nunca guardar respostas da API no service worker.** O `vite.config.ts` não tem `runtimeCaching` de propósito, e um teste de navegador confere que nada de `/api` está no cache. `/api` também fica fora do `navigateFallback`, porque a volta do Google passa por lá.
- **Sem gabarito no aparelho:** a API já não envia a solução de uma questão em aberto. `store.ts` ainda tira a solução e a explicação das questões respondidas antes de guardar.
- **Baixar:** guarda a passagem aberta pelo aluno, com as imagens. Só termina depois que o service worker está ativo, senão a lição não abriria sem conexão. A cópia acompanha o que a API manda enquanto há internet.
- **Responder sem conexão:** a resposta entra na fila da lição, uma por questão, e a correção é sempre do servidor. Em uma lição que não foi baixada, a resposta fica na tela, para tentar de novo.
- **Enviar a fila (`pending.ts`):** ao entrar, quando a conexão volta, ao abrir uma lição e a cada 30 segundos. As respostas vão em ordem, e a fila só esvazia junto com a leitura do estado oficial. Se cair no meio, tudo é reenviado com os mesmos `clientAttemptId`.
- **Resposta recusada:** questão já resolvida ou lição já concluída em outro aparelho descartam a resposta. Login vencido, erro do servidor e falta de conexão mantêm a fila.
- **Sair da conta:** tenta enviar a fila e depois apaga tudo. Se o login apenas venceu, as lições ficam. Se quem entra depois é outra pessoa, elas são apagadas sem envio.
- **Data da resposta:** é a do envio. O XP e a sequência só contam ao concluir a lição, que exige conexão.
- **Aberto sem internet:** não há como confirmar quem está conectado, e nenhum dado da conta fica guardado. `RequireSession` mostra as lições baixadas no lugar das outras páginas.
- **Versão nova do site:** vale na próxima página aberta, sem recarregar a que está em uso.

## Produção

Uma máquina só, com Docker Compose. O [passo a passo](../../infra/producao/README.md) fica junto dos arquivos.

- **Entrada:** o Caddy cuida do HTTPS e manda `/api` direto para a API e o resto para o nginx da tela. Passar a API também pelo nginx trocaria o IP da pessoa pelo do Caddy e tiraria o `Secure` do cookie. O banco e a API não têm porta aberta.
- **Regras do navegador (CSP):** ficam no `Caddyfile`. Só carrega código do próprio site; um recurso de fora precisa ser liberado ali.
- **Imagens:** publicadas à mão no GitHub, para ARM e AMD. O jar e a tela são compilados uma vez; só a base muda.
- **Memória:** a API usa metade do limite do contêiner para objetos. Com 75%, um limite de 512 MB estourava sob carga.
- **Cópias:** um arquivo diário com o banco e, depois dele, as imagens das lições. Nessa ordem, nenhuma imagem falta.
- **Avisos:** `vigiar.py` lê o log e a situação dos serviços. Quem fecha a página antes da resposta não vira erro no log, para não gerar aviso falso.

## Log sem dados pessoais

Cada pedido gera uma linha com método, modelo da rota, status e duração. O endereço real, os parâmetros, o corpo e o IP ficam de fora, porque podem conter e-mail ou token. O PostgreSQL também é impedido de repetir os valores da linha nas mensagens de erro. No Docker, o log sai em JSON (formato ECS). O cabeçalho `X-Request-Id` liga uma resposta às linhas de log dela.

Ao escrever um log novo, use o id do usuário, nunca nome ou e-mail.

## Identidade visual

A marca é a Chavinha, uma personagem feita de chaves de código. As cores, a fonte (Rubik) e a fonte de código (JetBrains Mono) ficam em `apps/web/src/index.css`, e o tema escuro segue o do aparelho. As fontes saem do nosso servidor, sem pedido ao Google.

As telas usam só os nomes de cor desse arquivo, como `bg-surface` e `text-muted`, nunca as cores prontas do Tailwind. O amarelo (`primary`) é só fundo: sobre branco, falta contraste para texto, ícone ou borda.

Logo e ícones estão em `apps/web/src/ui`. Um ícone sempre acompanha um texto.

## Banco

PostgreSQL 16, com migrações do Flyway em `apps/api/src/main/resources/db/migration`. Cada parte traz as próprias migrações. Depois que uma entra na `main`, ela não muda mais.

## Situação do sistema

`/api/actuator/health` é o único endpoint do Actuator aberto, e mostra só se a API e o banco respondem.
