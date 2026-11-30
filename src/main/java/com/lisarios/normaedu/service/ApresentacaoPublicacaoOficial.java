package com.lisarios.normaedu.service;

import com.lisarios.normaedu.domain.entity.PublicacaoOficial;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ApresentacaoPublicacaoOficial {

    private static final int LIMITE_RESUMO = 480;
    private static final Pattern ROTULO = Pattern.compile(
            "(?i)\\b(?:ementa|assunto|objeto|resumo|finalidade)\\s*[:–-]\\s*(.*)");
    private static final Pattern FORMULA_INLINE = Pattern.compile(
            "(?i)\\b(?:O EXCELENT[IÍ]SSIMO|A EXCELENT[IÍ]SSIMA|O PREFEITO MUNICIPAL|A PREFEITA MUNICIPAL|CONSIDERANDO|NO USO DE SUAS ATRIBUIÇÕES|RESOLVE|DECRETA|ARTIGO 1|ART\\. 1)\\b");
    private static final List<String> VERBOS_DE_EMENTA = List.of(
            "DISPOE SOBRE", "DISP E SOBRE", "DISPE SOBRE", "DISPOE ACERCA", "CONCEDE", "NOMEIA", "DESIGNA", "APROVA",
            "REGULAMENTA", "INSTITUI", "EXONERA", "ALTERA", "PRORROGA", "REVOGA",
            "HOMOLOGA", "RECONHECE", "DETERMINA", "AUTORIZA", "ESTABELECE", "TORNA PUBLICO"
    );
    private static final List<String> INICIOS_FORMULARIOS = List.of(
            "O EXCELENTISSIMO", "A EXCELENTISSIMA", "O PREFEITO", "A PREFEITA", "A SECRETARIA",
            "A SECRETARIA MUNICIPAL", "CONSIDERANDO", "NO USO DE SUAS ATRIBUICOES", "RESOLVE",
            "DECRETA", "FAZ SABER", "ARTIGO 1", "ART. 1"
    );
    private static final List<String> TIPOS_DE_ATO = List.of(
            "TERMO DE APOSTILAMENTO", "TERMO DE RESCISÃO", "TERMO ADITIVO", "TERMO DE CONTRATO",
            "TERMO DE COOPERAÇÃO", "TERMO DE RENOVAÇÃO", "TERMO DE RESCISÃO", "NOTA TÉCNICA",
            "INSTRUÇÃO NORMATIVA", "INEXIGIBILIDADE", "CREDENCIAMENTO", "HOMOLOGAÇÃO",
            "ADJUDICAÇÃO", "APOSTILAMENTO", "RESOLUÇÃO", "NOTIFICAÇÃO", "PORTARIA", "DECRETO",
            "PARECER", "EDITAL", "CONTRATO", "DISPENSA", "EXTRATO", "APOSTILA", "AVISO", "LEI", "ATA"
    );

    private ApresentacaoPublicacaoOficial() {}

    public static String tipoExibicao(PublicacaoOficial publicacao) {
        String tipo = limpar(publicacao.getTipo());
        if (!normalizar(tipo).equals("outros")) return tipo;
        return inferirTipo(publicacao.getTextoIntegral()).orElse(tipo);
    }

    public static String tituloExibicao(PublicacaoOficial publicacao) {
        String titulo = limpar(publicacao.getTitulo());
        String tipo = tipoExibicao(publicacao);
        if (tipo.isBlank() || normalizar(tipo).equals("outros")) return titulo;

        String tipoNormalizado = normalizar(tipo);
        if (normalizar(titulo).startsWith(tipoNormalizado)) return titulo;
        if (tipoNormalizado.equals("termo de apostilamento")
                && normalizar(titulo).startsWith("apostila")) return titulo;

        String numero = limpar(publicacao.getNumero());
        String identificador = numero.isBlank() || normalizar(titulo).contains(normalizar(numero))
                ? "" : " nº " + numero;
        return tipo + identificador + " — " + titulo;
    }

    public static String resumo(PublicacaoOficial publicacao) {
        List<String> paragrafos = Arrays.stream((publicacao.getTextoIntegral() == null
                        ? "" : publicacao.getTextoIntegral()).split("(?:\\R\\s*){2,}"))
                .map(ApresentacaoPublicacaoOficial::limpar)
                .map(paragrafo -> paragrafo.replaceAll("\\s*\\R\\s*", " ").replaceAll("\\s+", " ").trim())
                .filter(paragrafo -> !paragrafo.isBlank())
                .filter(paragrafo -> !cabecalho(paragrafo))
                .toList();

        for (int i = 0; i < paragrafos.size(); i++) {
            String paragrafo = paragrafos.get(i);
            Matcher rotulo = ROTULO.matcher(paragrafo);
            if (rotulo.find()) {
                if (!rotulo.group(1).isBlank()) return cortar(rotulo.group(1));
                if (i + 1 < paragrafos.size()) return cortar(paragrafos.get(i + 1));
            }
        }

        String tituloNormalizado = normalizar(publicacao.getTitulo());
        for (int i = 0; i < paragrafos.size(); i++) {
            String paragrafo = paragrafos.get(i);
            String normalizado = normalizar(paragrafo);
            if (!formularios(normalizado)
                    && !fragmentoDoTitulo(normalizado, tituloNormalizado)
                    && VERBOS_DE_EMENTA.stream().anyMatch(verbo -> normalizado.startsWith(normalizar(verbo)))) {
                return cortar(juntarParagrafosMaiusculos(paragrafos, i));
            }
            if (normalizado.startsWith("artigo 1 ") || normalizado.startsWith("art 1 ")) {
                return cortar(paragrafo);
            }
        }

        String tipoNormalizado = normalizar(tipoExibicao(publicacao));
        boolean encontrouCabecalhoDoAto = false;
        for (String paragrafo : paragrafos) {
            String normalizado = normalizar(paragrafo);
            if (!encontrouCabecalhoDoAto && (normalizado.contains(tituloNormalizado)
                    || (!tipoNormalizado.equals("outros") && (normalizado.startsWith(tipoNormalizado + " n")
                    || normalizado.equals(tipoNormalizado))))) {
                encontrouCabecalhoDoAto = true;
                continue;
            }
            if (encontrouCabecalhoDoAto && !formularios(normalizado)
                    && VERBOS_DE_EMENTA.stream().anyMatch(verbo -> normalizado.startsWith(normalizar(verbo)))) {
                return cortar(paragrafo);
            }
        }

        for (String paragrafo : paragrafos) {
            String normalizado = normalizar(paragrafo);
            if (!formularios(normalizado) && !fragmentoDoTitulo(normalizado, tituloNormalizado)
                    && (tipoNormalizado.equals("outros")
                    || !normalizado.startsWith(tipoNormalizado + " n"))
                    && paragrafo.length() > 30) {
                return cortar(paragrafo);
            }
        }
        return "Resumo não encontrado no texto extraído. Abra o PDF para consultar o conteúdo.";
    }

    private static Optional<String> inferirTipo(String texto) {
        if (texto == null || texto.isBlank()) return Optional.empty();
        int linhasAnalisadas = 0;
        for (String linha : texto.split("\\R")) {
            String limpa = limpar(linha);
            if (limpa.isBlank() || cabecalho(limpa)) continue;
            if (++linhasAnalisadas > 40) break;
            String normalizado = normalizar(limpa);
            Optional<String> inferido = TIPOS_DE_ATO.stream()
                    .filter(candidato -> normalizado.startsWith(normalizar(candidato)))
                    .findFirst();
            if (inferido.isPresent()) return inferido;
        }
        return Optional.empty();
    }

    private static boolean cabecalho(String texto) {
        String normalizado = normalizar(texto);
        return normalizado.startsWith("prefeitura municipal")
                || normalizado.startsWith("estado da bahia")
                || normalizado.startsWith("cnpj")
                || normalizado.startsWith("praca ")
                || normalizado.startsWith("cep ")
                || normalizado.startsWith("edicao ")
                || normalizado.startsWith("pagina ")
                || normalizado.startsWith("certificacao digital")
                || normalizado.startsWith("versao eletronica disponivel")
                || normalizado.startsWith("http://")
                || normalizado.startsWith("https://");
    }

    private static boolean formularios(String textoNormalizado) {
        return INICIOS_FORMULARIOS.stream().anyMatch(textoNormalizado::startsWith);
    }

    private static boolean fragmentoDoTitulo(String paragrafo, String titulo) {
        if (paragrafo.length() < 14) return false;
        String paragrafoCompacto = paragrafo.replaceAll("\\s+", "");
        String tituloCompacto = titulo.replaceAll("\\s+", "");
        return titulo.contains(paragrafo) || tituloCompacto.contains(paragrafoCompacto);
    }

    private static String juntarParagrafosMaiusculos(List<String> paragrafos, int inicio) {
        StringBuilder resumo = new StringBuilder(paragrafos.get(inicio));
        for (int i = inicio + 1; i < paragrafos.size() && resumo.length() < LIMITE_RESUMO; i++) {
            String proximo = paragrafos.get(i);
            String normalizado = normalizar(proximo);
            if (formularios(normalizado) || !predominantementeMaiusculo(proximo)) break;
            resumo.append(' ').append(proximo);
        }
        return resumo.toString();
    }

    private static boolean predominantementeMaiusculo(String texto) {
        long letras = texto.codePoints().filter(Character::isLetter).count();
        if (letras == 0) return false;
        long maiusculas = texto.codePoints().filter(Character::isLetter).filter(Character::isUpperCase).count();
        return maiusculas >= letras * 0.65;
    }

    private static String cortar(String texto) {
        String resultado = texto.trim();
        Matcher formula = FORMULA_INLINE.matcher(resultado);
        if (formula.find() && formula.start() >= 35) {
            resultado = resultado.substring(0, formula.start()).stripTrailing();
        }
        if (resultado.length() <= LIMITE_RESUMO) return resultado;
        int fim = resultado.lastIndexOf(' ', LIMITE_RESUMO);
        return resultado.substring(0, fim > 250 ? fim : LIMITE_RESUMO).stripTrailing() + "…";
    }

    private static String limpar(String texto) {
        if (texto == null) return "";
        return texto.replace("DISP�E", "DISPÕE").replace("DISP E", "DISPÕE")
                .replace("N�O", "NÃO").replace("PROVID�NCIAS", "PROVIDÊNCIAS")
                .replace('\uFFFD', ' ').replace('\uFFFF', ' ')
                .replaceAll("\\s+", " ").trim();
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(limpar(texto), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-zA-Z0-9]+", " ")
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }
}
