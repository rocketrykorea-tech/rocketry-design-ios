// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import java.util.Comparator;
import java.util.Locale;

/**
 * The parts of java.text.Collator that the engine uses to order motors. At primary strength it
 * follows the JDK's rules for ASCII: spaces and hyphens are ignored, then punctuation, digits and
 * letters, without case. EngineCheck compares it with the JDK for every motor name.
 */
public class Collator implements Comparator<Object>, Cloneable {
    public static final int PRIMARY = 0, SECONDARY = 1, TERTIARY = 2, IDENTICAL = 3;
    public static final int NO_DECOMPOSITION = 0, CANONICAL_DECOMPOSITION = 1, FULL_DECOMPOSITION = 2;
    /** The JDK's primary order of the ASCII characters that are not ignored. */
    private static final String ORDER = "_,;:!?/.`^'\"()[]{}@$*\\&#%+<=>|~0123456789abcdefghijklmnopqrstuvwxyz";

    private int strength = TERTIARY;

    public static Collator getInstance() { return new Collator(); }

    public static Collator getInstance(Locale locale) { return new Collator(); }

    public void setStrength(int strength) { this.strength = strength; }

    public void setDecomposition(int decomposition) {}

    private static int rank(char c) {
        if (c <= ' ' || c == '-' || c == 127) return -1;
        int i = ORDER.indexOf(Character.toLowerCase(c));
        return i >= 0 ? i : 1000 + c;
    }

    public int compare(String a, String b) {
        int i = 0, j = 0;
        while (true) {
            while (i < a.length() && rank(a.charAt(i)) < 0) i++;
            while (j < b.length() && rank(b.charAt(j)) < 0) j++;
            if (i == a.length() || j == b.length()) break;
            int d = rank(a.charAt(i++)) - rank(b.charAt(j++));
            if (d != 0) return d < 0 ? -1 : 1;
        }
        if (i < a.length()) return 1;
        if (j < b.length()) return -1;
        if (strength == PRIMARY) return 0;
        // Lower case first, as in the JDK; only used to order names for display.
        return Integer.signum(-a.compareTo(b));
    }

    @Override public int compare(Object a, Object b) { return compare((String) a, (String) b); }

    public boolean equals(String a, String b) { return compare(a, b) == 0; }
}
