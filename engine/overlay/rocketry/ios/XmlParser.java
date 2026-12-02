// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.AttributesImpl;
import org.xml.sax.helpers.DefaultHandler;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;

/**
 * A small XML parser for ORK files (TeaVM has none). It checks that the document is well formed and
 * reports elements, attributes and text to a SAX handler. Entities declared in a DOCTYPE are refused,
 * so a file cannot grow or read other files through them.
 */
public final class XmlParser {
    private final String text;
    private final DefaultHandler handler;
    private int at;

    private XmlParser(String text, DefaultHandler handler) {
        this.text = text;
        this.handler = handler;
    }

    public static void parse(InputSource source, DefaultHandler handler) throws IOException, SAXException {
        String text;
        if (source.getCharacterStream() != null) text = read(source.getCharacterStream());
        else if (source.getByteStream() != null) text = decode(source.getByteStream().readAllBytes(), source.getEncoding());
        else throw new IOException("There is nothing to read");
        new XmlParser(text.replace("\r\n", "\n").replace('\r', '\n'), handler).document();
    }

    private static String read(Reader reader) throws IOException {
        var text = new StringBuilder();
        char[] buffer = new char[8192];
        for (int n; (n = reader.read(buffer)) >= 0; ) text.append(buffer, 0, n);
        return text.toString();
    }

    private static String decode(byte[] bytes, String encoding) throws IOException {
        Charset charset = StandardCharsets.UTF_8;
        int skip = 0;
        if (bytes.length > 2 && bytes[0] == (byte) 0xEF && bytes[1] == (byte) 0xBB && bytes[2] == (byte) 0xBF) skip = 3;
        else if (bytes.length > 1 && bytes[0] == (byte) 0xFE && bytes[1] == (byte) 0xFF) { charset = StandardCharsets.UTF_16BE; skip = 2; }
        else if (bytes.length > 1 && bytes[0] == (byte) 0xFF && bytes[1] == (byte) 0xFE) { charset = StandardCharsets.UTF_16LE; skip = 2; }
        else {
            if (encoding == null) {
                String head = new String(bytes, 0, Math.min(bytes.length, 200), StandardCharsets.ISO_8859_1);
                int end = head.indexOf("?>");
                int name = head.startsWith("<?xml") && end > 0 ? head.substring(0, end).indexOf("encoding") : -1;
                if (name > 0) {
                    String rest = head.substring(head.indexOf('=', name) + 1, end).trim();
                    int close = rest.length() > 1 ? rest.indexOf(rest.charAt(0), 1) : -1;
                    if (close > 0) encoding = rest.substring(1, close);
                }
            }
            if (encoding != null) {
                String upper = encoding.toUpperCase(java.util.Locale.ROOT);
                if (upper.equals("ISO-8859-1") || upper.equals("US-ASCII") || upper.equals("WINDOWS-1252")) charset = StandardCharsets.ISO_8859_1;
                else if (!upper.equals("UTF-8") && !upper.equals("UTF8")) throw new IOException("Unsupported encoding " + encoding);
            }
        }
        return new String(bytes, skip, bytes.length - skip, charset);
    }

    private SAXException error(String what) {
        int line = 1;
        for (int i = 0; i < at && i < text.length(); i++) if (text.charAt(i) == '\n') line++;
        return new SAXException("XML line " + line + ": " + what);
    }

    private boolean starts(String what) { return text.startsWith(what, at); }

    private void skipTo(String end) throws SAXException {
        int found = text.indexOf(end, at);
        if (found < 0) throw error("missing " + end);
        at = found + end.length();
    }

    private static boolean space(char c) { return c == ' ' || c == '\n' || c == '\t' || c == '\r'; }

    private boolean spaces() {
        int from = at;
        while (at < text.length() && space(text.charAt(at))) at++;
        return at > from;
    }

    private static boolean nameChar(char c, boolean first) {
        return c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z' || c == '_' || c == ':' || c >= 0xC0
                || !first && (c >= '0' && c <= '9' || c == '-' || c == '.' || c == 0xB7);
    }

    private String name() throws SAXException {
        int from = at;
        while (at < text.length() && nameChar(text.charAt(at), at == from)) at++;
        if (at == from) throw error("a name was expected");
        return text.substring(from, at);
    }

    private static String local(String name) { return name.substring(name.indexOf(':') + 1); }

    /** The value of the reference at {@code at}, which is moved past it. */
    private String reference() throws SAXException {
        int end = text.indexOf(';', at);
        if (end < 0 || end - at > 12) throw error("a broken reference");
        String name = text.substring(at + 1, end);
        at = end + 1;
        switch (name) {
            case "lt": return "<";
            case "gt": return ">";
            case "amp": return "&";
            case "quot": return "\"";
            case "apos": return "'";
            default:
        }
        try {
            if (name.startsWith("#")) {
                int code = name.startsWith("#x") ? Integer.parseInt(name.substring(2), 16) : Integer.parseInt(name.substring(1));
                if (allowed(code)) return new String(Character.toChars(code));
            }
        } catch (NumberFormatException e) {
            // reported below
        }
        throw error("an unknown reference &" + name + ";");
    }

    private static boolean allowed(int c) {
        return c == 9 || c == 10 || c == 13 || c >= 0x20 && c <= 0xD7FF || c >= 0xE000 && c <= 0xFFFD || c >= 0x10000 && c <= 0x10FFFF;
    }

    private void document() throws SAXException {
        handler.startDocument();
        var open = new ArrayDeque<String>();
        boolean root = false;
        while (at < text.length()) {
            if (text.charAt(at) != '<') {
                characters(open.isEmpty());
            } else if (starts("<!--")) {
                at += 4;
                skipTo("-->");
            } else if (starts("<![CDATA[")) {
                if (open.isEmpty()) throw error("text outside the document");
                int from = at + 9;
                at = from;
                skipTo("]]>");
                send(text.substring(from, at - 3));
            } else if (starts("<?")) {
                skipTo("?>");
            } else if (starts("<!DOCTYPE")) {
                if (root) throw error("a misplaced DOCTYPE");
                int end = text.indexOf('>', at), inner = text.indexOf('[', at);
                if (end < 0 || inner >= 0 && inner < end) throw error("a DOCTYPE with declarations is not supported");
                at = end + 1;
            } else if (starts("</")) {
                at += 2;
                String name = name();
                spaces();
                if (!starts(">") || open.isEmpty() || !open.pop().equals(name)) throw error("an unexpected </" + name + ">");
                at++;
                handler.endElement("", local(name), name);
            } else {
                if (open.isEmpty() && root) throw error("a second document element");
                root = true;
                at++;
                element(open);
            }
        }
        if (!open.isEmpty()) throw error("<" + open.peek() + "> is not closed");
        if (!root) throw error("the document is empty");
        handler.endDocument();
    }

    private void element(ArrayDeque<String> open) throws SAXException {
        String name = name();
        var attributes = new AttributesImpl();
        while (true) {
            boolean gap = spaces();
            if (starts("/>")) {
                at += 2;
                handler.startElement("", local(name), name, attributes);
                handler.endElement("", local(name), name);
                return;
            }
            if (starts(">")) {
                at++;
                open.push(name);
                handler.startElement("", local(name), name, attributes);
                return;
            }
            if (!gap) throw error("<" + name + "> is broken");
            String key = name();
            spaces();
            if (!starts("=")) throw error("a value is missing for " + key);
            at++;
            spaces();
            char quote = at < text.length() ? text.charAt(at) : 0;
            if (quote != '"' && quote != '\'') throw error("a quoted value is missing for " + key);
            at++;
            var value = new StringBuilder();
            while (true) {
                if (at >= text.length()) throw error("the value of " + key + " does not end");
                char c = text.charAt(at);
                if (c == quote) break;
                if (c == '<') throw error("< in the value of " + key);
                if (c == '&') value.append(reference());
                else {
                    value.append(space(c) ? ' ' : c);
                    at++;
                }
            }
            at++;
            if (attributes.getIndex(key) >= 0) throw error(key + " is repeated");
            if (!key.equals("xmlns") && !key.startsWith("xmlns:")) attributes.addAttribute("", local(key), key, "CDATA", value.toString());
        }
    }

    private void characters(boolean outside) throws SAXException {
        var value = new StringBuilder();
        while (at < text.length() && text.charAt(at) != '<') {
            char c = text.charAt(at);
            if (c == '&') {
                value.append(reference());
                continue;
            }
            if (c < ' ' && !space(c)) throw error("a character that is not allowed");
            value.append(c);
            at++;
        }
        if (!outside) send(value.toString());
        else if (!value.toString().isBlank()) throw error("text outside the document");
    }

    private void send(String value) throws SAXException {
        handler.characters(value.toCharArray(), 0, value.length());
    }
}
