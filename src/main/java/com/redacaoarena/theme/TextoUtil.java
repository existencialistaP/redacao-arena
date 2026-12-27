package com.redacaoarena.theme;

public final class TextoUtil {

    private TextoUtil() {}

    /**
     * Conta linhas do texto: segmentos separados por quebra de linha,
     * ignorando linhas vazias no fim. Linhas em branco internas contam.
     */
    public static int contarLinhas(String texto) {
        if (texto == null || texto.isBlank()) {
            return 0;
        }
        String limpo = texto.replace("\r\n", "\n").replace('\r', '\n');
        int fim = limpo.length();
        while (fim > 0 && limpo.charAt(fim - 1) == '\n') {
            fim--;
        }
        if (fim == 0) {
            return 0;
        }
        return limpo.substring(0, fim).split("\n", -1).length;
    }

    public static int contarCaracteres(String texto) {
        return texto == null ? 0 : texto.length();
    }
}
