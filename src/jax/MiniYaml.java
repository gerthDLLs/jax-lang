package jax;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mini-parser de YAML para os manifestos ganemanifest.yaml.
 * Suporta apenas o subconjunto usado pelo JAX:
 *   chave: valor          (escalar: texto, número, true/false, "string")
 *   chave:                (seguida de bloco indentado com itens "- item")
 *   # comentário
 * Não suporta mapas aninhados nem listas aninhadas.
 */
final class MiniYaml {

    private final String nomeArquivo;

    private MiniYaml(String nomeArquivo) {
        this.nomeArquivo = nomeArquivo;
    }

    static Map<String, Object> parse(String texto, String nomeArquivo) {
        return new MiniYaml(nomeArquivo).parse(texto);
    }

    private Map<String, Object> parse(String texto) {
        Map<String, Object> raiz = new LinkedHashMap<>();
        String[] linhas = texto.split("\n", -1);
        for (int i = 0; i < linhas.length; i++) {
            String linha = stripComment(linhas[i]).stripTrailing();
            if (linha.isBlank()) continue;
            int indent = indentOf(linha);
            if (indent > 0) {
                throw erro("indentação inesperada fora de uma lista", i + 1);
            }
            String corpo = linha.strip();
            int doisPontos = indiceDoisPontos(corpo);
            if (doisPontos < 0) throw erro("esperado 'chave: valor'", i + 1);
            String chave = corpo.substring(0, doisPontos).trim();
            String resto = corpo.substring(doisPontos + 1).trim();
            if (resto.isEmpty()) {
                // bloco aninhado: só listas com "- item"
                List<String> itens = new ArrayList<>();
                int j = i + 1;
                while (j < linhas.length) {
                    String raw = stripComment(linhas[j]).stripTrailing();
                    if (raw.isBlank()) { j++; continue; }
                    int ind = indentOf(raw);
                    String item = raw.strip();
                    if (ind == 0 || !item.startsWith("-")) break;
                    String v = item.substring(1).trim();
                    if (!v.isEmpty()) itens.add(unquote(v, j + 1));
                    j++;
                }
                raiz.put(chave, itens);
                i = j - 1;
            } else {
                Object valor = valorEscalar(resto, i + 1);
                raiz.put(chave, valor);
            }
        }
        return raiz;
    }

    private static int indentOf(String linha) {
        int i = 0;
        while (i < linha.length() && linha.charAt(i) == ' ') i++;
        if (i < linha.length() && linha.charAt(i) == '\t') {
            throw new IllegalArgumentException("use espaços, não tabs, na indentação");
        }
        return i;
    }

    private static int indiceDoisPontos(String s) {
        boolean emAspas = false;
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (emAspas) {
                if (c == quote) emAspas = false;
                continue;
            }
            if (c == '"' || c == '\'') { emAspas = true; quote = c; continue; }
            if (c == ':') return i;
        }
        return -1;
    }

    private static String stripComment(String linha) {
        boolean emAspas = false;
        char quote = 0;
        for (int i = 0; i < linha.length(); i++) {
            char c = linha.charAt(i);
            if (emAspas) {
                if (c == quote) emAspas = false;
                continue;
            }
            if (c == '"' || c == '\'') { emAspas = true; quote = c; continue; }
            if (c == '#') return linha.substring(0, i);
        }
        return linha;
    }

    private String unquote(String v, int linha) {
        if (v.length() >= 2 && v.charAt(0) == v.charAt(v.length() - 1)
                && (v.charAt(0) == '"' || v.charAt(0) == '\'')) {
            return v.substring(1, v.length() - 1);
        }
        return v;
    }

    private Object valorEscalar(String v, int linha) {
        String s = unquote(v, linha);
        if ("true".equalsIgnoreCase(s)) return Boolean.TRUE;
        if ("false".equalsIgnoreCase(s)) return Boolean.FALSE;
        return s;
    }

    private JaxException erro(String msg, int linha) {
        return new JaxException(nomeArquivo + " (yaml) linha " + linha + ": " + msg, linha);
    }

    // ── serialização (usada pelo `jaxc --add`) ──

    static String emitir(Map<String, Object> mapa) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> e : mapa.entrySet()) {
            Object v = e.getValue();
            if (v instanceof List<?> lista) {
                sb.append(e.getKey()).append(":\n");
                for (Object item : lista) {
                    sb.append("  - ").append(item).append('\n');
                }
            } else if (v instanceof Boolean b) {
                sb.append(e.getKey()).append(": ").append(b).append('\n');
            } else if (v == null) {
                sb.append(e.getKey()).append(":\n");
            } else {
                String s = v.toString();
                sb.append(e.getKey()).append(": ").append(precisaAspas(s) ? '"' + s + '"' : s).append('\n');
            }
        }
        return sb.toString();
    }

    private static boolean precisaAspas(String s) {
        return s.isEmpty() || s.contains(":") || s.contains("#") || s.contains("[") || s.contains("]")
                || Character.isWhitespace(s.charAt(0)) || Character.isWhitespace(s.charAt(s.length() - 1));
    }
}
