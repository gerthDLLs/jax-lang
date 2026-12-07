package jax;

import java.util.ArrayList;
import java.util.List;

/**
 * Lexador da JAX v2 — sintaxe C-like, minúscula.
 * Comentarios: // ate o fim da linha ou comentarios de bloco com barras e asteriscos.
 * Letras maiusculas fora de strings são erro: a linguagem é toda em minúsculas.
 */
final class Lexer {
    record Token(String tipo, String texto, int linha, int coluna) {
        boolean isSym(String s) { return "SYM".equals(tipo) && texto.equals(s); }
        boolean isIdent(String kw) { return "IDENT".equals(tipo) && texto.equals(kw); }
        @Override public String toString() { return tipo + "(" + texto + ")@" + linha + ":" + coluna; }
    }

    private final String src;
    private int pos;
    private int linha = 1;

    Lexer(String src) { this.src = src; }

    List<Token> tokenizar() {
        List<Token> out = new ArrayList<>();
        while (true) {
            pularEspacosEComentarios();
            if (pos >= src.length()) {
                out.add(new Token("EOF", "", linha, coluna(pos)));
                return out;
            }
            char c = src.charAt(pos);
            if (Character.isLetter(c)) {
                out.add(lerIdent());
            } else if (Character.isDigit(c)) {
                out.add(lerNumero());
            } else if (c == '"' || c == '\'') {
                out.add(lerString(c));
            } else {
                out.add(lerSimbolo());
            }
        }
    }

    private void pularEspacosEComentarios() {
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '\n') { linha++; pos++; }
            else if (Character.isWhitespace(c)) pos++;
            else if (c == '/' && proximo(1) == '/') {
                while (pos < src.length() && src.charAt(pos) != '\n') pos++;
            } else if (c == '/' && proximo(1) == '*') {
                int inicio = linha;
                pos += 2;
                while (pos < src.length() && !(src.charAt(pos) == '*' && proximo(1) == '/')) {
                    if (src.charAt(pos) == '\n') linha++;
                    pos++;
                }
                if (pos >= src.length()) throw new JaxException("comentario /* sem fechamento", inicio);
                pos += 2;
            } else return;
        }
    }

    private int coluna(int p) {
        int i = p;
        while (i > 0 && src.charAt(i - 1) != '\n') i--;
        return p - i + 1;
    }

    private char proximo(int offset) {
        int i = pos + offset;
        return i < src.length() ? src.charAt(i) : '\0';
    }

    private Token lerIdent() {
        int ini = pos;
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (Character.isLetterOrDigit(c) || c == '_') {
                if (Character.isUpperCase(c)) {
                    throw new JaxException("jax é minúscula: '" + c + "' — escreva '" + Character.toLowerCase(c) + "'",
                            linha, coluna(pos), null, "jax_uppercase",
                            "toda a sintaxe jax é em letras minúsculas; strings são livres");
                }
                pos++;
            } else break;
        }
        return new Token("IDENT", src.substring(ini, pos), linha, coluna(pos));
    }

    private Token lerNumero() {
        int ini = pos;
        while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
        return new Token("NUM", src.substring(ini, pos), linha, coluna(pos));
    }

    private Token lerString(char quote) {
        int linhaIni = linha;
        pos++;
        StringBuilder sb = new StringBuilder();
        while (pos < src.length()) {
            char c = src.charAt(pos);
            if (c == '\\') {
                char esc = proximo(1);
                switch (esc) {
                    case 'n' -> { sb.append('\n'); pos += 2; }
                    case 't' -> { sb.append('\t'); pos += 2; }
                    case '\\' -> { sb.append('\\'); pos += 2; }
                    case '"' -> { sb.append('"'); pos += 2; }
                    case '\'' -> { sb.append('\''); pos += 2; }
                    default -> throw new JaxException("escape desconhecido: '\\" + esc + "'", linha);
                }
                continue;
            }
            if (c == quote) {
                if (proximo(1) == quote) { sb.append(quote); pos += 2; continue; }
                pos++;
                return new Token("STR", sb.toString(), linhaIni, coluna(pos));
            }
            if (c == '\n') throw new JaxException("string sem fechamento", linhaIni);
            sb.append(c);
            pos++;
        }
        throw new JaxException("string sem fechamento", linhaIni);
    }

    private Token lerSimbolo() {
        String dois = src.substring(pos, Math.min(pos + 2, src.length()));
        switch (dois) {
            case "==" -> { pos += 2; return new Token("SYM", "==", linha, coluna(pos)); }
            case "!=" -> { pos += 2; return new Token("SYM", "!=", linha, coluna(pos)); }
            case "<=" -> { pos += 2; return new Token("SYM", "<=", linha, coluna(pos)); }
            case ">=" -> { pos += 2; return new Token("SYM", ">=", linha, coluna(pos)); }
            case "&&" -> { pos += 2; return new Token("SYM", "&&", linha, coluna(pos)); }
            case "||" -> { pos += 2; return new Token("SYM", "||", linha, coluna(pos)); }
            case "->" -> { pos += 2; return new Token("SYM", "->", linha, coluna(pos)); }
            case "+=" -> { pos += 2; return new Token("SYM", "+=", linha, coluna(pos)); }
            case "-=" -> { pos += 2; return new Token("SYM", "-=", linha, coluna(pos)); }
            case "*=" -> { pos += 2; return new Token("SYM", "*=", linha, coluna(pos)); }
            case "/=" -> { pos += 2; return new Token("SYM", "/=", linha, coluna(pos)); }
            case "++" -> { pos += 2; return new Token("SYM", "++", linha, coluna(pos)); }
            case "--" -> { pos += 2; return new Token("SYM", "--", linha, coluna(pos)); }
            default -> { }
        }
        char c = src.charAt(pos);
        switch (c) {
            case '+', '-', '*', '/', '%', '(', ')', '{', '}', '[', ']', ';', ',', ':',
                 '<', '>', '=', '!', '.' -> {
                pos++;
                return new Token("SYM", String.valueOf(c), linha, coluna(pos));
            }
            default -> throw new JaxException("caractere inesperado: '" + c + "'", linha);
        }
    }
}
