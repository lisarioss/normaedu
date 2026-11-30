package com.lisarios.normaedu.integration.diariooficial;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class SeparadorPublicacoesPdf {

    private static final Pattern PONTILHADO = Pattern.compile("(?:\\s*\\.\\s*){3,}.*$");
    private static final Pattern IDENTIFICADOR = Pattern.compile("\\d{1,6}(?:[./-]\\d{2,4})+");
    private static final String SEPARADOR_PAGINA = "<<<NORMAEDU_PAGINA>>>";
    private static final List<String> TIPOS = List.of(
            "ACORDO", "ADJUDICACAO", "APOSTILAMENTO", "APOSTILA", "ATA", "AVISO", "CHAMAMENTO PUBLICO", "CREDENCIAMENTO",
            "ATA DE REGISTRO DE PRECOS", "CONTRATO", "DECRETO", "DISPENSA", "EDITAL", "EXTRATO", "HOMOLOGACAO",
            "INEXIGIBILIDADE", "INSTRUCAO NORMATIVA", "LEI", "NOTIFICACAO", "PARECER", "PORTARIA", "RESOLUCAO",
            "TERMO ADITIVO", "TERMO DE APOSTILAMENTO", "TERMO DE RESCISAO", "TERMO DE CONTRATO",
            "TERMO DE COOPERACAO", "NOTA TECNICA", "OUTROS"
    );
    private static final List<String> CONTINUACAO_TITULO = List.of(
            "de", "da", "do", "das", "dos", "e", "em", "para", "por", "no", "na", "nos", "nas", "ao", "aos", "com", "pela", "pelo", "n"
    );

    public List<PublicacaoSeparada> separar(byte[] pdf) {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            List<String> paginas = new ArrayList<>(documento.getNumberOfPages());
            stripper.setPageStart(SEPARADOR_PAGINA);
            stripper.setPageEnd("");
            String[] paginasExtraidas = stripper.getText(documento).split(Pattern.quote(SEPARADOR_PAGINA), -1);
            for (int indicePagina = 1; indicePagina < paginasExtraidas.length; indicePagina++) {
                paginas.add(paginasExtraidas[indicePagina]);
            }

            int indice = localizarIndice(paginas);
            List<Candidato> candidatos = indice < 0 ? List.of() : extrairCandidatos(paginas.get(indice));
            List<InicioPublicacao> inicios = localizarInicios(candidatos, paginas, indice + 1);
            if (inicios.isEmpty()) {
                String texto = String.join("\n", paginas).trim();
                return texto.isBlank() ? List.of() : List.of(new PublicacaoSeparada(
                        "Publicação do Diário Oficial", "OUTROS", 1, paginas.size(), texto));
            }

            List<PublicacaoSeparada> publicacoes = new ArrayList<>();
            for (int i = 0; i < inicios.size(); i++) {
                InicioPublicacao inicio = inicios.get(i);
                int fim = i + 1 < inicios.size()
                        ? Math.max(inicio.pagina(), inicios.get(i + 1).pagina() - 1)
                        : paginas.size();
                String texto = String.join("\n", paginas.subList(inicio.pagina() - 1, fim)).trim();
                if (!texto.isBlank()) {
                    publicacoes.add(new PublicacaoSeparada(
                            inicio.candidato().titulo(), inicio.candidato().tipo(),
                            inicio.pagina(), fim, texto));
                }
            }
            return publicacoes;
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível separar os documentos do PDF oficial", e);
        }
    }

    private int localizarIndice(List<String> paginas) {
        for (int i = 0; i < paginas.size(); i++) {
            String texto = normalizar(paginas.get(i));
            if (texto.contains("indice") || texto.contains("ndice") || texto.contains("sumario")) {
                return i;
            }
        }
        return -1;
    }

    private List<Candidato> extrairCandidatos(String textoIndice) {
        List<Candidato> candidatos = new ArrayList<>();
        String tipoAtual = "OUTROS";
        StringBuilder tituloPendente = new StringBuilder();
        boolean dentroIndice = false;
        for (String linha : textoIndice.split("\\R")) {
            String limpa = linha.trim();
            String linhaNormalizada = normalizar(limpa);
            if (!dentroIndice) {
                if (linhaNormalizada.equals("indice") || linhaNormalizada.startsWith("ndice")
                        || linhaNormalizada.startsWith("indice ")) dentroIndice = true;
                continue;
            }
            if (limpa.isBlank() || linhaNormalizada.startsWith("certificacao digital")
                    || linhaNormalizada.startsWith("versao eletronica disponivel")) {
                continue;
            }
            Matcher pontilhado = PONTILHADO.matcher(limpa);
            if (pontilhado.find()) {
                acrescentar(tituloPendente, PONTILHADO.matcher(limpa).replaceFirst("").trim());
                adicionarCandidato(candidatos, tituloPendente.toString(), tipoAtual);
                tituloPendente.setLength(0);
            } else if (TIPOS.stream().anyMatch(tipo -> normalizar(tipo).replace(" ", "")
                    .equals(normalizar(limpa).replace(" ", "")))) {
                adicionarCandidato(candidatos, tituloPendente.toString(), tipoAtual);
                tituloPendente.setLength(0);
                tipoAtual = TIPOS.stream()
                        .filter(tipo -> normalizar(tipo).replace(" ", "")
                                .equals(normalizar(limpa).replace(" ", "")))
                        .findFirst().orElse(limpa);
            } else {
                if (pareceTituloCompletoSemPontilhado(limpa)) {
                    adicionarCandidato(candidatos, tituloPendente.toString(), tipoAtual);
                    tituloPendente.setLength(0);
                    adicionarCandidato(candidatos, limpa, tipoAtual);
                } else {
                    acrescentar(tituloPendente, limpa);
                }
            }
        }
        adicionarCandidato(candidatos, tituloPendente.toString(), tipoAtual);
        return candidatos.stream().distinct().toList();
    }

    private void acrescentar(StringBuilder texto, String parte) {
        if (parte.isBlank()) return;
        if (!texto.isEmpty() && texto.charAt(texto.length() - 1) == '-') {
            texto.setLength(texto.length() - 1);
            texto.append(parte);
            return;
        }
        if (!texto.isEmpty()) texto.append(' ');
        texto.append(parte);
    }

    private boolean pareceTituloCompletoSemPontilhado(String linha) {
        String texto = normalizar(linha);
        String primeiraPalavra = texto.contains(" ") ? texto.substring(0, texto.indexOf(' ')) : texto;
        boolean comecaAvisoEditorial = List.of("tornar", "retificacao", "errata", "revogacao", "anulacao")
                .contains(primeiraPalavra);
        boolean temNumero = Pattern.compile("\\d{1,6}(?:[./-]\\d{2,4})+").matcher(linha).find();
        boolean terminaComoFrase = linha.matches(".*[.!?]$");
        boolean terminaComNumero = Pattern.compile(".*\\d{1,6}(?:[./-]\\d{2,4})+$").matcher(linha).find();
        String ultimaPalavra = texto.substring(texto.lastIndexOf(' ') + 1);
        return ((comecaAvisoEditorial || temNumero) && terminaComNumero || terminaComoFrase)
                && !CONTINUACAO_TITULO.contains(ultimaPalavra);
    }

    private void adicionarCandidato(List<Candidato> candidatos, String titulo, String tipoPadrao) {
        String limpo = titulo.trim();
        if (normalizar(limpo).length() >= 5) {
            candidatos.add(new Candidato(limpo, identificarTipo(limpo, tipoPadrao)));
        }
    }

    private List<InicioPublicacao> localizarInicios(
            List<Candidato> candidatos,
            List<String> paginas,
            int primeiraPaginaDocumento
    ) {
        List<InicioPublicacao> inicios = new ArrayList<>();
        int paginaBusca = Math.max(1, primeiraPaginaDocumento + 1);
        for (Candidato candidato : candidatos) {
            String alvo = normalizar(candidato.titulo());
            if (alvo.length() < 5) {
                continue;
            }
            for (int pagina = paginaBusca; pagina <= paginas.size(); pagina++) {
                String textoPagina = normalizar(paginas.get(pagina - 1));
                if (!correspondeTitulo(candidato.titulo(), textoPagina)) {
                    continue;
                }
                inicios.add(new InicioPublicacao(candidato, pagina));
                paginaBusca = pagina;
                break;
            }
        }
        return inicios;
    }

    private String identificarTipo(String titulo, String tipoPadrao) {
        String texto = normalizar(titulo);
        return TIPOS.stream()
                .filter(tipo -> texto.startsWith(normalizar(tipo)))
                .findFirst()
                .orElse(tipoPadrao);
    }

    private boolean correspondeTitulo(String titulo, String textoPagina) {
        Matcher identificadores = IDENTIFICADOR.matcher(titulo);
        while (identificadores.find()) {
            if (!textoPagina.contains(normalizar(identificadores.group()))) return false;
        }
        titulo = normalizar(titulo);
        if (textoPagina.contains(titulo)) return true;
        List<String> palavras = List.of(titulo.split(" ")).stream()
                .filter(palavra -> palavra.length() >= 3)
                .distinct()
                .toList();
        if (palavras.size() < 3) return false;
        List<String> numerosIdentificadores = palavras.stream()
                .filter(palavra -> palavra.matches("\\d{3,}") && !palavra.matches("20\\d{2}"))
                .toList();
        if (!numerosIdentificadores.isEmpty()
                && numerosIdentificadores.stream().anyMatch(numero -> !textoPagina.contains(numero))) return false;
        long encontradas = palavras.stream().filter(textoPagina::contains).count();
        return encontradas >= Math.ceil(palavras.size() * 0.8);
    }

    private String normalizar(String valor) {
        return Normalizer.normalize(valor, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .replaceAll("[^a-zA-Z0-9]+", " ")
                .trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    public record PublicacaoSeparada(String titulo, String tipo, int paginaInicial, int paginaFinal, String texto) {}

    private record Candidato(String titulo, String tipo) {}

    private record InicioPublicacao(Candidato candidato, int pagina) {}
}
