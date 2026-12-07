package engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tela de 20x20 pixels, renderizada no terminal com sequências ANSI (256 cores).
 * Cada pixel ocupa 2 colunas de texto para ficar com formato quadrado.
 */
public final class Tela {
    public static final int LARGURA = 20;
    public static final int ALTURA = 20;

    private final Pixel[][] buffer = new Pixel[ALTURA][LARGURA];
    private final List<Overlay> overlays = new ArrayList<>();

    private record Overlay(int y, int x, String texto, int fg) {}

    public static final Pixel FUNDO = new Pixel(' ', 232, 232);

    public Tela() {
        limpar(FUNDO);
    }

    public void limpar(Pixel p) {
        for (Pixel[] linha : buffer) {
            Arrays.fill(linha, p);
        }
        overlays.clear();
    }

    public void set(int x, int y, Pixel p) {
        if (x >= 0 && x < LARGURA && y >= 0 && y < ALTURA) {
            buffer[y][x] = p;
        }
    }

    /** Desenha um texto por cima da grade, na posição de um pixel (x em 0..19). */
    public void texto(int x, int y, String texto, int fg) {
        overlays.add(new Overlay(y, x, texto, fg));
    }

    public void textoCentralizado(int y, String texto, int fg) {
        int x = Math.max(0, (LARGURA - texto.length()) / 2);
        texto(x, y, texto, fg);
    }

    /** Empurra a grade para o terminal (cursor volta para a home antes de desenhar). */
    public void desenhar() {
        StringBuilder sb = new StringBuilder(8192);
        sb.append("\033[H"); // cursor no canto superior esquerdo
        for (int y = 0; y < ALTURA; y++) {
            for (int x = 0; x < LARGURA; x++) {
                Pixel p = buffer[y][x];
                sb.append("\033[38;5;").append(p.fg())
                  .append(";48;5;").append(p.bg()).append('m');
                sb.append(p.glyph()).append(p.glyph()); // 2 colunas = pixel quadrado
            }
            sb.append("\033[0m\r\n");
        }
        for (Overlay o : overlays) {
            sb.append("\033[").append(o.y() + 1).append(';').append(o.x() * 2 + 1).append('H');
            sb.append("\033[38;5;").append(o.fg()).append('m').append(o.texto()).append("\033[0m");
        }
        overlays.clear();
        System.out.print(sb);
    }

    /** Escreve uma linha da HUD (logo abaixo da grade de 20 linhas). */
    public static void hudLinha(int linha, String conteudo) {
        System.out.print("\033[" + (ALTURA + 1 + linha) + ";1H\033[K" + conteudo);
    }

    /** Apaga tudo abaixo da área da HUD. */
    public static void limparAbaixo() {
        System.out.print("\033[" + (ALTURA + 4) + ";1H\033[J");
    }
}
