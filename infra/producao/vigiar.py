#!/usr/bin/env python3
"""Olha os últimos 10 minutos do site e avisa por e-mail se algo vai mal. Roda pelo timer devquest-vigia.

Só vê a máquina por dentro: se ela cair, quem avisa é o monitor externo do README.
"""
import json
import shutil
import smtplib
import ssl
import subprocess
import sys
import time
from email.message import EmailMessage
from email.utils import parseaddr
from pathlib import Path

PASTA = Path(__file__).resolve().parent
ULTIMO_AVISO = Path.home() / ".devquest-ultimo-aviso"
LENTO_MS = 2000


def compose(*args):
    pronto = subprocess.run(["docker", "compose", *args], cwd=str(PASTA), stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE, universal_newlines=True)
    if pronto.returncode:
        raise RuntimeError(pronto.stderr.strip())
    return pronto.stdout


def problemas_no_log(linhas):
    erros, falhas, pedidos, lentos = 0, 0, 0, 0
    for linha in linhas:
        try:
            item = json.loads(linha)
        except ValueError:
            continue
        nivel = item.get("log", {}).get("level") or item.get("log.level")
        if nivel == "ERROR":
            erros += 1
        if "durationMs" in item:
            pedidos += 1
            falhas += int(item.get("status", 0)) >= 500
            lentos += int(item["durationMs"]) >= LENTO_MS
    achados = []
    if erros or falhas:
        achados.append("%d erro(s) no log e %d pedido(s) com falha do servidor." % (erros, falhas))
    # Um pedido lento sozinho é ruído, como o primeiro depois de uma atualização.
    if lentos >= 5 and lentos * 20 >= pedidos:
        achados.append("%d de %d pedidos levaram mais de %d segundos." % (lentos, pedidos, LENTO_MS // 1000))
    return achados


def problemas_nos_servicos():
    achados = []
    for servico in ("proxy", "web", "api", "db"):
        codigo = compose("ps", "-a", "-q", servico).strip()
        estado = "não existe"
        if codigo:
            formato = "{{if .State.Health}}{{.State.Health.Status}}{{else}}{{.State.Status}}{{end}}"
            estado = subprocess.run(["docker", "inspect", "-f", formato, codigo], stdout=subprocess.PIPE,
                                    universal_newlines=True).stdout.strip()
        if estado not in ("healthy", "starting"):
            achados.append("O serviço %s está fora do ar (%s)." % (servico, estado))
    return achados


def problemas_na_maquina(ambiente):
    achados = []
    disco = shutil.disk_usage(str(PASTA))
    if disco.free < disco.total * 0.1:
        achados.append("Resta menos de 10%% do disco (%.1f GB)." % (disco.free / 1e9))
    copias = Path(ambiente.get("BACKUP_DIR") or Path.home() / "devquest-copias")
    datas = [copia.stat().st_mtime for copia in copias.glob("devquest-*.tar")]
    if datas and time.time() - max(datas) > 36 * 3600:
        achados.append("A última cópia de segurança tem mais de 36 horas.")
    return achados


def enviar(ambiente, achados):
    mensagem = EmailMessage()
    mensagem["Subject"] = "DevQuest: algo precisa de atenção"
    remetente = ambiente.get("MAIL_FROM") or "nao-responda@" + ambiente["DOMAIN"]
    mensagem["From"] = remetente
    mensagem["To"] = ambiente["ALERT_EMAIL"]
    mensagem.set_content("https://%s\n\n%s\n\nPara investigar, na máquina, em %s:\n  docker compose ps\n"
                         "  docker compose logs --since 1h api\n"
                         % (ambiente["DOMAIN"], "\n".join("- " + achado for achado in achados), PASTA))
    with smtplib.SMTP(ambiente["SMTP_HOST"], int(ambiente.get("SMTP_PORT") or 587), timeout=20) as servidor:
        servidor.starttls(context=ssl.create_default_context())
        servidor.login(ambiente["SMTP_USERNAME"], ambiente["SMTP_PASSWORD"])
        servidor.send_message(mensagem, from_addr=parseaddr(remetente)[1])


def main():
    linhas = compose("config", "--environment").splitlines()
    ambiente = dict(linha.split("=", 1) for linha in linhas if "=" in linha)
    achados = problemas_nos_servicos() + problemas_na_maquina(ambiente)
    achados += problemas_no_log(compose("logs", "--no-log-prefix", "--since", "10m", "api").splitlines())
    if not achados:
        print("Tudo certo.")
        return 0
    print("\n".join(achados))
    if not (ambiente.get("ALERT_EMAIL") and ambiente.get("SMTP_HOST")):
        return 1
    # No máximo um aviso por hora, para um problema longo não encher a caixa.
    if ULTIMO_AVISO.exists() and time.time() - ULTIMO_AVISO.stat().st_mtime < 3600:
        return 1
    enviar(ambiente, achados)
    ULTIMO_AVISO.touch()
    return 1


if __name__ == "__main__":
    sys.exit(main())
