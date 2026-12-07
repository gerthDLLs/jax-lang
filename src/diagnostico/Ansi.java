package diagnostico;

/** Paleta ANSI de 256 cores usada pelo renderizador de diagnósticos. */
public final class Ansi {
    private Ansi() {}

    public static final String RESET  = "\u001b[0m";
    public static final String BOLD   = "\u001b[1m";
    public static final String DIM    = "\u001b[2m";

    public static final String VERMELHO_FATAL = "\u001b[38;5;196m";
    public static final String LARANJA_HEX    = "\u001b[38;5;208m";
    public static final String AMARELO_AVISO  = "\u001b[38;5;214m";
    public static final String CIANO_ESTRUT   = "\u001b[38;5;39m";
    public static final String ROXO_CONTRATO  = "\u001b[38;5;141m";
    public static final String VERDE_AJUDA    = "\u001b[38;5;46m";
    public static final String CINZA_TEXTO    = "\u001b[38;5;250m";
}
