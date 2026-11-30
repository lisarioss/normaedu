package com.lisarios.normaedu.integration.diariooficial;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class SeparadorPublicacoesPdf {

    private static final Pattern PONTILHADO = Pattern.compile("(?:\\s*\\.\\s*){3,}.*$");
    private static final List<String> TIPOS = List.of(
            "ACORDO", "ADJUDICACAO", "APOSTILA", "ATA", "AVISO", "CHAMAMENTO PUBLICO", "CREDENCIAMENTO",
            "CONTRATO", "DECRETO", "DISPENSA", "EDITAL", "EXTRATO", "HOMOLOGACAO",
            "INEXIGIBILIDADE", "INSTRUCAO NORMATIVA", "LEI", "PARECER", "PORTARIA", "RESOLUCAO",
            "TERMO ADITIVO", "TERMO DE CONTRATO", "TERMO DE COOPERACAO", "OUTROS"
    );

    public List<PublicacaoSeparada> separar(byte[] pdf) {
        try (PDDocument documento = Loader.loadPDF(pdf)) {
            PDFTextStripper stripper = new PDFTextStripper();
            List<String> paginas = new ArrayList<>(documento.getNumberOfPages());
            for (int pagina = 1; pagina <= documento.getNumberOfPages(); pagina++) {
                stripper.setStartPage(pagina);
                stripper.setEndPage(pagina);
                paginas.add(stripper.getText(documento));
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
            if (normalizar(paginas.get(i)).contains("indice")) {
                return i;
            }
        }
        return -1;
    }

    private List<Candidato> extrairCandidatos(String textoIndice) {
        List<Candidato> candidatos = new ArrayList<>();
        String tipoAtual = "OUTROS";
        for (String linha : textoIndice.split("\\R")) {
            String limpa = linha.trim();
            if (limpa.isBlank() || normalizar(limpa).startsWith("certificacao digital")) {
                continue;
            }
            Matcher pontilhado = PONTILHADO.matcher(limpa);
            if (pontilhado.find()) {
                String titulo = PONTILHADO.matcher(limpa).replaceFirst("").trim();
                if (!titulo.isBlank()) {
                    String tipo = identificarTipo(titulo, tipoAtual);
                    candidatos.add(new Candidato(titulo, tipo));
                }
            } else if (TIPOS.stream().anyMatch(tipo -> normalizar(tipo).equals(normalizar(limpa)))) {
                tipoAtual = identificarTipo(limpa, limpa);
            }
        }
        return candidatos;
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
                int posicao = textoPagina.indexOf(alvo);
                if (posicao < 0) {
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
                .filter(tipo -> texto.startsWith(normalizar(tipo)) || texto.contains(" " + normalizar(tipo) + " "))
                .findFirst()
                .orElse(tipoPadrao);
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
