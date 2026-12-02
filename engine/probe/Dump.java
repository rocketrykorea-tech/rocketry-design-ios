// SPDX-License-Identifier: GPL-3.0-or-later
import rocketry.offline.Commands;

/** Prints whole answers, for finding what Compare reports as different. */
public final class Dump {
    private static void print(String name, String text) {
        text = text.replaceAll("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}", "ID");
        for (String line : text.replace("},{", "},\n{").replace(",\"", ",\n\"").split("\n")) System.out.println("DUMP " + name + " " + line);
    }

    public static void main(String[] args) {
        var commands = new Commands();
        print("start", commands.call("start", "ko-KR"));
        print("blank", commands.call("blank"));
        String ork = commands.call("export");
        print("ork", new String(java.util.Base64.getDecoder().decode(ork.substring(8, ork.length() - 2)), java.nio.charset.StandardCharsets.UTF_8));
        System.out.println("DUMP DONE");
    }
}
