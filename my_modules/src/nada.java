/**
 * Implementação da biblioteca 'nada' para jax v2.
 * O jaxc compila este .java e casa cada NATIVE do nada.api.jax com um
 * método estático de mesmo nome e aridade por reflexão (sem JNI).
 */
public final class nada {
    private nada() {}

    public static long soma(long a, long b) {
        return a + b;
    }

    public static String maiusculas(String texto) {
        return texto.toUpperCase(java.util.Locale.ROOT);
    }

    public static long agoramillis() {
        return System.currentTimeMillis();
    }
}
