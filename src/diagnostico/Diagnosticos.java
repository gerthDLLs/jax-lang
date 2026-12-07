package diagnostico;

import java.io.StringReader;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import jax.JaxException;

/**
 * Diagnósticos híbridos: o compilador/VM emite XML semântico; aqui ele é
 * opcionalmente mostrado cru (--diagnostico=xml) ou renderizado no terminal
 * com ANSI 256. NO_COLOR desliga as cores e mantém só o texto.
 */
public final class Diagnosticos {

    private Diagnosticos() {}

    private static boolean semCor() {
        return System.getenv("NO_COLOR") != null || System.getenv("JAX_NO_COLOR") != null;
    }

    private static String c(String codigo) { return semCor() ? "" : codigo; }
    private static String r() { return semCor() ? "" : Ansi.RESET; }
    private static String b() { return semCor() ? "" : Ansi.BOLD; }
    private static String d() { return semCor() ? "" : Ansi.DIM; }

    // ── emissão: erro do jax → esqueleto XML ──

    public static String paraXml(JaxException e) {
        String arquivo = esc(e.arquivo == null ? "<jax>" : e.arquivo);
        String fonte = e.fonte() == null ? "" : e.fonte();
        String[] linhas = fonte.split("\n", -1);
        String codigoFonte = e.linha <= linhas.length ? linhas[e.linha - 1] : "";
        int ini = Math.max(1, Math.min(e.coluna, codigoFonte.length() + 1));
        int tam = Math.max(1, Math.min(24, codigoFonte.length() - ini + 1));
        String severidade = e.codigo.startsWith("jax_parse") || e.codigo.equals("jax_uppercase")
                ? "PARSE_ERROR" : "RUNTIME_ERROR";
        String contrato = e.codigo.equals("jax_uppercase") ? "Case_Convention"
                : e.codigo.contains("undefined") ? "Undeclared_Identifier" : "Constraint_Error";
        String regra = e.codigo;

        return """
                <diagnostic severity="%s">
                  <header>
                    <lowlevel hex="0xJAX0001" signal="SIGJAX" errno="EJAX" />
                    <contract type="%s" rule="%s" />
                    <runtime exception="JaxException" method="jax.%s" />
                  </header>
                  <location file="%s" line="%d" column="%d" />
                  <snippet>
                    <line number="%d">%s</line>
                    <highlight start="%d" length="%d" style="error" label="%s" />
                  </snippet>
                  <notes>
                    <note type="jax">%s</note>
                  </notes>
                  <hint>%s</hint>
                </diagnostic>
                """.formatted(severidade, contrato, esc(regra), esc(e.codigo),
                esc(arquivo), e.linha, e.coluna, e.linha, esc(codigoFonte),
                ini, tam, esc(e.getMessage()), esc(e.getMessage()),
                esc(e.hint == null ? "verifique a linha indicada e a sintaxe jax (minúscula, blocos com {} ou fechamento nomeado end ...)" : e.hint));
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&apos;");
    }

    // ── renderização: XML → terminal ANSI 256 ──

    public static String renderizar(String xml) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
        doc.getDocumentElement().normalize();
        Element root = doc.getDocumentElement();

        String severidade = a(root, "severity", "DIAGNOSTIC");
        Element low = primeiro(doc, "lowlevel");
        Element contract = primeiro(doc, "contract");
        Element runtime = primeiro(doc, "runtime");
        Element location = primeiro(doc, "location");
        Element lineEl = primeiro(doc, "line");
        Element hintEl = primeiro(doc, "hint");

        StringBuilder out = new StringBuilder();
        out.append(b()).append(c(Ansi.VERMELHO_FATAL)).append(severidade).append(r()).append(' ')
           .append(c(Ansi.LARANJA_HEX)).append('[');
        if (low != null) {
            out.append(a(low, "hex", "")).append(" | ").append(a(low, "signal", ""));
        }
        out.append(']').append(r()).append(": ")
           .append(b()).append(c(Ansi.ROXO_CONTRATO));
        if (contract != null) out.append(a(contract, "type", ""));
        out.append(r()).append(" -> ").append(b()).append(c(Ansi.VERMELHO_FATAL));
        if (runtime != null) out.append(a(runtime, "exception", ""));
        out.append(r()).append('\n');

        if (runtime != null) {
            out.append("  ").append(d()).append("em ").append(r())
               .append(c(Ansi.CINZA_TEXTO)).append(a(runtime, "method", "")).append(r()).append('\n');
        }
        if (location != null) {
            out.append("  ").append(b()).append(c(Ansi.CIANO_ESTRUT)).append("--> ").append(r())
               .append(a(location, "file", "")).append(':')
               .append(a(location, "line", "?")).append(':')
               .append(a(location, "column", "?")).append('\n');
        }

        String codigo = lineEl != null ? texto(lineEl) : "";
        String numLinha = lineEl != null ? a(lineEl, "number", "1") : "1";
        String margem = " ".repeat(numLinha.length());
        out.append(' ').append(margem).append(c(Ansi.CIANO_ESTRUT)).append('│').append(r()).append('\n');
        out.append(' ').append(b()).append(c(Ansi.CIANO_ESTRUT)).append(numLinha).append(" │ ").append(r())
           .append(codigo).append('\n');

        NodeList nos = doc.getElementsByTagName("highlight");
        int max = codigo.length();
        for (int i = 0; i < nos.getLength(); i++) {
            Element h = (Element) nos.item(i);
            int ini = Integer.parseInt(a(h, "start", "1"));
            int len = Integer.parseInt(a(h, "length", "1"));
            max = Math.max(max, ini + len);
        }
        out.append(' ').append(margem).append(c(Ansi.CIANO_ESTRUT)).append(" │ ").append(r());
        for (int pos = 1; pos <= max; pos++) {
            Highlight h = naPosicao(nos, pos);
            if (h == null) { out.append(' '); continue; }
            String cor = h.erro ? Ansi.VERMELHO_FATAL : Ansi.AMARELO_AVISO;
            out.append(b()).append(c(cor)).append(h.erro ? '^' : '~').append(r());
        }
        out.append('\n');

        for (int i = nos.getLength() - 1; i >= 0; i--) {
            Element el = (Element) nos.item(i);
            Highlight h = new Highlight(el);
            String cor = h.erro ? Ansi.VERMELHO_FATAL : Ansi.AMARELO_AVISO;
            out.append(' ').append(margem).append(c(Ansi.CIANO_ESTRUT)).append(" │ ").append(r());
            for (int pos = 1; pos < h.inicio; pos++) {
                Highlight anterior = noInicio(nos, pos, i);
                if (anterior == null) { out.append(' '); continue; }
                out.append(c(anterior.erro ? Ansi.VERMELHO_FATAL : Ansi.AMARELO_AVISO)).append('│').append(r());
            }
            out.append(c(cor)).append("└─ ").append(h.label).append(r()).append('\n');
        }
        out.append(' ').append(margem).append(c(Ansi.CIANO_ESTRUT)).append('│').append(r()).append('\n');

        NodeList notas = doc.getElementsByTagName("note");
        for (int i = 0; i < notas.getLength(); i++) {
            Element n = (Element) notas.item(i);
            String tag = a(n, "type", a(n, "tag", "jax"));
            out.append(' ').append(margem).append(c(Ansi.CIANO_ESTRUT)).append(" ├─ ").append(r())
               .append(b()).append(c(Ansi.ROXO_CONTRATO)).append("nota [").append(tag).append("]: ").append(r())
               .append(textoLimpo(n)).append('\n');
        }
        if (hintEl != null) {
            String tagHint = a(hintEl, "type", a(hintEl, "tag", "jax"));
            out.append(' ').append(margem).append(c(Ansi.CIANO_ESTRUT)).append(" ╰─ ").append(r())
               .append(b()).append(c(Ansi.VERDE_AJUDA)).append("ajuda [").append(tagHint).append("]: ").append(r())
               .append(textoLimpo(hintEl)).append('\n');
        }
        return out.toString();
    }

    private record Highlight(int inicio, int length, boolean erro, String label) {
        Highlight(Element e) {
            this(Integer.parseInt(a(e, "start", "1")),
                 Integer.parseInt(a(e, "length", "1")),
                 "error".equals(a(e, "style", "")),
                 a(e, "label", ""));
        }
    }

    private static Highlight naPosicao(NodeList nos, int pos) {
        for (int i = 0; i < nos.getLength(); i++) {
            Highlight h = new Highlight((Element) nos.item(i));
            if (pos >= h.inicio && pos < h.inicio + h.length) return h;
        }
        return null;
    }

    private static Highlight noInicio(NodeList nos, int pos, int limite) {
        for (int j = 0; j < limite; j++) {
            Highlight h = new Highlight((Element) nos.item(j));
            if (h.inicio == pos) return h;
        }
        return null;
    }

    private static Element primeiro(Document doc, String tag) {
        NodeList l = doc.getElementsByTagName(tag);
        return l.getLength() > 0 ? (Element) l.item(0) : null;
    }

    private static String a(Element e, String nome, String fallback) {
        return e.hasAttribute(nome) ? e.getAttribute(nome) : fallback;
    }

    private static String texto(Element e) {
        return e.getTextContent(); // preserva indentação do snippet
    }

    private static String textoLimpo(Element e) {
        return e.getTextContent().trim();
    }

    // ── exemplo canônico do documento ──

    public static final String EXEMPLO_XML = """
        <diagnostic severity="FATAL_PANIC">
          <header>
            <lowlevel hex="0xDEAD666" signal="SIGSEGV" errno="EFAULT">Bad address</lowlevel>
            <contract type="Constraint_Error" rule="Oferenda_Valida'Pre = False">Pré-condição violada</contract>
            <runtime exception="NullReferenceException" method="RitualExecutor.&lt;InvokeAsync&gt;d__7.MoveNext()" />
          </header>
          <location file="pacto_sombrio.lang" line="666" column="13" />
          <snippet>
            <line number="666">    let alma = oferenda.toString() + 42 + *ponteiro_nulo;</line>
            <highlight start="16" length="19" style="warning" label="[JS/Coercion] type coercion: 'undefined' virou 'NaN' antes de String" />
            <highlight start="43" length="14" style="error" label="[C/Memory] acesso inválido à memória em 0x0000000000000000 (errno: EFAULT)" />
          </snippet>
          <notes>
            <note type="ada">Contrato formal rejeitado na barreira de entrada da função (Oferenda_Valida'Pre = False).</note>
            <note type="js">Uncaught (in promise) TypeError: Cannot read properties of null</note>
          </notes>
          <hint>Considere usar `Option&lt;Oferenda&gt;` ou `oferenda?.toString() ?? "vazio"` antes de desreferenciar.</hint>
        </diagnostic>
        """;
}
