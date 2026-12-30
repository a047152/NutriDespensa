"""Repõe os dados da conta de demonstração.

Apaga os produtos, as dietas e a lista de compras da conta demo e volta a pôr os de conta_demo.json,
com o perfil e as metas. Só mexe nessa conta: entra com a palavra-passe dela e as regras do Firestore
não deixam escrever em mais nenhuma.

Precisa do Python 3.9 ou mais recente e do app/google-services.json. Não é preciso instalar mais nada.

    python scripts/conta_demo.py
"""
import getpass
import json
import socket
import sys
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
DADOS = Path(__file__).with_name("conta_demo.json")
TABELA_INSA = RAIZ / "app/src/main/assets/alimentos_genericos.json"
FIREBASE = RAIZ / "app/google-services.json"

COLECOES = ("products", "diets", "shopping")
NUTRIENTES = ("kcal", "fat", "saturates", "carbs", "sugars", "fiber", "protein", "salt")


class Erro(Exception):
    """Erro com uma mensagem para mostrar a quem corre o script."""


_enderecos = socket.getaddrinfo


def ipv4_primeiro(*args, **kwargs):
    """Em redes onde o IPv6 não responde, o Python ficava minutos à espera antes de tentar o IPv4."""
    return sorted(_enderecos(*args, **kwargs), key=lambda e: e[0] != socket.AF_INET)


socket.getaddrinfo = ipv4_primeiro


def pedir(url, corpo=None, token=None):
    cabecalhos = {"Content-Type": "application/json"}
    if token:
        cabecalhos["Authorization"] = f"Bearer {token}"
    dados = None if corpo is None else json.dumps(corpo).encode()
    try:
        with urllib.request.urlopen(urllib.request.Request(url, dados, cabecalhos), timeout=30) as r:
            return json.load(r)
    except urllib.error.HTTPError as e:
        try:
            motivo = json.load(e)["error"]["message"]
        except (ValueError, KeyError, TypeError):
            motivo = str(e)
        if "INVALID_LOGIN_CREDENTIALS" in motivo or "INVALID_PASSWORD" in motivo:
            raise Erro("A palavra-passe não está certa.") from e
        raise Erro(f"O Firebase recusou o pedido: {motivo}") from e
    except (urllib.error.URLError, TimeoutError) as e:
        raise Erro(f"Sem ligação ao Firebase: {getattr(e, 'reason', e)}") from e


def valor(v):
    """Um valor de Python no formato da API do Firestore."""
    if v is None:
        return {"nullValue": None}
    if isinstance(v, bool):
        return {"booleanValue": v}
    if isinstance(v, int):
        return {"integerValue": str(v)}
    if isinstance(v, float):
        return {"doubleValue": v}
    if isinstance(v, datetime):
        return {"timestampValue": v.isoformat()}
    if isinstance(v, str):
        return {"stringValue": v}
    if isinstance(v, list):
        return {"arrayValue": {"values": [valor(x) for x in v]}}
    return {"mapValue": {"fields": campos(v)}}


def campos(d):
    return {k: valor(v) for k, v in d.items()}


def preparar(dados, insa, agora):
    """Os documentos da conta demo, tal como a app os grava: {caminho: conteúdo}."""
    docs, produtos = {}, {}
    for p in dados["produtos"]:
        if "insa" in p:
            alimento = insa[p["insa"]]
            chave, id_, nome, valores, origem = p["insa"], f"insa-{p['insa']}", alimento["nome"], alimento, "INSA"
        else:
            chave, id_, nome, valores, origem = p["codigo"], f"demo-{p['codigo']}", p["nome"], p["por100"], "OFF"
        produtos[chave] = (id_, nome)
        docs[f"products/{id_}"] = {
            "name": nome,
            "brand": p.get("marca"),
            "barcode": p.get("codigo"),
            "per100": {n: None if valores.get(n) is None else float(valores[n]) for n in NUTRIENTES},
            "source": origem,
            "stock": "TO_BUY" if p.get("comprar") else "HAVE",
            "country": "PT",
            "unit": "100g",
            "packageAmount": float(p["embalagem"]) if "embalagem" in p else None,
            "packageUnit": p.get("medida", "g"),
            "quantity": p.get("quantidade", 1),
            "extraToBuy": 0,
            "unitsChosen": True,
            "inCart": False,
            "updatedAt": agora,
        }

    def item(ref, gramas):
        if ref in produtos:
            id_, nome = produtos[ref]
            return {"origin": "PANTRY", "refId": id_, "name": nome, "grams": float(gramas)}
        return {"origin": "INSA", "refId": ref, "name": insa[ref]["nome"], "grams": float(gramas)}

    for i, d in enumerate(dados["dietas"], 1):
        docs[f"diets/demo-{i}"] = {
            "name": d["nome"],
            "updatedAt": int(agora.timestamp() * 1000),
            "meals": [{"name": m, "items": [item(*x) for x in itens]} for m, itens in d["refeicoes"].items()],
        }
    return docs


def ids_existentes(base, colecao, token):
    """Caminhos completos dos documentos que a conta já tem nesta coleção."""
    nomes, pagina = [], ""
    while True:
        r = pedir(f"{base}/{colecao}?pageSize=300&mask.fieldPaths=name&pageToken={pagina}", token=token)
        nomes += [d["name"] for d in r.get("documents", [])]
        pagina = r.get("nextPageToken", "")
        if not pagina:
            return nomes


def main():
    if not FIREBASE.exists():
        raise Erro("Falta o app/google-services.json (vê “Instalar e correr” no README).")
    firebase = json.loads(FIREBASE.read_text(encoding="utf-8"))
    projeto = firebase["project_info"]["project_id"]
    chave = firebase["client"][0]["api_key"][0]["current_key"]
    dados = json.loads(DADOS.read_text(encoding="utf-8"))
    insa = {a["id"]: a for a in json.loads(TABELA_INSA.read_text(encoding="utf-8"))["alimentos"]}
    docs = preparar(dados, insa, datetime.now(timezone.utc))
    email = dados["conta"]

    print(f"Conta: {email}")
    sessao = pedir(
        f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={chave}",
        {"email": email, "password": getpass.getpass("Palavra-passe (não aparece ao escrever): "), "returnSecureToken": True},
    )
    token = sessao["idToken"]
    raiz = f"projects/{projeto}/databases/(default)/documents"
    pessoa = f"{raiz}/users/{sessao['localId']}"
    api = "https://firestore.googleapis.com/v1/"

    novos = {f"{pessoa}/{caminho}": conteudo for caminho, conteudo in docs.items()}
    atuais = [n for c in COLECOES for n in ids_existentes(api + pessoa, c, token)]
    print(f"A conta tem {len(atuais)} documentos. Vão ser substituídos por {len(dados['produtos'])} produtos e {len(dados['dietas'])} dietas.")
    if input("Escreve “sim” para continuar: ").strip().lower() != "sim":
        print("Nada foi mudado.")
        return

    utilizador = {"email": email, "activeDietId": "demo-1", **dados["utilizador"]}
    escritas = [{"delete": n} for n in atuais if n not in novos]
    escritas += [{"update": {"name": n, "fields": campos(c)}} for n, c in novos.items()]
    escritas.append({"update": {"name": pessoa, "fields": campos(utilizador)}, "updateMask": {"fieldPaths": list(utilizador)}})
    # Vai tudo de uma vez: ou fica tudo gravado, ou a conta fica como estava.
    pedir(f"{api}{raiz}:commit", {"writes": escritas}, token)
    print("Feito. Abre a app com internet para ver os dados repostos.")


if __name__ == "__main__":
    try:
        main()
    except Erro as e:
        sys.exit(str(e))
    except KeyboardInterrupt:
        sys.exit("\nCancelado.")
