# Casos de uso do DevQuest

O administrador herda o que o editor e o revisor fazem.

## Antes: MVP

### Conta e perfil

| ID | Caso de uso | Ator | Histórias | Regra principal | Operações da API |
|---|---|---|---|---|---|
| UC01 | Criar conta | Visitante | 1.1 | E-mail repetido recebe a mesma resposta na tela | `POST /auth/register`<br>`GET /auth/csrf` |
| UC02 | Confirmar e-mail | Visitante | 1.2 | O link vale 24 horas e uma vez só | `POST /auth/verify-email`<br>`POST /auth/verification-emails` |
| UC03 | Entrar com e-mail e senha | Visitante | 1.3 | Senha errada não revela se o e-mail existe | `POST /auth/login`<br>`GET /me` |
| UC04 | Entrar com Google | Visitante | 2.1 | Vincula à conta que já tem o mesmo e-mail | `GET /auth/google`<br>`GET /auth/google/callback` |
| UC05 | Recuperar senha | Visitante | 2.2 | Link de 30 minutos; a troca encerra todas as sessões | `POST /auth/password-reset-requests`<br>`POST /auth/password-resets` |
| UC06 | Sair deste ou de todos os aparelhos | Aluno | 1.3, 2.4 | Sair apaga também as lições baixadas | `POST /auth/logout`<br>`POST /auth/logout-all` |
| UC07 | Fazer o onboarding | Aluno | 2.3, 10.4 | Aparece uma vez; o fuso vem do navegador | `PUT /me/profile` |
| UC08 | Editar perfil | Aluno | 2.4 | Mudar o fuso não reescreve a sequência | `PATCH /me`<br>`PUT /me/profile` |
| UC09 | Aceitar nova versão dos termos | Aluno | 2.5 | Guarda versão e data do aceite | `POST /me/consents` |
| UC10 | Baixar meus dados | Aluno | 12.2 | Arquivo JSON só com dados do próprio aluno | `GET /me/export` |
| UC11 | Excluir conta | Aluno | 12.2 | Apaga dados pessoais e mantém estatísticas sem identificação | `DELETE /me` |

### Estudo e progresso

| ID | Caso de uso | Ator | Histórias | Regra principal | Operações da API |
|---|---|---|---|---|---|
| UC12 | Consultar o catálogo | Visitante, Aluno | 3.3 | Só mostra o que está publicado | `GET /learning-areas`<br>`GET /learning-paths`<br>`GET /learning-paths/{slug}`<br>`GET /journeys`<br>`GET /journeys/{slug}` |
| UC13 | Fazer o nivelamento geral | Aluno | 10.4 | Pode ser refeito após 7 dias e nunca bloqueia o que já estava aberto | `POST /me/level-assessments`<br>`GET /me/level-assessments/latest`<br>`GET /level-assessments/{assessmentId}`<br>`POST /level-assessments/{assessmentId}/answers`<br>`POST /level-assessments/{assessmentId}/finish`<br>`POST /level-assessments/{assessmentId}/acceptance` |
| UC14 | Seguir uma jornada | Aluno | 6.4 | Uma jornada ativa por vez; sair não apaga progresso | `GET /me/journey`<br>`PUT /me/journey`<br>`DELETE /me/journey` |
| UC15 | Iniciar uma trilha | Aluno | 6.1, 6.5 | Pré-requisito entre trilhas só avisa | `PUT /me/enrollments/{pathId}`<br>`GET /me/enrollments` |
| UC16 | Estudar uma lição | Aluno | 6.1, 6.2 | A sessão fica presa à versão aberta | `POST /lessons/{lessonId}/sessions`<br>`GET /lesson-sessions/{sessionId}` |
| UC17 | Responder questão | Aluno | 6.3 | O gabarito só aparece após o acerto ou o 3º erro | `POST /lesson-sessions/{sessionId}/attempts` |
| UC18 | Concluir lição e ganhar XP | Aluno | 7.1 | Só com todas as questões certas; XP uma única vez | `POST /lesson-sessions/{sessionId}/completion` |
| UC19 | Pular módulo com teste | Aluno | 10.3 | 80% dispensa as lições, sem XP; nova tentativa no dia seguinte | `POST /modules/{moduleId}/placement-tests`<br>`GET /placement-tests/{testId}`<br>`POST /placement-tests/{testId}/submission` |
| UC20 | Revisar o que errou | Aluno | 9.2 | Intervalos de 1, 3, 7, 14 e 30 dias | `GET /me/reviews`<br>`POST /me/reviews/attempts` |
| UC21 | Acompanhar desempenho | Aluno | 7.2, 10.1, 10.2 | O percentual usa só a primeira tentativa | `GET /me/history`<br>`GET /me/dashboard`<br>`GET /me/skills` |
| UC22 | Acompanhar nível, sequência, missões e conquistas | Aluno | 8.1, 8.2, 8.3, 9.1 | Dia e semana seguem o fuso do aluno | `GET /me/gamification`<br>`GET /me/achievements`<br>`GET /me/missions` |
| UC23 | Instalar o aplicativo | Aluno | 11.1 | Instala pelo navegador | nenhuma |
| UC24 | Estudar sem internet | Aluno | 11.2 | As respostas esperam na fila e são corrigidas no servidor | `POST /lessons/{lessonId}/sessions`<br>`POST /lesson-sessions/{sessionId}/attempts`<br>`GET /lesson-sessions/{sessionId}` |

### Painel

| ID | Caso de uso | Ator | Histórias | Regra principal | Operações da API |
|---|---|---|---|---|---|
| UC25 | Organizar áreas, trilhas, módulos e unidades | Editor | 3.1, 3.2 | Só apaga item vazio; ciclo de pré-requisitos é recusado | `GET /admin/areas`<br>`POST /admin/areas`<br>`PUT /admin/areas/{id}`<br>`GET /admin/learning-paths`<br>`POST /admin/learning-paths`<br>`GET /admin/learning-paths/{id}`<br>`PUT /admin/learning-paths/{id}`<br>`PUT /admin/learning-paths/{id}/structure`<br>`POST /admin/learning-paths/{id}/modules`<br>`POST /admin/modules/{id}/units`<br>`PATCH /admin/modules/{id}`<br>`DELETE /admin/modules/{id}`<br>`PATCH /admin/units/{id}`<br>`DELETE /admin/units/{id}` |
| UC26 | Montar jornadas | Editor | 3.5 | Uma trilha pode estar em várias jornadas | `GET /admin/journeys`<br>`POST /admin/journeys`<br>`PUT /admin/journeys/{id}` |
| UC27 | Manter habilidades | Editor | 5.3 | Cada habilidade pertence a uma área | `GET /admin/skills`<br>`POST /admin/skills`<br>`PUT /admin/skills/{id}` |
| UC28 | Escrever lição | Editor | 4.1, 4.2, 4.5 | Salvar por cima de edição mais nova é recusado | `POST /admin/units/{id}/lessons`<br>`GET /admin/lesson-versions/{id}`<br>`PUT /admin/lesson-versions/{id}`<br>`POST /admin/lessons/{id}/assets`<br>`PUT /admin/lessons/{id}/prerequisites`<br>`DELETE /admin/lessons/{id}` |
| UC29 | Criar questões | Editor | 5.1, 5.2, 5.3 | A explicação é obrigatória; gabarito incompatível é recusado | `PUT /admin/lesson-versions/{id}` |
| UC30 | Enviar para revisão | Editor | 4.3 | O conteúdo congela ao sair do rascunho | `POST /admin/lesson-versions/{id}/submission` |
| UC31 | Revisar lição | Revisor | 4.3 | Devolver exige comentário | `GET /admin/review-queue`<br>`POST /admin/lesson-versions/{id}/reviews` |
| UC32 | Publicar lição | Administrador | 4.4 | Arquiva a versão anterior | `POST /admin/lesson-versions/{id}/publication` |
| UC33 | Corrigir lição no ar | Editor | 4.4 | Só existe uma versão em preparo por lição | `POST /admin/lessons/{id}/versions` |
| UC34 | Arquivar lição | Administrador | 4.6 | O histórico dos alunos continua | `POST /admin/lessons/{id}/archive` |
| UC35 | Publicar ou arquivar trilha | Administrador | 3.6 | Exige ao menos uma lição publicada | `PUT /admin/learning-paths/{id}/status` |
| UC36 | Gerir usuários e papéis | Administrador | 12.1 | O último administrador não perde o papel | `GET /admin/users`<br>`PUT /admin/users/{id}/roles`<br>`PUT /admin/users/{id}/block` |
| UC37 | Consultar auditoria | Administrador | 3.4, 12.1 | Mostra autor, ação, alvo e data | `GET /admin/audit-logs` |

As histórias 0.1, 0.2, 1.4 e 13.1 são de infraestrutura e não têm caso de uso.

## Depois do MVP

| ID | Caso de uso | Ator | Histórias | Regra principal |
|---|---|---|---|---|
| UC38 | Resolver exercício de código | Aluno | 14.1, 14.2, 18.1 | A API nunca executa o código; quem executa é o serviço isolado |
| UC39 | Entender o erro do código | Aluno | 15.1, 15.2, 15.4 | Erro fora do catálogo mostra a mensagem original e avisa o editor |
| UC40 | Enfrentar chefão ou entregar projeto | Aluno | 16.1, 16.2 | O chefão junta as habilidades do módulo |
| UC41 | Criar exercício de código | Editor | 14.3 | A solução de referência precisa passar nos testes |
| UC42 | Manter catálogo de erros | Editor | 15.3 | Cada erro aponta a lição que ensina o assunto |
| UC43 | Participar do ranking | Aluno | 19.1 | Opcional |
| UC44 | Gerir turma | Professor | 20.1 | O aluno entra por convite |
| UC45 | Emitir certificado | Aluno | 20.2 | Código público de verificação |
| UC46 | Assinar plano | Aluno | 20.3 | O acesso muda após a confirmação do pagamento |
| UC47 | Conversar com a tutora | Aluno | 21.1, 21.2 | Limite de uso por aluno |

A história 14.4 é de infraestrutura. A 17.1 usa UC12 e UC25, e a 19.2 muda a regra de UC20; por isso não criam casos de uso.
