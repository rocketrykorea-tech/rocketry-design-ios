// SPDX-License-Identifier: GPL-3.0-or-later
import rocketry.ios.Collator;
import rocketry.ios.Format;
import rocketry.ios.UUID;
import rocketry.offline.Commands;

import java.util.Locale;

/**
 * Prints the same lines on the PC and in the converted engine (Check-Engine.ps1 compares them):
 * the replacements for missing Java classes, and the app's commands from start to flight. Random
 * ids are left out. On the PC, EngineCheck also compares the replacements with the JDK.
 */
public final class Compare {
    static final double[] NUMBERS = {0, -0.0, 1, -1, 0.5, 9.9995, 9.99949, 99999.95, 123456.789, 1e-5, 1.25e-7, 4.9e-5, 0.00012345,
            1e7, 1e21, 1.7976931348623157e308, -2.5e-9, 3.0000000000000004, 0.1 + 0.2, 1234567.125, 999999.5,
            Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};

    static String hash(String text) {
        long h = 1125899906842597L;
        for (int i = 0; i < text.length(); i++) h = 31 * h + text.charAt(i);
        return Long.toHexString(h);
    }

    private static String plain(String json) {
        return json.replaceAll("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", "ID");
    }

    /** Numbers to nine digits: the last bits of a calculation may differ between Java and JavaScript. */
    private static String rounded(String json) {
        var out = new StringBuilder();
        var m = java.util.regex.Pattern.compile("-?[0-9]+\\.[0-9]+(E-?[0-9]+)?").matcher(json);
        int at = 0;
        while (m.find()) {
            double v = Double.parseDouble(m.group());
            out.append(json, at, m.start()).append(Math.abs(v) < 1e-9 ? "0" : Format.format(Locale.ROOT, "%.6e", v));
            at = m.end();
        }
        return out.append(json.substring(at)).toString();
    }

    private static void show(String name, String json) {
        String text = plain(json);
        // Parts, outlines and motors of equal rank come in the order of their ids' hash codes, which
        // differs between Java and TeaVM (and for new parts between two runs on the PC).
        String[] pieces = rounded(text).split("[{}\\[\\],\"] ?");
        java.util.Arrays.sort(pieces);
        String sorted = String.join("|", pieces);
        System.out.println("CMD " + name + " " + (json.startsWith("{\"error\"") ? text : sorted.length() + " " + hash(sorted)));
    }

    private static String value(String json, String key) {
        int at = json.indexOf("\"" + key + "\":\"");
        return at < 0 ? "" : json.substring(at + key.length() + 4, json.indexOf('"', at + key.length() + 4));
    }

    public static void main(String[] args) {
        for (String format : new String[]{"%.3e", "%.0e", "%e", "%g", "%.4g", "%6.4g", "%.8f", "%.2f", "%3.2f", "%.1f", "%.0f", "%.4f"}) {
            var line = new StringBuilder("FORMAT " + format);
            for (double v : NUMBERS) line.append(" ").append(Format.format(Locale.ROOT, format, v));
            System.out.println(line);
        }
        var id = UUID.fromString("0c9fb31a-8a4e-4d8f-bf2c-9b7d5f9e0a11");
        System.out.println("UUID " + id + " " + id.hashCode() + " " + new UUID(-5, 7) + " " + new UUID(1, 2).compareTo(new UUID(-1, 2)));
        var collator = Collator.getInstance(Locale.US);
        collator.setStrength(Collator.PRIMARY);
        System.out.println("COLLATOR " + collator.compare("A-10", "a10") + collator.compare("B6", "A8") + collator.compare("C", "C6"));

        var commands = new Commands();
        show("start", commands.call("start", "ko-KR,en-US"));
        show("blank", commands.call("blank"));
        show("build body", commands.call("build", "Bodytube"));
        show("build fins", commands.call("build", "Trapezoidal"));
        show("motors", commands.call("motors", "", "", "-1", "0.0227", ""));
        show("motors searched", commands.call("motors", "Estes", "C", "2", "", "c6"));
        show("motor", commands.call("motor", "4dc031a0d591966f87e840f87da6f42c"));
        show("build motor", commands.call("buildMotor", "4dc031a0d591966f87e840f87da6f42c", "4.0"));
        show("build chute", commands.call("build", "Parachute"));
        show("condition", commands.call("condition", "Average", "3"));
        show("bad condition", commands.call("condition", "Average", "x"));
        show("simulate", commands.call("simulate"));
        String exported = value(commands.call("export"), "ork");
        show("reopen", commands.call("open", exported, ""));
        show("undo unavailable", commands.call("undo"));
        show("freeform", commands.call("build", "Freeform"));
        show("fin problem", commands.call("finProblem", "0,0;20,30;10,30;40,0"));
        show("fin crossing", commands.call("finProblem", "0,0;30,30;5,20;25,5;40,0"));
        show("broken file", commands.call("open", "bm90IGEgcm9ja2V0", ""));
        show("broken xml", commands.call("open", java.util.Base64.getEncoder().encodeToString(
                "<?xml version='1.0'?><openrocket version='1.10'><rocket></openrocket>".getBytes()), ""));
        for (String key : new String[]{"simple", "tubefin", "printed", "cluster", "winglets", "wide", "release", "dual", "airstart",
                "classic", "elliptical", "payload"}) {
            String example = commands.call("example", key);
            show("example " + key, example.replace(value(example, "ork"), ""));
            // In calm air: the engine's turbulence has a new random seed each time, also on the PC.
            commands.call("open", value(example, "ork"), "");
            commands.call("condition", "Average", "0");
            commands.call("condition", "StandardDeviation", "0");
            String flight = commands.call("simulate");
            System.out.println("FLIGHT " + key + " " + rounded(flight.substring(flight.indexOf("\"stats\""))));
        }
        // Names, saving and reopening in letters beyond Latin-1; kept designs get the new language's names.
        commands.call("blank");
        show("typed name", commands.call("set", "Name", "로켓 <&\"'> 日本語 Ракета 🚀"));
        String kept = value(commands.call("export"), "ork");
        show("reopened name", commands.call("open", kept, "ko"));
        System.out.println("CMD name kept " + commands.call("open", kept, "").contains("로켓 <&\\\"'> 日本語 Ракета 🚀"));
        System.out.println("COMPARE DONE");
    }
}
