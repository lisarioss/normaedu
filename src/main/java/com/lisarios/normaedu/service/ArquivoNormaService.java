package com.lisarios.normaedu.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class ArquivoNormaService {

    private final Path diretorio;

    public ArquivoNormaService(
            @Value("${normaedu.normas.diretorio:./data/normas}") String diretorio
    ) {
        this.diretorio = Path.of(diretorio).toAbsolutePath().normalize();
    }

    public ArquivoSalvo salvar(byte[] conteudo) {
        String hash = sha256(conteudo);
        try {
            Files.createDirectories(diretorio);
            Path destino = diretorio.resolve(hash + ".pdf").normalize();
            if (!destino.getParent().equals(diretorio)) {
                throw new IllegalArgumentException("Nome de arquivo inválido");
            }
            if (!Files.exists(destino)) {
                Path temporario = Files.createTempFile(diretorio, hash, ".tmp");
                try {
                    Files.write(temporario, conteudo);
                    Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException e) {
                    Files.deleteIfExists(temporario);
                    throw e;
                }
            }
            return new ArquivoSalvo(destino, hash);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível arquivar o PDF da norma", e);
        }
    }

    private String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 não está disponível", e);
        }
    }

    public record ArquivoSalvo(Path caminho, String hash) {}
}
