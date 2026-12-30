# Pôr o DevQuest no ar

Tudo roda em uma máquina Linux só, com Docker: o Caddy (HTTPS), a tela, a API e o PostgreSQL. Serve para processador ARM ou AMD. O passo a passo usa uma máquina da Oracle Cloud, mas só o passo 1 depende dela.

| Memória da máquina | O que fazer |
|---|---|
| 2 GB ou mais | Nada: os valores prontos servem |
| 1 GB | `API_MEMORY=600m` no `.env` e 2 GB de [memória de troca](#máquina-de-1-gb) |

Hoje a Oracle oferece, sem custo, até 2 núcleos e 12 GB em máquinas ARM (Ampere A1), ou 1 GB nas AMD Micro ([limites](https://docs.oracle.com/en-us/iaas/Content/FreeTier/resourceref.htm)). Ela pode desligar uma máquina gratuita que passe 7 dias quase parada. Por isso, configure os [avisos](#6-avisos) e a [cópia fora da máquina](#5-cópias-de-segurança).

## 1. Máquina

1. Na lista de segurança da sub-rede (**Networking > Virtual cloud networks**), libere a entrada, de `0.0.0.0/0`, nas portas TCP 80 e 443 e UDP 443. Deixe a 22 só para o seu IP, se ele for fixo. Não libere mais nenhuma: o banco e a API não ficam expostos.
2. Reserve o IP público, para ele não mudar se a máquina for recriada.
3. Entre por SSH e instale o Docker com o Compose, pelo [guia do seu sistema](https://docs.docker.com/engine/install/). Deixe seu usuário usá-lo e entre de novo na máquina:

   ```
   sudo usermod -aG docker $USER
   ```

As imagens da Oracle já vêm com um firewall próprio dentro da máquina. As portas que o Docker publica passam por ele sem mudança. Se você recarregar as regras do firewall, reinicie o Docker em seguida (`sudo systemctl restart docker`), que põe as dele de volta.

## 2. Endereço

Aponte o domínio para o IP público, com um registro `A`. O HTTPS exige um nome: só com o IP, o site não instala no celular nem funciona sem internet. Sem domínio próprio, um subdomínio gratuito, como os do [DuckDNS](https://www.duckdns.org), serve para testar.

Confira antes de seguir: `ping seudominio.com.br` precisa mostrar o IP da máquina.

## 3. Instalar

```
git clone https://github.com/davisantbjj/DevQuest.git
cd DevQuest/infra/producao
./instalar.sh
```

Na primeira vez, ele cria o arquivo `.env` com uma senha de banco ao acaso e para. Preencha `DOMAIN`, `ADMIN_EMAIL` e `ADMIN_PASSWORD` e rode `./instalar.sh` de novo. Ele baixa as imagens, sobe tudo, pede o certificado e agenda a cópia diária e os avisos.

As imagens prontas saem do GitHub em **Actions > Imagens > Run workflow**, na `main`. Na primeira vez, abra cada pacote (`devquest-api` e `devquest-web`) no GitHub e, em **Package settings**, mude a visibilidade para pública. Se a máquina não conseguir baixá-las, `instalar.sh` monta as imagens nela mesma, o que pede uns 4 GB de memória.

Abra o site, entre como administrador, apague `ADMIN_EMAIL` e `ADMIN_PASSWORD` do `.env` e rode `./instalar.sh` mais uma vez. A conta continua, e a senha deixa de ficar escrita na máquina.

## 4. E-mail e Google

**E-mail.** Sem ele, ninguém confirma o cadastro nem recupera a senha. Qualquer serviço com SMTP e STARTTLS serve. A Oracle bloqueia a porta 25, então use a 587.

| Serviço | Sem custo | Onde pegar os dados |
|---|---|---|
| [Email Delivery](https://docs.oracle.com/en-us/iaas/Content/Email/Concepts/overview.htm), da própria Oracle | 3.000 por mês | Crie um remetente aprovado e uma credencial SMTP; o endereço aparece em **Email Delivery > Configuration** |
| [Brevo](https://www.brevo.com/en/free-smtp-server/) | 300 por dia | **SMTP & API**; o envio precisa ser ativado pelo suporte deles |

Nos dois, cadastre o domínio e crie os registros SPF e DKIM que o serviço mostrar, senão as mensagens caem no spam. Preencha as linhas `SMTP_` e `MAIL_FROM` do `.env` e rode `./instalar.sh`. Para testar, crie uma conta no site com outro e-mail seu.

**Google.** Siga o [README principal](../../README.md#ligar-o-login-com-google), com o endereço de redirecionamento `https://SEU_DOMINIO/api/v1/auth/google/callback`.

## 5. Cópias de segurança

Todo dia, às 3h30, `copiar.sh` guarda o banco e as imagens das lições em `~/devquest-copias` e apaga as cópias com mais de 14 dias.

Uma cópia que só existe na própria máquina some com ela. Para mandar outra via ao Object Storage da Oracle (20 GB sem custo):

1. Crie um bucket **privado**.
2. No bucket, crie uma [solicitação pré-autenticada](https://docs.oracle.com/en-us/iaas/Content/Object/Tasks/usingpreauthenticatedrequests_topic-To_create_a_preauthenticated_request_for_all_objects_in_a_bucket.htm) para o **Bucket**, com **Permit object writes** e sem listagem. A validade padrão é de uma semana: escolha um ano e anote a data.
3. Copie o endereço, que só aparece uma vez, para `BACKUP_UPLOAD_URL`, e rode `./copiar.sh` para conferir.
4. Crie no bucket uma regra de ciclo de vida que apague objetos com mais de 14 dias.

As cópias têm dados pessoais. Não as guarde em lugar público nem por mais tempo que o necessário.

### Restaurar

```
./restaurar.sh ~/devquest-copias/devquest-AAAAMMDDTHHMMSSZ.tar
```

O script guarda o estado atual, troca o banco e as imagens e exclui de novo quem já tinha excluído a conta depois daquela cópia, como a LGPD pede.

**Em uma máquina nova**, faça os passos 1 a 3 e depois restaure. Nesse caso não há como o script saber quem excluiu a conta depois da última cópia. Procure no histórico do serviço de e-mail as mensagens "Sua conta no DevQuest foi excluída" enviadas desde então e refaça essas exclusões:

```
docker compose exec db psql -U devquest -c "SELECT id FROM users WHERE email = 'pessoa@exemplo.com'"
ERASE_AGAIN=codigo1,codigo2 docker compose up -d --wait
```

## 6. Avisos

Com `ALERT_EMAIL` preenchido, `vigiar.py` olha a máquina a cada 10 minutos e manda um e-mail, no máximo um por hora, se houver:

- um serviço fora do ar;
- erros da API ou pedidos com falha do servidor;
- lentidão: ao menos 5 pedidos, e 5% do total, acima de 2 segundos;
- menos de 10% de disco livre;
- cópia de segurança com mais de 36 horas.

Se a máquina inteira cair, ela não avisa ninguém. Crie também um monitor externo, como o [UptimeRobot](https://uptimerobot.com), para `https://SEU_DOMINIO/api/actuator/health`.

## 7. Dia a dia

| Para | Comando |
|---|---|
| Pôr no ar a versão nova | Publique as imagens (passo 3) e rode `./atualizar.sh`, que antes faz uma cópia |
| Aplicar uma mudança no `.env` | `./instalar.sh` |
| Ver a situação | `docker compose ps` |
| Ver os erros da API | `docker compose logs --since 1h api` |
| Voltar à versão anterior | `DEVQUEST_VERSION` com o código completo do commit e `./instalar.sh`. Se a versão nova mudou o banco, restaure também a cópia feita antes dela |

`docker compose down -v` apaga o banco e as imagens. Para só parar, use `docker compose stop`.

### Máquina de 1 GB

```
sudo fallocate -l 2G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
```

## Antes de abrir ao público

- Trocar os termos e a política de privacidade provisórios pelos definitivos, com o nome e o contato de quem responde pelo site.
- Publicar esse contato também para quem está bloqueado, que não consegue baixar os dados nem excluir a conta sozinho.

## Testar esta pasta

`./testar.sh` sobe a produção em `localhost`, com volumes próprios, e confere o HTTPS, o login, a cópia, a restauração e o vigia. O CI roda o mesmo.
