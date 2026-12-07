package br.alertacripto;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Funções de texto e número (sem dependência do Android). */
public final class Util {
    private Util() {}

    /** Converte "1.500,50", "1,500.50", "0,00000123", "1.2e-6" em número. NaN se inválido. */
    public static double parseNumber(String s) {
        if (s == null) return Double.NaN;
        s = s.trim().replace(" ", "").replace("$", "").replace("%", "");
        if (s.isEmpty()) return Double.NaN;
        int lc = s.lastIndexOf(',');
        int ld = s.lastIndexOf('.');
        if (lc >= 0 && ld >= 0) {
            if (lc > ld) s = s.replace(".", "").replace(',', '.');
            else s = s.replace(",", "");
        } else if (lc >= 0) {
            int count = s.length() - s.replace(",", "").length();
            if (count > 1) s = s.replace(",", "");
            else s = s.replace(',', '.');
        } else if (ld >= 0) {
            int count = s.length() - s.replace(".", "").length();
            if (count > 1) s = s.replace(".", "");
        }
        try {
            double d = Double.parseDouble(s);
            if (Double.isNaN(d) || Double.isInfinite(d)) return Double.NaN;
            return d;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Extrai os números de um texto como "200 500, 1000" -> [200, 500, 1000]. */
    public static List<Double> parseTargets(String text) {
        TreeSet<Double> set = new TreeSet<>();
        if (text != null) {
            Matcher m = Pattern.compile("\\d+(?:[.,]\\d+)?").matcher(text);
            while (m.find()) {
                double d = parseNumber(m.group());
                if (d > 0) set.add(d);
            }
        }
        return new ArrayList<>(set);
    }

    public static boolean has(List<Double> list, double v) {
        for (Double d : list) {
            if (Math.abs(d - v) < 1e-9) return true;
        }
        return false;
    }

    public static String fmtTarget(double t) {
        if (t == Math.rint(t)) return String.valueOf((long) t);
        return String.valueOf(t);
    }

    public static String fmtPrice(double n) {
        if (Double.isNaN(n) || Double.isInfinite(n)) return "-";
        if (n == 0) return "0";
        double a = Math.abs(n);
        if (a >= 100) return String.format(Locale.US, "%,.2f", n);
        if (a >= 1) return String.format(Locale.US, "%.4f", n);
        int dec = (int) Math.min(14, Math.max(4, -Math.floor(Math.log10(a)) + 3));
        return String.format(Locale.US, "%." + dec + "f", n);
    }

    public static String usd(double n) {
        return (n < 0 ? "-" : "") + "$" + fmtPrice(Math.abs(n));
    }

    public static String fmtPct(double p) {
        String s = Math.abs(p) >= 100
                ? String.format(Locale.US, "%.0f", p)
                : String.format(Locale.US, "%.1f", p);
        return (p >= 0 ? "+" : "") + s + "%";
    }
}
