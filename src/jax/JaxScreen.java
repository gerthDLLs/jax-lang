package jax;

import engine.Pixel;
import engine.Tela;
import engine.Terminal;
import engine.WebTerm;

/** Tela 20x20 usada pelos programas JAX: grade + HUD de 3 linhas. */
final class JaxScreen {
    private final Tela tela = new Tela();
    private final String[] hud = {"", "", ""};
    private boolean altTela = false;

    void cls(Pixel p) {
        tela.limpar(p != null ? p : new Pixel(' ', 232, 232));
    }

    void setPixel(long x, long y, Pixel p) {
        tela.set((int) x, (int) y, p); // Tela já corta coordenadas fora da grade
    }

    void texto(long x, long y, String s, long fg) {
        tela.texto((int) x, (int) y, s, (int) fg);
    }

    void hud(long indice, String texto) {
        if (indice >= 0 && indice < hud.length) {
            hud[(int) indice] = texto;
        }
    }

    void draw() {
        if (!altTela) {
            Terminal.entrarTelaAlternativa();
            altTela = true;
        }
        tela.desenhar();
        for (int i = 0; i < hud.length; i++) {
            Tela.hudLinha(i, hud[i] == null ? "" : hud[i]);
        }
        Tela.limparAbaixo();
        WebTerm.flush();
    }

    boolean altAtiva() {
        return altTela;
    }

    void fechar() {
        if (altTela) {
            Terminal.sairTelaAlternativa();
            altTela = false;
        }
    }
}
