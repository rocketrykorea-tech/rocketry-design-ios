// SPDX-License-Identifier: GPL-3.0-or-later
import info.openrocket.core.motor.ThrustCurveMotor;
import rocketry.ios.Format;
import rocketry.ios.MotorData;

import java.util.Locale;
import java.util.TreeSet;

/** PC only: the replacements for classes that TeaVM lacks, compared with the JDK's own. */
public final class EngineCheck {
    public static void main(String[] args) throws Exception {
        var names = new TreeSet<String>();
        for (ThrustCurveMotor m : MotorData.read(EngineCheck.class.getResourceAsStream("/motors.bin"))) {
            names.add(m.getDesignation());
            names.add(m.getManufacturer().getDisplayName());
            // DesignationComparator also compares parts of a designation.
            for (String part : m.getDesignation().split("(?<=[A-Za-z])(?=[0-9])|(?<=[0-9])(?=[A-Za-z-])")) names.add(part);
        }
        var jdk = java.text.Collator.getInstance(Locale.US);
        jdk.setStrength(java.text.Collator.PRIMARY);
        var own = rocketry.ios.Collator.getInstance(Locale.US);
        own.setStrength(rocketry.ios.Collator.PRIMARY);
        var all = names.toArray(new String[0]);
        long pairs = 0;
        for (String a : all) for (String b : all) {
            pairs++;
            if (jdk.compare(a, b) != own.compare(a, b)) {
                throw new IllegalStateException("Collator: \"" + a + "\" / \"" + b + "\" " + jdk.compare(a, b) + " " + own.compare(a, b));
            }
        }
        int formats = 0;
        var random = new java.util.Random(1);
        for (String format : new String[]{"%.3e", "%.0e", "%e", "%E", "%g", "%.4g", "%6.4g", "%-12.3e|", "%12.5e",
                "%f", "%.0f", "%.1f", "%.2f", "%3.2f", "%.4f", "%.8f", "%.12f", "%-10.3f|"}) {
            for (int i = 0; i < 20000 + Compare.NUMBERS.length; i++) {
                double v = i < Compare.NUMBERS.length ? Compare.NUMBERS[i]
                        : (random.nextDouble() - 0.5) * Math.pow(10, random.nextInt(40) - 20);
                formats++;
                String expected = String.format(Locale.ROOT, format, v), actual = Format.format(Locale.ROOT, format, v);
                if (!expected.equals(actual)) throw new IllegalStateException(format + " of " + v + ": " + expected + " / " + actual);
            }
        }
        for (int i = 0; i < 20000; i++) {
            long most = random.nextLong(), least = random.nextLong();
            var expected = new java.util.UUID(most, least);
            var actual = new rocketry.ios.UUID(most, least);
            var next = new java.util.UUID(least, most);
            if (!expected.toString().equals(actual.toString()) || expected.hashCode() != actual.hashCode()
                    || !rocketry.ios.UUID.fromString(expected.toString()).equals(actual)
                    || expected.compareTo(next) != actual.compareTo(new rocketry.ios.UUID(least, most))) {
                throw new IllegalStateException("UUID " + expected + " / " + actual);
            }
        }
        var made = rocketry.ios.UUID.randomUUID();
        if (java.util.UUID.fromString(made.toString()).version() != 4 || java.util.UUID.fromString(made.toString()).variant() != 2) {
            throw new IllegalStateException("Random UUID " + made);
        }
        int texts = 0;
        for (String name : new String[]{"", "_ko", "_ja", "_zh_CN", "_es", "_fr", "_de"}) {
            byte[] bytes;
            try (var in = EngineCheck.class.getResourceAsStream("/l10n/messages" + name + ".properties")) { bytes = in.readAllBytes(); }
            String text = new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
            var expected = new java.util.Properties();
            expected.load(new java.io.StringReader(text));
            var actual = new java.util.HashMap<String, String>();
            rocketry.ios.Bundle.parse(text, actual);
            if (!expected.equals(actual)) throw new IllegalStateException("Texts" + name + ": " + expected.size() + " / " + actual.size());
            texts += actual.size();
        }
        System.out.println("PASS texts: " + texts + " in 7 languages");
        System.out.println("PASS replacements: " + pairs + " name pairs, " + formats + " numbers, 20000 ids");
    }
}
