package engine;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/** Servidor HTTP mínimo que espelha o terminal JAX para o navegador via xterm.js. */
public final class WebTerm {
    private static final int MAX_BUFFER = 512 * 1024;

    private static final Object trava = new Object();
    private static StringBuilder buffer = new StringBuilder();
    private static long removidos = 0;

    private static final Deque<Integer> teclas = new ArrayDeque<>();
    private static final AtomicBoolean ativo = new AtomicBoolean(false);
    private static volatile int porta = -1;
    private static HttpServer servidor;

    private WebTerm() {}

    public static boolean ativo() {
        return ativo.get();
    }

    public static int porta() {
        return porta;
    }

    public static void iniciar(int p) throws IOException {
        if (ativo.get()) return;
        HttpServer s = HttpServer.create(new InetSocketAddress(p), 0);
        s.createContext("/", WebTerm::pagina);
        s.createContext("/out", WebTerm::saida);
        s.createContext("/key", WebTerm::tecla);
        ExecutorService pool = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "jax-webterm");
            t.setDaemon(true);
            return t;
        });
        s.setExecutor(pool);
        s.start();
        servidor = s;
        porta = s.getAddress().getPort();
        ativo.set(true);
        System.err.println("[webterm] terminal no navegador: http://localhost:" + porta + "/");
    }

    public static void emit(String s) {
        if (!ativo.get()) {
            System.out.print(s);
            return;
        }
        synchronized (trava) {
            buffer.append(s);
            int excesso = buffer.length() - MAX_BUFFER;
            if (excesso > 0) {
                buffer.delete(0, excesso);
                removidos += excesso;
            }
        }
    }

    public static void flush() {
        if (!ativo.get()) System.out.flush();
    }

    private static String trecho(long desde) {
        synchronized (trava) {
            long idx = desde - removidos;
            if (idx < 0) idx = 0;
            if (idx >= buffer.length()) return "";
            return buffer.substring((int) idx);
        }
    }

    public static Integer lerTecla() {
        synchronized (teclas) {
            return teclas.poll();
        }
    }

    private static void enfileirar(int codigo) {
        synchronized (teclas) {
            teclas.offer(codigo);
        }
    }

    private static void pagina(HttpExchange ex) throws IOException {
        if (!"GET".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(405, -1); return; }
        byte[] body = PAGINA.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.sendResponseHeaders(200, body.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(body); }
    }

    private static void saida(HttpExchange ex) throws IOException {
        if (!"GET".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(405, -1); return; }
        long desde = 0;
        String query = ex.getRequestURI().getRawQuery();
        if (query != null) {
            for (String par : query.split("&")) {
                int eq = par.indexOf('=');
                if (eq > 0 && par.substring(0, eq).equals("from")) {
                    try { desde = Long.parseLong(par.substring(eq + 1)); } catch (NumberFormatException ignored) { }
                }
            }
        }
        byte[] body = trecho(desde).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        ex.sendResponseHeaders(200, body.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(body); }
    }

    private static void tecla(HttpExchange ex) throws IOException {
        if (!"POST".equals(ex.getRequestMethod())) { ex.sendResponseHeaders(405, -1); return; }
        byte[] raw;
        try (InputStream in = ex.getRequestBody()) { raw = in.readAllBytes(); }
        String body = new String(raw, StandardCharsets.UTF_8).trim();
        for (String parte : body.split("[,\\s]+")) {
            if (parte.isEmpty()) continue;
            try {
                int k = Integer.parseInt(parte);
                if (k >= 0 && k < 1_000_000) enfileirar(k);
            } catch (NumberFormatException ignored) { /* ignora lixo */ }
        }
        ex.sendResponseHeaders(204, -1);
    }

    private static final String PAGINA = """
            <!doctype html><html><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>jax web</title>
            <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/@xterm/xterm@5.5.0/css/xterm.css">
            <style>
            html,body{margin:0;height:100%;background:#000}
            #term{height:100vh;background:#000}
            </style></head>
            <body><div id="term"></div>
            <script src="https://cdn.jsdelivr.net/npm/@xterm/xterm@5.5.0/lib/xterm.js"></script>
            <script>
            var t = new Terminal({cursorBlink:true,fontSize:15,theme:{background:'#000000',foreground:'#dddddd'}});
            t.open(document.getElementById('term'));
            t.focus();
            var off = 0;
            function enviar(k){ fetch('/key', {method:'POST', body: String(k)}); }
            t.onData(function (d) {
                if (d === '\\x1b[A') return enviar(1000);
                if (d === '\\x1b[B') return enviar(1001);
                if (d === '\\x1b[D') return enviar(1002);
                if (d === '\\x1b[C') return enviar(1003);
                if (d === '\\r') return enviar(13);
                for (var i = 0; i < d.length; i++) enviar(d.charCodeAt(i));
            });
            function poll() {
                fetch('/out?from=' + off).then(function (r) { return r.text(); }).then(function (txt) {
                    if (txt.length) { t.write(txt); off += txt.length; }
                }).catch(function () {}).finally(function () { setTimeout(poll, 80); });
            }
            poll();
            </script></body></html>
            """;
}
