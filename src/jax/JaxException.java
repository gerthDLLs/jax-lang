package jax;

/** Erro semântico/sintático com metadados para o diagnóstico XML. */
public final class JaxException extends RuntimeException {
    public final int linha;
    public final int coluna;
    public String arquivo;
    public final String codigo;
    public final String hint;
    private String fonte;

    public JaxException(String mensagem, int linha) {
        this(mensagem, linha, 1, null, null, null);
    }

    public JaxException(String mensagem, int linha, int coluna, String arquivo, String codigo, String hint) {
        super(mensagem);
        this.linha = Math.max(1, linha);
        this.coluna = Math.max(1, coluna);
        this.arquivo = arquivo;
        this.codigo = codigo == null ? "jax_error" : codigo;
        this.hint = hint;
    }

    public JaxException comContexto(String arquivo, String fonte) {
        if (this.arquivo == null) {
            this.arquivo = arquivo;
            this.fonte = fonte;
        }
        return this;
    }

    public String fonte() { return fonte; }

    @Override
    public String getMessage() {
        return "linha " + linha + ":" + coluna + ": " + super.getMessage();
    }
}
