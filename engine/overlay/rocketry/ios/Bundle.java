// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.Set;

/**
 * OpenRocket's l10n files with the same fallback as the ResourceBundle that the Android app uses:
 * the language's file, then the English base file. The build converts all of them to UTF-8.
 */
public final class Bundle {
    private final Map<String, String> texts = new HashMap<>();

    private Bundle() {}

    public static Bundle load(Locale locale) {
        var bundle = new Bundle();
        bundle.add("/l10n/messages.properties", true);
        String name = "";
        for (String part : locale.toString().split("_")) {
            if (part.isEmpty()) continue;
            name += "_" + part;
            bundle.add("/l10n/messages" + name + ".properties", false);
        }
        return bundle;
    }

    private void add(String path, boolean required) {
        try (var stream = Bundle.class.getResourceAsStream(path)) {
            if (stream != null) parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), texts);
            else if (required) throw new MissingResourceException("Missing " + path, path, "");
        } catch (IOException e) {
            throw new MissingResourceException("Cannot read " + path + ": " + e, path, "");
        }
    }

    /**
     * The .properties format, as java.util.Properties reads it. TeaVM 0.17.0's own reader keeps only
     * one byte of each character, which breaks every language beyond Latin-1.
     */
    public static void parse(String text, Map<String, String> into) {
        int at = 0, n = text.length();
        while (at < n) {
            // One logical line: leading white space is skipped, also after a line that ends in a backslash.
            var line = new StringBuilder();
            boolean first = true, more = true;
            while (more && at < n) {
                while (at < n && blank(text.charAt(at))) at++;
                int start = at;
                while (at < n && text.charAt(at) != '\n' && text.charAt(at) != '\r') at++;
                String part = text.substring(start, at);
                if (at < n) at += text.startsWith("\r\n", at) ? 2 : 1;
                if (first && (part.isEmpty() || part.charAt(0) == '#' || part.charAt(0) == '!')) break;
                first = false;
                int slashes = 0;
                while (slashes < part.length() && part.charAt(part.length() - 1 - slashes) == '\\') slashes++;
                more = slashes % 2 == 1;
                line.append(more ? part.substring(0, part.length() - 1) : part);
            }
            if (line.length() == 0) continue;
            int key = 0;
            while (key < line.length() && line.charAt(key) != '=' && line.charAt(key) != ':' && !blank(line.charAt(key))) {
                key += line.charAt(key) == '\\' ? 2 : 1;
            }
            key = Math.min(key, line.length());
            int value = key;
            while (value < line.length() && blank(line.charAt(value))) value++;
            if (value < line.length() && (line.charAt(value) == '=' || line.charAt(value) == ':')) value++;
            while (value < line.length() && blank(line.charAt(value))) value++;
            into.put(plain(line.substring(0, key)), plain(line.substring(value)));
        }
    }

    private static boolean blank(char c) { return c == ' ' || c == '\t' || c == '\f'; }

    private static String plain(String text) {
        if (text.indexOf('\\') < 0) return text;
        var out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c != '\\' || i + 1 == text.length()) {
                if (c != '\\') out.append(c);
                continue;
            }
            c = text.charAt(++i);
            if (c == 'u' && i + 5 <= text.length()) {
                out.append((char) Integer.parseInt(text.substring(i + 1, i + 5), 16));
                i += 4;
            } else {
                out.append(c == 't' ? '\t' : c == 'n' ? '\n' : c == 'r' ? '\r' : c == 'f' ? '\f' : c);
            }
        }
        return out.toString();
    }

    public String getString(String key) {
        String text = texts.get(key);
        if (text == null) throw new MissingResourceException("No text for " + key, "messages", key);
        return text;
    }

    public boolean containsKey(String key) { return texts.containsKey(key); }

    public Set<String> keySet() { return texts.keySet(); }
}
