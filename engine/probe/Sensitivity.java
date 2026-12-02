// SPDX-License-Identifier: GPL-3.0-or-later
import rocketry.offline.Commands;

/** PC only: how much an immeasurably small change of the launch rod changes each example's flight. */
public final class Sensitivity {
    private static String value(String json, String key) {
        int at = json.indexOf("\"" + key + "\":\"");
        return json.substring(at + key.length() + 4, json.indexOf('"', at + key.length() + 4));
    }

    private static double[] stats(String json) {
        var m = java.util.regex.Pattern.compile("\"value\":(-?[0-9.E-]+)").matcher(json.substring(json.indexOf("\"stats\"")));
        var list = new java.util.ArrayList<Double>();
        while (m.find()) list.add(Double.parseDouble(m.group(1)));
        return list.stream().mapToDouble(d -> d).toArray();
    }

    public static void main(String[] args) {
        var commands = new Commands();
        commands.call("start", "en");
        for (String key : new String[]{"simple", "tubefin", "printed", "cluster", "winglets", "wide", "release", "dual", "airstart",
                "classic", "elliptical", "payload"}) {
            String ork = value(commands.call("example", key), "ork");
            double[] first = null;
            double largest = 0;
            for (int i = 0; i <= 12; i++) {
                commands.call("open", ork, "");
                commands.call("condition", "Average", "0");
                commands.call("condition", "StandardDeviation", "0");
                if (i > 0) commands.call("condition", "LaunchAltitude", String.valueOf(i * 1e-9)); // nanometres
                double[] now = stats(commands.call("simulate"));
                if (first == null) first = now;
                for (int k = 0; k < now.length; k++) {
                    largest = Math.max(largest, Math.abs(now[k] - first[k]) / Math.max(Math.abs(first[k]), 1e-6));
                }
            }
            System.out.println("SENSITIVITY " + key + " " + String.format(java.util.Locale.ROOT, "%.1e", largest));
        }
    }
}
