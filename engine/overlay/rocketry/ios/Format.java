// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * String.format for decimal numbers: TeaVM 0.17.0 has no %e and %g, and its %f rounds differently,
 * drops leading zeros when there is a width, and writes infinity as a symbol. These are written here
 * as in the JDK (from the number's shortest decimal form, rounded half up); everything else, and
 * the flags that the engine does not use with them, is left to String.format. Only formats without argument indexes ("%1$s") are supported, as in the engine.
 * Stage redirects the engine's and app's calls here.
 */
public final class Format {
    private Format() {}

    public static String format(String format, Object... args) { return format(Locale.getDefault(), format, args); }

    public static String format(Locale locale, String format, Object... args) {
        if (args == null) return String.format(locale, format, args);
        var changed = new StringBuilder();
        Object[] values = args.clone();
        int next = 0;
        for (int i = 0; i < format.length(); ) {
            char c = format.charAt(i);
            if (c != '%') {
                changed.append(c);
                i++;
                continue;
            }
            int end = i + 1;
            while (end < format.length() && "-#+ 0,(.123456789".indexOf(format.charAt(end)) >= 0) end++;
            if (end == format.length()) throw new IllegalArgumentException("Broken format " + format);
            char kind = format.charAt(end);
            String spec = format.substring(i + 1, end);
            if (kind != '%' && kind != 'n') {
                int dot = spec.indexOf('.');
                String flags = dot < 0 ? spec : spec.substring(0, dot);
                boolean left = flags.startsWith("-");
                if (left) flags = flags.substring(1);
                boolean plain = flags.isEmpty() || flags.charAt(0) >= '1' && flags.charAt(0) <= '9';
                if (plain && "eEgGf".indexOf(kind) >= 0 && next < values.length
                        && (values[next] instanceof Double || values[next] instanceof Float)) {
                    int precision = dot < 0 ? 6 : Integer.parseInt(spec.substring(dot + 1));
                    double value = ((Number) values[next]).doubleValue();
                    String text = kind == 'f' ? decimal(value, precision)
                            : Character.toLowerCase(kind) == 'e' ? exponent(value, precision) : general(value, precision);
                    values[next] = Character.isUpperCase(kind) ? text.toUpperCase(Locale.ROOT) : text;
                    changed.append('%').append(left ? "-" : "").append(flags).append('s');
                } else {
                    changed.append('%').append(spec).append(kind);
                }
                next++;
            } else {
                changed.append('%').append(spec).append(kind);
            }
            i = end + 1;
        }
        return String.format(locale, changed.toString(), values);
    }

    private static String special(double value) {
        return Double.isNaN(value) ? "NaN" : Double.isInfinite(value) ? value > 0 ? "Infinity" : "-Infinity" : null;
    }

    private static String sign(double value) { return value < 0 || value == 0 && 1 / value < 0 ? "-" : ""; }

    static String decimal(double value, int precision) {
        String special = special(value);
        return special != null ? special : sign(value) + new BigDecimal(Double.toString(Math.abs(value)))
                .setScale(precision, RoundingMode.HALF_UP).toPlainString();
    }

    static String exponent(double value, int precision) {
        String special = special(value);
        if (special != null) return special;
        String digits;
        int exponent = 0;
        if (value == 0) {
            digits = "0".repeat(precision + 1);
        } else {
            var number = new BigDecimal(Double.toString(Math.abs(value)));
            exponent = number.precision() - number.scale() - 1;
            var scaled = number.movePointLeft(exponent).setScale(precision, RoundingMode.HALF_UP);
            if (scaled.compareTo(BigDecimal.TEN) >= 0) {
                exponent++;
                scaled = number.movePointLeft(exponent).setScale(precision, RoundingMode.HALF_UP);
            }
            digits = scaled.unscaledValue().toString();
        }
        int size = Math.abs(exponent);
        return sign(value) + digits.charAt(0) + (precision > 0 ? "." + digits.substring(1) : "")
                + (exponent < 0 ? "e-" : "e+") + (size < 10 ? "0" : "") + size;
    }

    static String general(double value, int precision) {
        String special = special(value);
        if (special != null) return special;
        if (precision == 0) precision = 1;
        if (value == 0) return sign(value) + "0" + (precision > 1 ? "." + "0".repeat(precision - 1) : "");
        String e = exponent(value, precision - 1);
        int exponent = Integer.parseInt(e.substring(e.indexOf('e') + 1).replace("+", ""));
        if (exponent < -4 || exponent >= precision) return e;
        return sign(value) + new BigDecimal(Double.toString(Math.abs(value)))
                .setScale(precision - 1 - exponent, RoundingMode.HALF_UP).toPlainString();
    }
}
