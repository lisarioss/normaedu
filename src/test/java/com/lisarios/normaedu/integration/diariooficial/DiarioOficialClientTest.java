package com.lisarios.normaedu.integration.diariooficial;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DiarioOficialClientTest {

    private final DiarioOficialClient client = new DiarioOficialClient(
            "https://transparencia.capimgrosso.ba.gov.br/?perfil=cidadao");

    @Test
    void extraiEdicaoDataTituloEUrlDoPdf() {
        String html = """
                <div id="doem-container">
                  <table><tbody><tr><td>30/11/2026
                    <table class="table-diariooficial">
                      <tbody>
                        <tr><td>Edição: 9.583
                          <a href="/wp-includes/ExternalApps/downloader.php?hurl=abc">Baixar diário</a>
                        </td></tr>
                        <tr><td>PORTARIA <a href="/wp-includes/ExternalApps/downloader.php?hurl=abc">PORTARIA 679/2026</a></td></tr>
                        <tr><td>OUTROS <a href="/wp-includes/ExternalApps/downloader.php?hurl=abc">PLANO MUNICIPAL DE EDUCAÇÃO</a></td></tr>
                      </tbody>
                    </table>
                  </td></tr></tbody></table>
                </div>
                """;

        List<PublicacaoDiarioOficial> publicacoes = client.extrairPublicacoes(
                Jsoup.parse(html, "https://transparencia.capimgrosso.ba.gov.br/"));

        assertEquals(1, publicacoes.size());
        PublicacaoDiarioOficial publicacao = publicacoes.get(0);
        assertEquals("9.583", publicacao.numeroEdicao());
        assertEquals("2026-11-30", publicacao.dataPublicacao().toString());
        assertTrue(publicacao.titulo().contains("PLANO MUNICIPAL DE EDUCAÇÃO"));
        assertEquals("https://transparencia.capimgrosso.ba.gov.br/wp-includes/ExternalApps/downloader.php?hurl=abc",
                publicacao.urlOriginal());
    }

    @Test
    void ignoraEdicaoSemDataOuLinkDoPdf() {
        String html = """
                <div id="doem-container">
                  <table class="table-diariooficial"><tr><td>Edição: 9.500</td></tr></table>
                </div>
                """;

        assertTrue(client.extrairPublicacoes(Jsoup.parse(html,
                "https://transparencia.capimgrosso.ba.gov.br/")).isEmpty());
    }
}
