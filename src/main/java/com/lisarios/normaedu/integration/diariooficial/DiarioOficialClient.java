package com.lisarios.normaedu.integration.diariooficial;

import org.jsoup.Jsoup;
import org.jsoup.Connection;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DiarioOficialClient {

    private static final int TAMANHO_MAXIMO_PDF = 20 * 1024 * 1024;
    private static final int TAMANHO_MAXIMO_PAGINA = 25 * 1024 * 1024;
    private static final Pattern EDICAO = Pattern.compile("(?i)Edi\\s*ção\\s*:?\\s*([\\d.]+)");
    private static final Pattern DATA = Pattern.compile("\\b(\\d{2}/\\d{2}/\\d{4})\\b");
    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private final String url;

    public DiarioOficialClient(
            @Value("${normaedu.diario-oficial.url}") String url
    ) {
        this.url = url;
    }

    public List<PublicacaoDiarioOficial> consultarPublicacoes() {
        Document pagina;
        try {
            pagina = Jsoup.connect(url)
                    .userAgent("NormaEdu/1.0 (coleta de dados públicos)")
                    .timeout(15_000)
                    .maxBodySize(TAMANHO_MAXIMO_PAGINA)
                    .get();
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível consultar o Diário Oficial", e);
        }

        return extrairPublicacoes(pagina);
    }

    List<PublicacaoDiarioOficial> extrairPublicacoes(Document pagina) {
        if (pagina.selectFirst("#doem-container") == null) {
            throw new IllegalStateException("A estrutura esperada do portal do Diário Oficial não foi encontrada");
        }

        List<Element> tabelas = pagina.select("#doem-container table#table-diariooficial");
        if (tabelas.isEmpty()) {
            throw new IllegalStateException("O portal não retornou tabelas de edições do Diário Oficial");
        }

        int anoMaisRecente = tabelas.stream()
                .map(this::extrairData)
                .filter(Objects::nonNull)
                .mapToInt(LocalDate::getYear)
                .max()
                .orElseThrow(() -> new IllegalStateException(
                        "Não foi possível identificar a data das edições no portal"));

        Map<String, PublicacaoDiarioOficial> publicacoesPorUrl = new LinkedHashMap<>();
        for (Element tabela : tabelas) {
            LocalDate dataPublicacao = extrairData(tabela);
            if (dataPublicacao == null || dataPublicacao.getYear() != anoMaisRecente) {
                continue;
            }

            Element baixar = tabela.select("a[href]").stream()
                    .filter(link -> link.text().toLowerCase(Locale.ROOT).contains("baixar diário")
                            || link.text().toLowerCase(Locale.ROOT).contains("baixar diario"))
                    .findFirst()
                    .orElse(null);

            if (baixar == null) {
                continue;
            }

            String urlOriginal = baixar.absUrl("href");
            if (urlOriginal.isBlank()) {
                continue;
            }

            String textoTabela = tabela.text();
            String numeroEdicao = extrairEdicao(textoTabela);

            String titulo = textoTabela
                    .replaceAll("(?i)Edi\\s*ção\\s*:?\\s*[\\d.]+", " ")
                    .replaceAll("(?i)Baixar\\s*di[aá]rio", " ")
                    .replaceAll("\\s+", " ")
                    .trim();
            if (titulo.isBlank()) {
                titulo = "Edição do Diário Oficial";
            }

            // Há um link para o PDF por publicação dentro da edição. Agrupamos todos pelo
            // URL do PDF para registrar uma edição uma única vez.
            PublicacaoDiarioOficial existente = publicacoesPorUrl.get(urlOriginal);
            if (existente == null) {
                publicacoesPorUrl.put(urlOriginal, new PublicacaoDiarioOficial(
                        numeroEdicao, dataPublicacao, titulo, urlOriginal));
            } else if (!existente.titulo().contains(titulo)) {
                String tituloCombinado = (existente.titulo() + " | " + titulo);
                publicacoesPorUrl.put(urlOriginal, new PublicacaoDiarioOficial(
                        existente.numeroEdicao(), existente.dataPublicacao(),
                        tituloCombinado.length() > 2000 ? tituloCombinado.substring(0, 2000) : tituloCombinado,
                        urlOriginal));
            }
        }

        return new ArrayList<>(publicacoesPorUrl.values());
    }

    public byte[] baixarPdf(String urlOriginal) {
        try {
            byte[] conteudo = Jsoup.connect(urlOriginal)
                    .userAgent("NormaEdu/1.0 (coleta de dados públicos)")
                    .timeout(30_000)
                    .maxBodySize(TAMANHO_MAXIMO_PDF)
                    .ignoreContentType(true)
                    .execute()
                    .bodyAsBytes();

            if (conteudo.length >= TAMANHO_MAXIMO_PDF) {
                throw new IllegalStateException("O PDF oficial excede o limite de 20 MB");
            }
            if (conteudo.length < 5
                    || conteudo[0] != '%'
                    || conteudo[1] != 'P'
                    || conteudo[2] != 'D'
                    || conteudo[3] != 'F'
                    || conteudo[4] != '-') {
                throw new IllegalStateException("O portal não retornou um arquivo PDF válido");
            }
            int inicioRodape = Math.max(0, conteudo.length - 1024);
            String rodape = new String(conteudo, inicioRodape, conteudo.length - inicioRodape,
                    java.nio.charset.StandardCharsets.ISO_8859_1);
            if (!rodape.contains("%%EOF")) {
                throw new IllegalStateException("O PDF oficial parece incompleto");
            }
            return conteudo;
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível baixar o PDF oficial", e);
        }
    }

    public byte[] baixarPdfDoPortal(String url) {
        URI paginaUri = validarUrlDoPortal(url);
        Connection.Response resposta;
        try {
            resposta = requisitarSemRedirecionamentoExterno(paginaUri);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível abrir o link do Diário Oficial", e);
        }

        byte[] conteudo = resposta.bodyAsBytes();
        if (ehPdf(conteudo)) {
            return validarPdfImportado(conteudo);
        }
        if (resposta.statusCode() < 200 || resposta.statusCode() >= 300) {
            throw new IllegalStateException("O portal do Diário Oficial retornou HTTP " + resposta.statusCode());
        }
        String tipoConteudo = resposta.contentType() == null
                ? "" : resposta.contentType().toLowerCase(Locale.ROOT);
        if (!tipoConteudo.contains("html")) {
            throw new IllegalStateException("O link informado não aponta para um PDF nem para uma página do Diário Oficial");
        }

        Document pagina = Jsoup.parse(new String(conteudo, StandardCharsets.UTF_8), paginaUri.toString());
        List<String> linksPdf = pagina.select("a[href]").stream()
                .filter(link -> {
                    String href = link.absUrl("href");
                    String texto = link.text().toLowerCase(Locale.ROOT);
                    try {
                        validarUrlDoPortal(href);
                    } catch (IllegalArgumentException e) {
                        return false;
                    }
                    return !href.isBlank() && (href.toLowerCase(Locale.ROOT).matches(".*\\.pdf(?:[?#].*)?$")
                            || texto.contains("baixar diário") || texto.contains("baixar diario"));
                })
                .map(link -> validarUrlDoPortal(link.absUrl("href")).toString())
                .distinct()
                .toList();

        if (linksPdf.size() != 1) {
            throw new IllegalStateException(linksPdf.isEmpty()
                    ? "Não encontrei um PDF no link. Cole o link direto do arquivo ou da página da edição."
                    : "A página contém mais de um PDF. Cole o link direto do documento desejado.");
        }
        try {
            Connection.Response pdf = requisitarSemRedirecionamentoExterno(URI.create(linksPdf.getFirst()));
            if (pdf.statusCode() < 200 || pdf.statusCode() >= 300) {
                throw new IllegalStateException("Não foi possível baixar o PDF da edição");
            }
            return validarPdfImportado(pdf.bodyAsBytes());
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível baixar o PDF da edição", e);
        }
    }

    private Connection.Response requisitarSemRedirecionamentoExterno(URI uri) throws IOException {
        URI atual = uri;
        for (int tentativa = 0; tentativa < 6; tentativa++) {
            Connection.Response resposta = Jsoup.connect(atual.toString())
                    .userAgent("NormaEdu/1.0 (coleta de dados públicos)")
                    .timeout(30_000)
                    .maxBodySize(TAMANHO_MAXIMO_PAGINA)
                    .ignoreContentType(true)
                    .followRedirects(false)
                    .execute();
            if (resposta.statusCode() < 300 || resposta.statusCode() >= 400) {
                return resposta;
            }
            String location = resposta.header("location");
            if (location == null || location.isBlank()) {
                return resposta;
            }
            atual = validarUrlDoPortal(atual.resolve(location).toString());
        }
        throw new IllegalStateException("O portal fez redirecionamentos demais ao localizar o PDF");
    }

    private URI validarUrlDoPortal(String valor) {
        try {
            URI uri = URI.create(valor).normalize();
            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getHost() == null
                    || !"transparencia.capimgrosso.ba.gov.br".equalsIgnoreCase(uri.getHost())
                    || uri.getUserInfo() != null
                    || (uri.getPort() != -1 && uri.getPort() != 443)) {
                throw new IllegalArgumentException("Use um link HTTPS do portal oficial transparencia.capimgrosso.ba.gov.br");
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("O link do Diário Oficial é inválido ou não pertence ao portal oficial", e);
        }
    }

    private byte[] validarPdfImportado(byte[] conteudo) {
        if (conteudo.length >= TAMANHO_MAXIMO_PDF) {
            throw new IllegalArgumentException("O PDF deve ter menos de 20 MB");
        }
        if (!ehPdf(conteudo)) {
            throw new IllegalArgumentException("O link do Diário Oficial não retornou um arquivo PDF válido");
        }
        int inicioRodape = Math.max(0, conteudo.length - 1024);
        String rodape = new String(conteudo, inicioRodape, conteudo.length - inicioRodape,
                StandardCharsets.ISO_8859_1);
        if (!rodape.contains("%%EOF")) {
            throw new IllegalArgumentException("O PDF recebido parece incompleto");
        }
        return conteudo;
    }

    private boolean ehPdf(byte[] conteudo) {
        return conteudo != null && conteudo.length >= 5
                && conteudo[0] == '%' && conteudo[1] == 'P' && conteudo[2] == 'D'
                && conteudo[3] == 'F' && conteudo[4] == '-';
    }

    private String extrairEdicao(String texto) {
        Matcher matcher = EDICAO.matcher(texto);
        return matcher.find() ? matcher.group(1) : null;
    }

    private LocalDate extrairData(Element tabela) {
        Element atual = tabela;
        for (int nivel = 0; atual != null && nivel < 8; nivel++, atual = atual.parent()) {
            Matcher matcher = DATA.matcher(atual.text());
            if (matcher.find()) {
                try {
                    return LocalDate.parse(matcher.group(1), FORMATO_DATA);
                } catch (DateTimeParseException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}
