package engine;

import java.io.IOException;
import java.io.InputStream;

/** Entrada de teclado e controle do terminal (modo raw, tela alternativa). */
public final class Terminal {
    public static final int KEY_NONE = 0;
    public static final int KEY_UP = 1000, KEY_DOWN = 1001, KEY_LEFT = 1002, KEY_RIGHT = 1003;
    public static final int KEY_ENTER = 13;
    public static final int KEY_SPACE = 32;

    private static String sttyState; // estado original do terminal, para restaurar ao sair

    private Terminal() {}

    public static boolean interativo() {
        return System.console() != null;
    }

    public static void preparar() {
        if (WebTerm.ativo()) return;
        try {
            ProcessBuilder captura = new ProcessBuilder("stty", "-g");
            captura.redirectInput(ProcessBuilder.Redirect.INHERIT);
            captura.redirectOutput(ProcessBuilder.Redirect.PIPE);
            Process p = captura.start();
            sttyState = new String(p.getInputStream().readAllBytes()).trim();
            p.waitFor();
            new ProcessBuilder("stty", "-echo", "-icanon", "-isig", "min", "1", "time", "0")
                    .inheritIO().start().waitFor();
        } catch (Exception e) {
            sttyState = null; // sem stty: o programa ainda roda, só sem modo raw
        }
    }

    public static void restaurar() {
        try {
            if (sttyState != null && !sttyState.isEmpty()) {
                new ProcessBuilder("stty", sttyState).inheritIO().start().waitFor();
            } else {
                new ProcessBuilder("stty", "sane").inheritIO().start().waitFor();
            }
        } catch (Exception ignored) {
            // já estamos saindo
        }
    }

    public static void entrarTelaAlternativa() {
        WebTerm.emit("\033[?1049h\033[?25l\033[2J"); // alt screen + esconde cursor + limpa
        WebTerm.flush();
    }

    public static void sairTelaAlternativa() {
        WebTerm.emit("\033[0m\033[?25h\033[?1049l"); // mostra cursor + restaura tela
        WebTerm.flush();
    }

    /** Leitura bloqueante de uma tecla (usada pelo jogo principal). */
    public static int lerTecla() throws IOException {
        if (WebTerm.ativo()) {
            while (true) {
                Integer k = WebTerm.lerTecla();
                if (k != null) return k;
                try { Thread.sleep(30); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return 0; }
            }
        }
        int b = System.in.read();
        if (b == 27) {
            int b1 = lerByteComTimeout(System.in, 30);
            if (b1 == -1) return 27;
            int b2 = lerByteComTimeout(System.in, 30);
            return decodificar(b1, b2, 27);
        }
        return b;
    }

    /**
     * Leitura não-bloqueante: devolve null se não há tecla pendente.
     * Usada pela função KEY() da linguagem JAX em laços de jogo em tempo real.
     */
    public static Integer lerTeclaAgora() {
        if (WebTerm.ativo()) return WebTerm.lerTecla();
        try {
            InputStream in = System.in;
            if (in.available() <= 0) return null;
            int b = in.read();
            if (b == 27) {
                int b1 = lerByteComTimeout(in, 12);
                if (b1 == -1) return 27;
                int b2 = lerByteComTimeout(in, 12);
                return decodificar(b1, b2, 27);
            }
            return b;
        } catch (IOException e) {
            return null;
        }
    }

    private static int decodificar(int b1, int b2, int fallback) {
        if (b1 == '[') {
            return switch (b2) {
                case 'A' -> KEY_UP;
                case 'B' -> KEY_DOWN;
                case 'C' -> KEY_RIGHT;
                case 'D' -> KEY_LEFT;
                default -> -1;
            };
        }
        return fallback;
    }

    private static int lerByteComTimeout(InputStream in, long ms) throws IOException {
        long fim = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < fim) {
            if (in.available() > 0) return in.read();
            try {
                Thread.sleep(2);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return -1;
            }
        }
        return -1;
    }
}
