"""Gera relatório Markdown em pt-BR a partir de pacotes JSON do Contraprova.

Uso:
    python scripts/analisar_registro.py arquivo1.json [arquivo2.json ...] [--saida relatorio.md]
"""

from __future__ import annotations

import argparse
import json
import math
import statistics
import sys
from collections import Counter, defaultdict
from datetime import datetime
from pathlib import Path
from typing import Any

FORMATO_ESPERADO = "contraprova-registro"
META_CONVERSAS_CP6 = 5
META_ANALISES_CP6 = 5
META_DIAS_CP6 = 3

CRITERIOS_ANALISE = {
    "CAPACIDADE_PAGAMENTO": "Capacidade de pagamento",
    "EVIDENCIAS": "Evidências e consistência",
    "RISCO": "Risco e mitigação",
    "JUSTIFICATIVA": "Justificativa",
    "INCERTEZA": "Incerteza e confiança",
}

RUBRICAS_CONVERSA = {
    "consultiva": {
        "descoberta": "Descoberta e perguntas",
        "escuta": "Escuta ativa",
        "clareza": "Clareza",
        "objecoes": "Tratamento de objeções",
        "etica_compliance": "Ética e compliance",
        "proximo_passo": "Próximo passo",
    },
    "cobranca": {
        "diagnostico_divida": "Diagnóstico da dívida",
        "acolhimento_firmeza": "Acolhimento e firmeza",
        "viabilidade_proposta": "Viabilidade da proposta",
        "clareza_contratual": "Clareza do acordo",
        "formalizacao": "Prazo e formalização",
        "etica_respeito": "Ética e respeito",
    },
    "prospeccao": {
        "qualificacao": "Qualificação",
        "gancho": "Gancho de atenção",
        "proposta_valor": "Proposta de valor",
        "contorno_objecao": "Objeção inicial",
        "chamada_acao": "Compromisso",
        "etica_tempo": "Ética e respeito ao tempo",
    },
}

RUBRICA_POR_SITUACAO = {
    "cobranca_atraso": "cobranca",
    "relacionamento_inicial": "prospeccao",
    "falta_interesse": "prospeccao",
}

PERGUNTAS_IA = {
    "cliente_real": "O cliente pareceu uma pessoa de verdade?",
    "contraprova_util": "A contraprova fez você pensar?",
    "avaliacao_justa": "A avaliação foi justa?",
}


def _como_dict(valor: Any) -> dict[str, Any]:
    return valor if isinstance(valor, dict) else {}


def _como_lista(valor: Any) -> list[Any]:
    return valor if isinstance(valor, list) else []


def _como_int(valor: Any, padrao: int = 0) -> int:
    if isinstance(valor, bool):
        return padrao
    if isinstance(valor, int):
        return valor
    if isinstance(valor, float) and math.isfinite(valor):
        return int(valor)
    if isinstance(valor, str):
        try:
            return int(valor.strip())
        except ValueError:
            return padrao
    return padrao


def _como_float(valor: Any, padrao: float = 0.0) -> float:
    if isinstance(valor, bool):
        return padrao
    if isinstance(valor, (int, float)) and math.isfinite(valor):
        return float(valor)
    if isinstance(valor, str):
        try:
            numero = float(valor.strip().replace(",", "."))
            return numero if math.isfinite(numero) else padrao
        except ValueError:
            return padrao
    return padrao


def _como_texto(valor: Any, padrao: str = "") -> str:
    if valor is None:
        return padrao
    return str(valor)


def _data_local(ms: int) -> datetime:
    return datetime.fromtimestamp(ms / 1000.0).astimezone()


def _formatar_data(ms: int | None) -> str:
    if not ms:
        return "—"
    try:
        return _data_local(ms).strftime("%d/%m/%Y")
    except (OSError, OverflowError, ValueError):
        return "—"


def _formatar_data_hora(ms: int | None) -> str:
    if not ms:
        return "—"
    try:
        return _data_local(ms).strftime("%d/%m/%Y %H:%M")
    except (OSError, OverflowError, ValueError):
        return "—"


def _celula(texto: Any) -> str:
    limpo = _como_texto(texto).replace("\r", " ").replace("\n", " ").replace("|", "\\|")
    return " ".join(limpo.split())


def _percentil(valores: list[float], p: float) -> float:
    """Percentil nearest-rank (p em 0..1)."""
    if not valores:
        return 0.0
    ordenados = sorted(valores)
    indice = max(0, min(len(ordenados) - 1, math.ceil(p * len(ordenados)) - 1))
    return ordenados[indice]


def _formatar_numero(valor: float, casas: int = 2) -> str:
    return f"{valor:.{casas}f}".replace(".", ",")


def carregar_pacote(caminho: Path) -> tuple[str, dict[str, Any]]:
    try:
        conteudo = caminho.read_text(encoding="utf-8")
    except OSError as exc:
        raise ValueError(f"{caminho}: não foi possível ler o arquivo ({exc.strerror or exc}).") from exc
    try:
        dados = json.loads(conteudo)
    except json.JSONDecodeError as exc:
        raise ValueError(f"{caminho}: JSON inválido ({exc.msg}).") from exc
    if not isinstance(dados, dict) or dados.get("formato") != FORMATO_ESPERADO:
        raise ValueError(f"{caminho}: formato inválido (esperado '{FORMATO_ESPERADO}').")
    return caminho.name, dados


def mesclar_pacotes(pacotes: list[tuple[str, dict[str, Any]]]) -> dict[str, Any]:
    mais_recente_nome, mais_recente = max(
        pacotes,
        key=lambda item: _como_int(item[1].get("geradoEm")),
    )

    def juntar_sessoes(chave: str) -> list[dict[str, Any]]:
        por_id: dict[str, tuple[int, int, dict[str, Any]]] = {}
        sem_id: list[dict[str, Any]] = []
        for _nome, pacote in pacotes:
            gerado_em = _como_int(pacote.get("geradoEm"))
            for bruto in _como_lista(pacote.get(chave)):
                sessao = _como_dict(bruto)
                if not sessao:
                    continue
                sessao_id = _como_texto(sessao.get("id")).strip()
                if not sessao_id:
                    sem_id.append(sessao)
                    continue
                atualizada_em = _como_int(sessao.get("atualizadaEm"))
                chave_ordem = (atualizada_em, gerado_em)
                atual = por_id.get(sessao_id)
                if atual is None or chave_ordem >= (atual[0], atual[1]):
                    por_id[sessao_id] = (atualizada_em, gerado_em, sessao)
        return [item[2] for item in por_id.values()] + sem_id

    eventos_vistos: set[tuple[int, str, tuple[tuple[str, str], ...]]] = set()
    eventos: list[dict[str, Any]] = []
    for _nome, pacote in pacotes:
        for bruto in _como_lista(pacote.get("eventos")):
            ev = _como_dict(bruto)
            if not ev:
                continue
            quando = _como_int(ev.get("quando"))
            tipo = _como_texto(ev.get("tipo"))
            detalhes_raw = _como_dict(ev.get("detalhes"))
            detalhes = {str(k): _como_texto(v) for k, v in detalhes_raw.items()}
            assinatura = (quando, tipo, tuple(sorted(detalhes.items())))
            if assinatura in eventos_vistos:
                continue
            eventos_vistos.add(assinatura)
            eventos.append({"quando": quando, "tipo": tipo, "detalhes": detalhes})
    eventos.sort(key=lambda e: e["quando"])

    return {
        "quantidade_arquivos": len(pacotes),
        "nome_mais_recente": mais_recente_nome,
        "gerado_em_mais_recente": _como_int(mais_recente.get("geradoEm")),
        "aparelho": _como_dict(mais_recente.get("aparelho")),
        "calibracao": _como_lista(mais_recente.get("calibracao")),
        "conversas": juntar_sessoes("conversas"),
        "analises": juntar_sessoes("analises"),
        "eventos": eventos,
    }


def _nomes_criterios_conversa(sessao: dict[str, Any]) -> dict[str, str]:
    avaliacao = _como_dict(sessao.get("avaliacao"))
    if avaliacao:
        rubrica_id = _como_texto(avaliacao.get("rubricaId"))
        return RUBRICAS_CONVERSA.get(rubrica_id, RUBRICAS_CONVERSA["consultiva"])
    origem = _como_texto(sessao.get("origem"), "CASO")
    if origem == "ENCONTRO" and sessao.get("nivelDificuldade") is not None:
        rubrica_id = RUBRICA_POR_SITUACAO.get(_como_texto(sessao.get("situacaoId")), "consultiva")
        return RUBRICAS_CONVERSA.get(rubrica_id, RUBRICAS_CONVERSA["consultiva"])
    return RUBRICAS_CONVERSA["consultiva"]


def _coletar_divergencias(
    conversas: list[dict[str, Any]],
    analises: list[dict[str, Any]],
) -> tuple[list[dict[str, Any]], int]:
    linhas: list[dict[str, Any]] = []
    comparados = 0

    for sessao in analises:
        autor = _como_dict(sessao.get("calibracao"))
        notas_autor = _como_dict(autor.get("notas"))
        avaliacao = _como_dict(sessao.get("avaliacao"))
        if not notas_autor or not avaliacao:
            continue
        notas_ia: dict[str, int] = {}
        for item in _como_lista(avaliacao.get("criterios")):
            crit = _como_dict(item)
            chave = _como_texto(crit.get("criterio"))
            if chave and "pontos" in crit:
                notas_ia[chave] = _como_int(crit.get("pontos"))
        comentario = _como_texto(autor.get("comentario")).strip()
        sessao_id = _como_texto(sessao.get("id"), "—")
        for crit_id, nota_autor_raw in notas_autor.items():
            if crit_id not in notas_ia:
                continue
            comparados += 1
            nota_autor = _como_int(nota_autor_raw)
            nota_ia = notas_ia[crit_id]
            diferenca = nota_ia - nota_autor
            if diferenca == 0:
                continue
            linhas.append(
                {
                    "sessao": sessao_id,
                    "criterio": CRITERIOS_ANALISE.get(crit_id, crit_id),
                    "autor": nota_autor,
                    "ia": nota_ia,
                    "diferenca": diferenca,
                    "comentario": comentario,
                }
            )

    for sessao in conversas:
        autor = _como_dict(sessao.get("calibracao"))
        notas_autor = _como_dict(autor.get("notas"))
        avaliacao = _como_dict(sessao.get("avaliacao"))
        if not notas_autor or not avaliacao:
            continue
        nomes = _nomes_criterios_conversa(sessao)
        notas_ia = {}
        for item in _como_lista(avaliacao.get("criterios")):
            crit = _como_dict(item)
            chave = _como_texto(crit.get("criterioId"))
            if chave and "nota" in crit:
                notas_ia[chave] = _como_int(crit.get("nota"))
        comentario = _como_texto(autor.get("comentario")).strip()
        sessao_id = _como_texto(sessao.get("id"), "—")
        for crit_id, nota_autor_raw in notas_autor.items():
            if crit_id not in notas_ia:
                continue
            comparados += 1
            nota_autor = _como_int(nota_autor_raw)
            nota_ia = notas_ia[crit_id]
            diferenca = nota_ia - nota_autor
            if diferenca == 0:
                continue
            linhas.append(
                {
                    "sessao": sessao_id,
                    "criterio": nomes.get(crit_id, crit_id),
                    "autor": nota_autor,
                    "ia": nota_ia,
                    "diferenca": diferenca,
                    "comentario": comentario,
                }
            )

    linhas.sort(key=lambda item: (-abs(item["diferenca"]), item["sessao"], item["criterio"]))
    return linhas, comparados


def _timestamps_uso(dados: dict[str, Any]) -> list[int]:
    stamps: list[int] = []
    for ev in dados["eventos"]:
        if ev["quando"] > 0:
            stamps.append(ev["quando"])
    for sessao in dados["conversas"] + dados["analises"]:
        for campo in ("criadaEm", "atualizadaEm"):
            valor = _como_int(sessao.get(campo))
            if valor > 0:
                stamps.append(valor)
        for campo in ("calibracao", "opiniaoIa"):
            obj = _como_dict(sessao.get(campo))
            valor = _como_int(obj.get("criadaEm"))
            if valor > 0:
                stamps.append(valor)
    return stamps


def gerar_relatorio(dados: dict[str, Any]) -> str:
    linhas: list[str] = ["# Relatório de Registro do Contraprova", ""]

    # 1. Resumo
    linhas.append("## 1. Resumo")
    aparelho = dados["aparelho"]
    versao_app = _como_texto(aparelho.get("versaoApp"), "desconhecida")
    build = aparelho.get("build")
    versao_str = f"{versao_app} (build {build})" if build is not None else versao_app
    stamps = _timestamps_uso(dados)
    if stamps:
        periodo = f"{_formatar_data(min(stamps))} a {_formatar_data(max(stamps))}"
        dias_uso = len({_data_local(ts).date() for ts in stamps})
    else:
        periodo = "—"
        dias_uso = 0

    conversas = dados["conversas"]
    analises = dados["analises"]
    conv_nota_autor = sum(1 for s in conversas if isinstance(s.get("calibracao"), dict))
    anal_nota_autor = sum(1 for s in analises if isinstance(s.get("calibracao"), dict))
    conv_opiniao = sum(1 for s in conversas if isinstance(s.get("opiniaoIa"), dict))
    anal_opiniao = sum(1 for s in analises if isinstance(s.get("opiniaoIa"), dict))

    linhas.extend(
        [
            "",
            f"- Versão do app: {versao_str}",
            f"- Período: {periodo}",
            f"- Dias com uso: {dias_uso}",
            f"- Conversas: {len(conversas)} ({conv_nota_autor} com nota do autor, {conv_opiniao} com nota para a IA)",
            f"- Análises: {len(analises)} ({anal_nota_autor} com nota do autor, {anal_opiniao} com nota para a IA)",
            "",
        ]
    )

    # 2. Autor × IA por critério
    linhas.append("## 2. Autor × IA por critério")
    linhas.append("")
    if dados["quantidade_arquivos"] > 1:
        data_ref = _formatar_data_hora(dados["gerado_em_mais_recente"])
        linhas.append(
            f"_Nota: com múltiplos arquivos, esta seção usa apenas o campo `calibracao` do arquivo mais recente "
            f"(`{dados['nome_mais_recente']}`, gerado em {data_ref})._"
        )
        linhas.append("")

    grupos = [_como_dict(g) for g in dados["calibracao"] if _como_dict(g)]
    if not grupos:
        linhas.extend(["Sem dados.", ""])
    else:
        for grupo in grupos:
            regua = _como_texto(grupo.get("regua"), "—")
            versao_av = _como_texto(grupo.get("versaoAvaliador"), "—") or "—"
            modelo_av = _como_texto(grupo.get("modeloAvaliador"), "—") or "—"
            sessoes_grupo = _como_int(grupo.get("sessoes"))
            linhas.append(
                f"### {regua} | avaliador: {versao_av} | modelo: {modelo_av} ({sessoes_grupo} sessões)"
            )
            linhas.append("")
            criterios = [_como_dict(c) for c in _como_lista(grupo.get("criterios")) if _como_dict(c)]
            if not criterios:
                linhas.extend(["Sem dados.", ""])
                continue
            linhas.append("| Critério | Sessões | Erro médio | Tolerância | IA acima | IA abaixo | Status |")
            linhas.append("| --- | ---: | ---: | ---: | ---: | ---: | --- |")
            for crit in criterios:
                nome = _celula(crit.get("nome", "—"))
                sessoes_c = _como_int(crit.get("sessoes"))
                erro_medio = _como_float(crit.get("erroMedio"))
                if "tolerancia" in crit and crit.get("tolerancia") is not None:
                    tolerancia = _como_int(crit.get("tolerancia"))
                else:
                    tolerancia = _como_int(crit.get("maximo")) // 10
                ia_acima = _como_int(crit.get("iaAcima"))
                ia_abaixo = _como_int(crit.get("iaAbaixo"))
                dentro = bool(crit.get("dentroDaTolerancia", False))
                status = "dentro" if dentro else "fora"
                linhas.append(
                    f"| {nome} | {sessoes_c} | {_formatar_numero(erro_medio)} | {tolerancia} | {ia_acima} | {ia_abaixo} | {status} |"
                )
            linhas.append("")

    # 3. Maiores divergências
    linhas.append("## 3. Maiores divergências")
    linhas.append("")
    todas_divergencias, criterios_comparados = _coletar_divergencias(conversas, analises)
    divergencias = todas_divergencias[:10]
    if not divergencias:
        if criterios_comparados == 0:
            linhas.extend(["Sem dados.", ""])
        else:
            linhas.extend(["Nenhuma divergência (todas as notas coincidiram).", ""])
    else:
        linhas.append("| Sessão | Critério | Autor | IA | Diferença (IA − autor) | Comentário do autor |")
        linhas.append("| --- | --- | ---: | ---: | ---: | --- |")
        for div in divergencias:
            diff_str = f"{div['diferenca']:+d}" if div["diferenca"] != 0 else "0"
            linhas.append(
                f"| {_celula(div['sessao'])} | {_celula(div['criterio'])} | {div['autor']} | {div['ia']} | {diff_str} | {_celula(div['comentario']) or '—'} |"
            )
        linhas.append("")

    # 4. Nota para a IA
    linhas.append("## 4. Nota para a IA")
    linhas.append("")
    notas_por_pergunta: dict[str, list[int]] = defaultdict(list)
    comentarios_ia: list[tuple[int, str, str]] = []
    for sessao in conversas + analises:
        opiniao = _como_dict(sessao.get("opiniaoIa"))
        if not opiniao:
            continue
        for pid, nota_raw in _como_dict(opiniao.get("notas")).items():
            notas_por_pergunta[str(pid)].append(_como_int(nota_raw))
        comentario = _como_texto(opiniao.get("comentario")).strip()
        if comentario:
            comentarios_ia.append(
                (
                    _como_int(opiniao.get("criadaEm")),
                    _como_texto(sessao.get("id"), "—"),
                    comentario,
                )
            )
    if not notas_por_pergunta and not comentarios_ia:
        linhas.extend(["Sem dados.", ""])
    else:
        if notas_por_pergunta:
            linhas.append("| Pergunta | Respostas | Média |")
            linhas.append("| --- | ---: | ---: |")
            for pid, valores in sorted(notas_por_pergunta.items()):
                rotulo = PERGUNTAS_IA.get(pid, pid)
                media = sum(valores) / len(valores)
                linhas.append(f"| {_celula(rotulo)} | {len(valores)} | {_formatar_numero(media)} |")
            linhas.append("")
        if comentarios_ia:
            comentarios_ia.sort(key=lambda item: item[0])
            linhas.append("Comentários:")
            linhas.append("")
            for criada_em, sessao_id, texto in comentarios_ia:
                linhas.append(f"- [{_formatar_data_hora(criada_em)}] ({_celula(sessao_id)}): {texto}")
            linhas.append("")

    # 5. Chamadas de IA
    linhas.append("## 5. Chamadas de IA")
    linhas.append("")
    chamadas: dict[tuple[str, str], list[dict[str, Any]]] = defaultdict(list)
    for ev in dados["eventos"]:
        if ev["tipo"] != "CHAMADA_IA":
            continue
        det = ev["detalhes"]
        papel = det.get("papel") or "—"
        modelo = det.get("modelo") or "—"
        chamadas[(papel, modelo)].append(det)
    if not chamadas:
        linhas.extend(["Sem dados.", ""])
    else:
        linhas.append("| Papel | Modelo | Total | Sem sucesso | Mediana (s) | p95 (s) |")
        linhas.append("| --- | --- | ---: | --- | ---: | ---: |")
        for (papel, modelo), lista in sorted(chamadas.items()):
            total = len(lista)
            motivos = Counter(d.get("desfecho") or "—" for d in lista if d.get("desfecho") != "OK")
            nao_ok = _celula(", ".join(f"{motivo}: {n}" for motivo, n in motivos.most_common())) or "0"
            # Só as concluídas: uma falha imediata ou cancelada distorceria o tempo de espera.
            tempos_s = [_como_float(d.get("ms")) / 1000.0 for d in lista if d.get("desfecho") == "OK" and d.get("ms")]
            if tempos_s:
                mediana = _formatar_numero(statistics.median(tempos_s))
                p95 = _formatar_numero(_percentil(tempos_s, 0.95))
            else:
                mediana = "—"
                p95 = "—"
            linhas.append(f"| {_celula(papel)} | {_celula(modelo)} | {total} | {nao_ok} | {mediana} | {p95} |")
        linhas.append("")

    # 6. Falhas e quedas
    linhas.append("## 6. Falhas e quedas")
    linhas.append("")
    contagem_erros: Counter[tuple[str, str, str]] = Counter()
    ultima_data_erro: dict[tuple[str, str, str], int] = {}
    for ev in dados["eventos"]:
        if ev["tipo"] not in ("FALHA", "QUEDA"):
            continue
        det = ev["detalhes"]
        operacao = det.get("operacao") or (det.get("pontos") or "—").split("\n")[0]
        tipo_erro = det.get("tipo") or "—"
        chave = (ev["tipo"], operacao, tipo_erro)
        contagem_erros[chave] += 1
        ultima_data_erro[chave] = max(ultima_data_erro.get(chave, 0), ev["quando"])
    if not contagem_erros:
        linhas.extend(["Sem dados.", ""])
    else:
        linhas.append("| Evento | Onde | Tipo | Contagem | Última data |")
        linhas.append("| --- | --- | --- | ---: | --- |")
        for chave, qtd in contagem_erros.most_common():
            ev_tipo, operacao, tipo_erro = chave
            linhas.append(
                f"| {ev_tipo} | {_celula(operacao)} | {_celula(tipo_erro)} | {qtd} | {_formatar_data_hora(ultima_data_erro[chave])} |"
            )
        linhas.append("")

    # 7. Anotações do usuário
    linhas.append("## 7. Anotações do usuário")
    linhas.append("")
    anotacoes = [ev for ev in dados["eventos"] if ev["tipo"] == "ANOTACAO"]
    if not anotacoes:
        linhas.extend(["Sem dados.", ""])
    else:
        for ev in anotacoes:
            det = ev["detalhes"]
            data = _formatar_data_hora(ev["quando"])
            onde = det.get("onde") or "—"
            sessao_id = det.get("sessao")
            texto = det.get("texto") or ""
            origem = f"{onde} · {sessao_id}" if sessao_id else onde
            linhas.append(f"- [{data}] ({_celula(origem)}): {texto}")
        linhas.append("")

    # 8. Progresso do CP6
    linhas.append("## 8. Progresso do CP6")
    linhas.append("")
    dias_cp6: set[Any] = set()
    for sessao in conversas + analises:
        nota = _como_dict(sessao.get("calibracao"))
        criada_em = _como_int(nota.get("criadaEm"))
        if nota and criada_em > 0:
            dias_cp6.add(_data_local(criada_em).date())

    atingiu = (
        conv_nota_autor >= META_CONVERSAS_CP6
        and anal_nota_autor >= META_ANALISES_CP6
        and len(dias_cp6) >= META_DIAS_CP6
    )
    status_cp6 = "meta atingida" if atingiu else "em andamento"
    linhas.extend(
        [
            f"- Conversas com nota do autor: {conv_nota_autor}/{META_CONVERSAS_CP6}",
            f"- Análises com nota do autor: {anal_nota_autor}/{META_ANALISES_CP6}",
            f"- Dias distintos com nota do autor: {len(dias_cp6)}/{META_DIAS_CP6}",
            f"- Status: {status_cp6}",
            "",
        ]
    )

    return "\n".join(linhas)


def main(argv: list[str] | None = None) -> int:
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    if hasattr(sys.stderr, "reconfigure"):
        sys.stderr.reconfigure(encoding="utf-8", errors="replace")

    parser = argparse.ArgumentParser(
        description="Gera relatório Markdown a partir de arquivos JSON de registro do Contraprova."
    )
    parser.add_argument("arquivos", nargs="+", help="Arquivos JSON de registro.")
    parser.add_argument("--saida", help="Arquivo Markdown de saída (padrão: stdout).")
    args = parser.parse_args(argv)

    pacotes: list[tuple[str, dict[str, Any]]] = []
    for caminho_str in args.arquivos:
        try:
            pacotes.append(carregar_pacote(Path(caminho_str)))
        except ValueError as exc:
            print(f"Erro: {exc}", file=sys.stderr)
            return 2

    relatorio = gerar_relatorio(mesclar_pacotes(pacotes))
    if args.saida:
        try:
            Path(args.saida).write_text(relatorio, encoding="utf-8")
        except OSError as exc:
            print(f"Erro: não foi possível gravar '{args.saida}' ({exc.strerror or exc}).", file=sys.stderr)
            return 2
    else:
        print(relatorio, end="")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
