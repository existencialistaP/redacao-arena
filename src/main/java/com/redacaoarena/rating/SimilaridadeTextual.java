package com.redacaoarena.rating;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SimilaridadeTextual {

    private static final Pattern TOKEN = Pattern.compile("[a-z0-9à-ÿ]+");
    private static final int TAMANHO_SHINGLE = 5;

    private SimilaridadeTextual() {}

    public static double jaccard5Grams(String a, String b) {
        List<String> tokensA = tokenizar(a);
        List<String> tokensB = tokenizar(b);
        Set<String> shinglesA = shingles(tokensA);
        Set<String> shinglesB = shingles(tokensB);
        if (shinglesA.isEmpty() && shinglesB.isEmpty()) {
            if (tokensA.isEmpty() || tokensB.isEmpty()) {
                return tokensA.isEmpty() && tokensB.isEmpty() ? 1.0 : 0.0;
            }
            return jaccard(new HashSet<>(tokensA), new HashSet<>(tokensB));
        }
        return jaccard(shinglesA, shinglesB);
    }

    public static boolean ehSuspeita(String a, String b, double limiar) {
        return jaccard5Grams(a, b) >= limiar;
    }

    private static List<String> tokenizar(String texto) {
        List<String> tokens = new ArrayList<>();
        if (texto == null) {
            return tokens;
        }
        Matcher m = TOKEN.matcher(texto.toLowerCase(Locale.ROOT));
        while (m.find()) {
            tokens.add(m.group());
        }
        return tokens;
    }

    private static Set<String> shingles(List<String> tokens) {
        Set<String> set = new HashSet<>();
        for (int i = 0; i + TAMANHO_SHINGLE <= tokens.size(); i++) {
            set.add(String.join(" ", tokens.subList(i, i + TAMANHO_SHINGLE)));
        }
        return set;
    }

    private static double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1.0;
        }
        Set<String> intersecao = new HashSet<>(a);
        intersecao.retainAll(b);
        Set<String> uniao = new HashSet<>(a);
        uniao.addAll(b);
        return (double) intersecao.size() / uniao.size();
    }
}
