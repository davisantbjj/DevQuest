# Histórias de usuário do DevQuest

São 66 histórias: 47 antes (MVP, partes 0 a 13) e 19 depois. O primeiro número é a parte que entrega a história.

## Antes: MVP

### Parte 0: Fundação

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 0.1 | Como desenvolvedor, quero subir o projeto com um comando | Web, API e banco respondem; o README explica o passo a passo | RNF09 |
| 0.2 | Como desenvolvedor, quero que cada envio ao GitHub seja testado | Lint, testes e build rodam no CI; com falha, o pull request não é integrado | RNF09 |

### Parte 1: Conta

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 1.1 | Como visitante, quero criar conta com nome, e-mail e senha | Exige aceite de termos e privacidade; e-mail repetido recebe a mesma resposta na tela | RF01 |
| 1.2 | Como visitante, quero confirmar meu e-mail | O link vale 24 horas e uma vez só; dá para pedir outro | RF01 |
| 1.3 | Como aluno, quero entrar e sair | Senha errada não revela se o e-mail existe; muitas tentativas geram espera | RF02 |
| 1.4 | Como dono do produto, quero acesso de administrador no primeiro deploy | A primeira conta administradora vem de variável de ambiente; aluno recebe 403 no painel | RF17 |

### Parte 2: Google e perfil

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 2.1 | Como visitante, quero entrar com Google | Conta com o mesmo e-mail confirmado é vinculada; se o e-mail local não estava confirmado, a senha antiga é apagada | RF02 |
| 2.2 | Como aluno, quero recuperar minha senha | O link vale 30 minutos; a troca encerra todas as sessões | RF02 |
| 2.3 | Como aluno novo, quero informar curso, nível, objetivos e tempo de estudo | Pergunta se quer começar do zero, descobrir o nível ou escolher trilhas; dá para pular o curso; o fuso vem do navegador; a tela aparece uma vez | RF03 |
| 2.4 | Como aluno, quero editar meu perfil e sair de todos os aparelhos | A mudança de fuso vale para os próximos dias, sem reescrever a sequência | RF04 |
| 2.5 | Como aluno, quero aceitar a nova versão dos termos quando ela mudar | O app pede o aceite no próximo acesso; versão e data ficam registradas | RF01 |

### Parte 3: Catálogo

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 3.1 | Como editor, quero montar áreas, trilhas, módulos e unidades | Dá para criar, renomear, reordenar e apagar itens vazios | RF18 |
| 3.2 | Como editor, quero definir pré-requisitos entre trilhas | Ciclos são recusados | RF05 |
| 3.3 | Como visitante, quero ver o catálogo antes de criar conta | Só aparecem trilhas publicadas, com nível, duração e pré-requisitos | RF05 |
| 3.4 | Como administrador, quero que cada mudança fique registrada | Autor, ação, alvo e data ficam na auditoria | RF19 |
| 3.5 | Como editor, quero montar jornadas com trilhas em ordem | Uma trilha pode estar em várias jornadas; o visitante vê as jornadas publicadas | proposta |
| 3.6 | Como administrador, quero publicar ou arquivar uma trilha | Só publica com ao menos uma lição publicada; arquivar tira do catálogo e preserva o progresso dos alunos | RF18 |

### Parte 4: Editor de lições

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 4.1 | Como editor, quero escrever a lição em blocos de texto, código, imagem e destaque | Imagem exige texto alternativo; salvar por cima de edição mais nova é recusado | RF07, RF18 |
| 4.2 | Como editor, quero ver a prévia como estudante | A prévia usa os mesmos componentes da tela do aluno | RF18 |
| 4.3 | Como revisor, quero aprovar ou devolver a lição | Devolver exige comentário e volta para rascunho; o histórico fica visível | RF18 |
| 4.4 | Como administrador, quero publicar e corrigir lições no ar | A versão nova substitui a anterior; quem está no meio termina a versão que abriu; uma versão aprovada pode voltar ao rascunho, com comentário | RF18 |
| 4.5 | Como editor, quero exigir outra lição antes desta | A lição exigida pode ser de outra trilha; ciclos são recusados | RF18 |
| 4.6 | Como administrador, quero tirar uma lição do ar | Some do mapa; tentativas, notas e XP continuam no histórico | RF18 |

### Parte 5: Questões

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 5.1 | Como editor, quero criar questões de escolha, lacuna e ordenação | Gabarito incompatível com a questão é recusado; a explicação é obrigatória | RF08 |
| 5.2 | Como editor, quero escrever dica e feedback por alternativa | Os dois aparecem na prévia | RF09 |
| 5.3 | Como editor, quero ligar questões a habilidades | Cada questão aceita uma ou mais habilidades | RF16 |

### Parte 6: Estudar

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 6.1 | Como aluno, quero iniciar uma trilha e ver o mapa | Cada lição aparece bloqueada, disponível, em andamento ou concluída | RF06 |
| 6.2 | Como aluno, quero parar e retomar a lição | As respostas já dadas continuam lá, em qualquer aparelho | RF07 |
| 6.3 | Como aluno, quero saber na hora se acertei e por quê | Acerto traz explicação; erro traz feedback e dica; o gabarito nunca chega antes ao navegador | RF09 |
| 6.4 | Como iniciante, quero seguir uma jornada e saber sempre o próximo passo | Ao concluir uma trilha, a próxima da jornada começa; sair da jornada não apaga progresso | proposta |
| 6.5 | Como aluno com experiência, quero abrir só a trilha que me interessa | Funciona sem jornada; pré-requisito não cumprido gera aviso, não bloqueio | RF06 |

### Parte 7: Concluir e ganhar XP

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 7.1 | Como aluno, quero concluir a lição e receber XP | Clique duplo, reenvio e refazer a lição não pagam de novo | RF10, RF11 |
| 7.2 | Como aluno, quero ver meu histórico | Lista com lição, nota, data e XP | RF16 |

### Parte 8: Níveis e sequência

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 8.1 | Como aluno, quero subir de nível | A tela mostra quanto falta para o próximo | RF12 |
| 8.2 | Como aluno, quero manter uma sequência de dias | 23h59 e 0h01 no fuso do aluno contam como dias diferentes; um dia sem estudo zera | RF13 |
| 8.3 | Como aluno, quero desbloquear conquistas | Cada uma é entregue uma vez e mostra o progresso até lá | RF15 |

### Parte 9: Missões e revisão

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 9.1 | Como aluno, quero missões do dia e da semana | A recompensa entra uma vez; o período segue o fuso do aluno | RF14 |
| 9.2 | Como aluno, quero revisar o que errei | A fila usa a versão publicada da questão e respeita os intervalos | seção 5 |

### Parte 10: Painel do aluno e nivelamento

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 10.1 | Como aluno, quero uma tela inicial com o próximo passo | Mostra próxima lição, missões, revisões e sequência | RF16 |
| 10.2 | Como aluno, quero ver meu desempenho por habilidade | O percentual usa só primeiras tentativas | RF16 |
| 10.3 | Como aluno com experiência, quero provar que domino um módulo e pular | Com 80% as lições são dispensadas sem XP; abaixo disso, vejo o que estudar e tento no dia seguinte | proposta |
| 10.4 | Como aluno novo, quero escolher entre começar do zero e descobrir meu nível | O teste se ajusta às respostas, pode ser retomado e mostra o nível por trilha; o aluno confirma ou antecipa o ponto de partida | pedido em 29/12 |

### Parte 11: PWA

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 11.1 | Como aluno, quero instalar o DevQuest no celular | Instala pelo navegador, com ícone e tela própria | RF20 |
| 11.2 | Como aluno, quero ler lições baixadas sem internet | O app avisa que está offline; as respostas ficam na fila e são corrigidas quando a conexão volta; sair da conta apaga o que foi baixado | RF20 |

### Parte 12: Usuários e LGPD

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 12.1 | Como administrador, quero gerir papéis, bloquear contas e consultar a auditoria | O último administrador não pode perder o papel; bloquear encerra as sessões | RF17, RF19 |
| 12.2 | Como aluno, quero baixar meus dados e excluir minha conta | A exclusão apaga dados pessoais e mantém só estatísticas sem identificação | RNF06 |

### Parte 13: Lançamento

| ID | História | Aceite | Requisito |
|---|---|---|---|
| 13.1 | Como dono do produto, quero produção com backup e alertas | Uma restauração de backup foi testada; erro e lentidão geram aviso | RNF12, RNF13 |

## Depois do MVP

Propostas, a revisar quando cada parte chegar.

### Parte 14: Laboratório de código

| ID | História | Aceite |
|---|---|---|
| 14.1 | Como aluno, quero escrever e executar código no navegador | Vejo a saída e o resultado dos testes visíveis; executar não dá XP |
| 14.2 | Como aluno, quero enviar minha solução e receber XP | Só passa com todos os testes, inclusive os ocultos; o XP entra uma vez |
| 14.3 | Como editor, quero criar um exercício de código com testes | Cada teste é visível ou oculto e tem dica; só publica se a solução de referência passar |
| 14.4 | Como dono do produto, quero que o código do aluno rode isolado | Sem internet nem acesso ao banco; tempo e memória limitados; o ambiente é destruído ao fim |

### Parte 15: Explicação de erros

| ID | História | Aceite |
|---|---|---|
| 15.1 | Como aluno, quero entender um erro de sintaxe | Mostra a linha, a explicação em português e um exemplo correto |
| 15.2 | Como aluno, quero entender um erro de sentido no código | Explica tipos trocados, nomes inexistentes e construções proibidas ou exigidas pelo exercício |
| 15.3 | Como editor, quero manter o catálogo de erros | Cada erro aponta uma explicação e a lição que ensina o assunto; erros sem explicação aparecem em uma lista |
| 15.4 | Como aluno, quero que meus erros de código voltem na revisão | O erro conta para a habilidade ligada a ele e entra na fila de revisão |

### Parte 16: Chefões e projetos

| ID | História | Aceite |
|---|---|---|
| 16.1 | Como aluno, quero enfrentar um chefão no fim do módulo | O desafio junta habilidades do módulo e só abre com as lições concluídas ou dispensadas |
| 16.2 | Como aluno, quero entregar um projeto em etapas | Cada etapa tem critérios próprios, e o progresso fica salvo entre elas |

### Parte 17: Catálogo ampliado

| ID | História | Aceite |
|---|---|---|
| 17.1 | Como aluno, quero novas trilhas, como Linux, Docker e Python | A trilha é publicada pelo painel, sem mudar código |

### Parte 18: Trilha de IA aplicada

| ID | História | Aceite |
|---|---|---|
| 18.1 | Como aluno, quero praticar RAG no laboratório | Os exercícios usam modelo aberto e respostas gravadas, sem API paga |

### Parte 19: Ranking e revisão adaptativa

| ID | História | Aceite |
|---|---|---|
| 19.1 | Como aluno, quero participar de uma liga se eu quiser | A participação é opcional e pode ser desligada; quem está fora não aparece |
| 19.2 | Como aluno, quero que a revisão se ajuste ao meu desempenho | O intervalo muda conforme meus acertos em cada habilidade |

### Parte 20: Turmas e planos pagos

| ID | História | Aceite |
|---|---|---|
| 20.1 | Como professor, quero criar uma turma e acompanhar os alunos | O aluno entra por convite e sabe o que o professor pode ver |
| 20.2 | Como aluno, quero um certificado da trilha concluída | O certificado tem um código que qualquer pessoa pode verificar |
| 20.3 | Como aluno, quero assinar e cancelar um plano | O acesso só muda depois da confirmação do pagamento; cancelar vale ao fim do período pago |

### Parte 21: Tutora com IA

| ID | História | Aceite |
|---|---|---|
| 21.1 | Como aluno, quero tirar dúvidas com a tutora | A resposta cita as lições usadas e não entrega o gabarito |
| 21.2 | Como dono do produto, quero limitar o gasto com IA | Há um limite por aluno; ao chegar nele, a tutora avisa e não chama a API |
