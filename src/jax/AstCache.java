package jax;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Cache de scripts já interpretados.
 *
 * O AST de cada arquivo .jax é guardado em ~/.jax/cache, identificado pelo
 * hash SHA-256 do código-fonte. Na próxima execução o parser é ignorado:
 * a árvore volta direto para a JVM e o interpreter roda sem re-lexar.
 */
final class AstCache {

    private static final Path DIR = Path.of(System.getProperty("user.home"), ".jax", "cache");
    private static final String VERSAO = "jax-v2\n";
    private static final boolean ATIVO = Boolean.parseBoolean(
            System.getenv().getOrDefault("JAX_CACHE", "true"));

    private static boolean ultimoHit = false;

    private AstCache() {}

    static boolean ultimoFoiCache() { return ultimoHit; }
    static boolean ativo() { return ATIVO; }
    static Path diretorio() { return DIR; }

    static Ast.Program carregarOuParsear(Path arquivo, String fonte) {
        ultimoHit = false;
        String hash = hash(VERSAO + fonte);
        Path destino = DIR.resolve(hash + ".ast");
        if (ATIVO && Files.exists(destino)) {
            try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(destino))) {
                Object obj = in.readObject();
                if (obj instanceof Ast.Program p) {
                    ultimoHit = true;
                    return p;
                }
            } catch (Exception ignored) {
                // cache inválido: reparseia e reescreve
            }
        }
        Ast.Program p = new Parser(new Lexer(fonte)).parse();
        if (ATIVO) {
            try {
                Files.createDirectories(DIR);
                try (ObjectOutputStream out = new ObjectOutputStream(Files.newOutputStream(destino))) {
                    out.writeObject(p);
                }
            } catch (Exception ignored) {
                // sem permissão de escrita: segue sem cache
            }
        }
        return p;
    }

    private static String hash(String s) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(bytes);
        } catch (Exception e) {
            // sha-256 sempre existe em JVM moderna
            return Integer.toHexString(s.hashCode());
        }
    }
}
