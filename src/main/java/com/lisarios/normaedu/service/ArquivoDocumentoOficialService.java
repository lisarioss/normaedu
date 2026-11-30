package com.lisarios.normaedu.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

@Service
public class ArquivoDocumentoOficialService {

    private final Path diretorio;

    public ArquivoDocumentoOficialService(
            @Value("${normaedu.documentos-oficiais.diretorio:./data/documentos-oficiais}") String diretorio
    ) {
        this.diretorio = Path.of(diretorio).toAbsolutePath().normalize();
    }

    public Path salvar(String hash, byte[] conteudo) {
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
            return destino;
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível armazenar o PDF oficial", e);
        }
    }
}
