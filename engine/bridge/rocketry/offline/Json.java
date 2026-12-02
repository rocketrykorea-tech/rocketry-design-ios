// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.offline;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/** Writes maps, lists, arrays, texts, numbers and booleans as JSON; NaN and infinities become null. */
final class Json {
    private Json() {}

    /** A map that keeps its order: name, value, name, value… */
    static Map<String, Object> of(Object... pairs) {
        var map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < pairs.length; i += 2) map.put((String) pairs[i], pairs[i + 1]);
        return map;
    }

    static String write(Object value) {
        var out = new StringBuilder();
        write(value, out);
        return out.toString();
    }

    private static void write(Object value, StringBuilder out) {
        if (value == null) out.append("null");
        else if (value instanceof String text) text(text, out);
        else if (value instanceof Double n) out.append(Double.isFinite(n) ? n.toString() : "null");
        else if (value instanceof Boolean || value instanceof Integer || value instanceof Long) out.append(value);
        else if (value instanceof Map<?, ?> map) {
            out.append('{');
            boolean first = true;
            // Maps without an order of their own are sorted, so the answer does not depend on the platform.
            for (var entry : (map instanceof LinkedHashMap ? map : new java.util.TreeMap<>(map)).entrySet()) {
                if (!first) out.append(',');
                first = false;
                text((String) entry.getKey(), out);
                out.append(':');
                write(entry.getValue(), out);
            }
            out.append('}');
        } else if (value instanceof Collection<?> list) {
            out.append('[');
            boolean first = true;
            for (var item : list) {
                if (!first) out.append(',');
                first = false;
                write(item, out);
            }
            out.append(']');
        } else if (value instanceof double[] numbers) {
            out.append('[');
            for (int i = 0; i < numbers.length; i++) {
                if (i > 0) out.append(',');
                out.append(Double.isFinite(numbers[i]) ? Double.toString(numbers[i]) : "null");
            }
            out.append(']');
        } else if (value instanceof double[][] rows) {
            write(java.util.Arrays.asList((Object[]) rows), out);
        } else {
            throw new IllegalArgumentException("Cannot write " + value.getClass());
        }
    }

    private static void text(String text, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < ' ' || c == ' ' || c == ' ') {
                String hex = Integer.toHexString(c);
                out.append("\\u").append("0".repeat(4 - hex.length())).append(hex);
            } else out.append(c);
        }
        out.append('"');
    }
}
