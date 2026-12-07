package jax;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;

/** Registro local de projetos/bibliotecas: ~/.jax/registry (nome → diretório do projeto). */
final class Registry {

    private final Path arquivo;

    Registry() {
        this.arquivo = Path.of(System.getProperty("user.home"), ".jax", "registry");
    }

    private Properties ler() {
        Properties p = new Properties();
        if (Files.exists(arquivo)) {
            try (InputStream in = Files.newInputStream(arquivo)) {
                p.load(in);
            } catch (IOException e) {
                throw new JaxException("não foi possível ler o registro " + arquivo + ": " + e.getMessage(), 0);
            }
        }
        return p;
    }

    private void gravar(Properties p) {
        try {
            Files.createDirectories(arquivo.getParent());
            try (OutputStream out = Files.newOutputStream(arquivo)) {
                p.store(out, "jaxc registry — nome=diretório do projeto");
            }
        } catch (IOException e) {
            throw new JaxException("não foi possível gravar o registro " + arquivo + ": " + e.getMessage(), 0);
        }
    }

    Map<String, String> todos() {
        Map<String, String> out = new TreeMap<>();
        Properties p = ler();
        for (String nome : p.stringPropertyNames()) {
            out.put(nome, p.getProperty(nome));
        }
        return out;
    }

    String get(String nome) {
        return ler().getProperty(nome);
    }

    void put(String nome, String diretorio) {
        Properties p = ler();
        p.setProperty(nome, diretorio);
        gravar(p);
    }

    boolean remove(String nome) {
        Properties p = ler();
        boolean existia = p.remove(nome) != null;
        if (existia) gravar(p);
        return existia;
    }
}
