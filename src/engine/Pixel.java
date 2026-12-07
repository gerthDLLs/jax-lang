package engine;

/** Pixel "solto": caractere + cores. Usado tanto pelo jogo quanto pela linguagem JAX. */
public record Pixel(char glyph, int fg, int bg) {}
