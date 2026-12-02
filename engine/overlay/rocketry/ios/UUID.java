// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

/** java.util.UUID for the engine; TeaVM's own lacks its constructor, its bits and its order. */
public final class UUID implements java.io.Serializable, Comparable<UUID> {
    private static final java.util.Random RANDOM = new java.util.Random();

    private final long most, least;

    public UUID(long most, long least) {
        this.most = most;
        this.least = least;
    }

    public static UUID randomUUID() {
        return new UUID(RANDOM.nextLong() & 0xffffffffffff0fffL | 0x4000L,
                RANDOM.nextLong() & 0x3fffffffffffffffL | 0x8000000000000000L);
    }

    public static UUID fromString(String text) {
        String[] parts = text.split("-", -1);
        if (parts.length != 5) throw new IllegalArgumentException("Invalid UUID string: " + text);
        long[] n = new long[5];
        for (int i = 0; i < 5; i++) n[i] = Long.parseLong(parts[i], 16);
        return new UUID((n[0] & 0xffffffffL) << 32 | (n[1] & 0xffff) << 16 | n[2] & 0xffff,
                (n[3] & 0xffff) << 48 | n[4] & 0xffffffffffffL);
    }

    public long getMostSignificantBits() { return most; }

    public long getLeastSignificantBits() { return least; }

    private static String hex(long value, int digits) {
        String text = Long.toHexString(value & (1L << 4 * digits) - 1);
        return "0".repeat(digits - text.length()) + text;
    }

    @Override public String toString() {
        return hex(most >>> 32, 8) + "-" + hex(most >>> 16, 4) + "-" + hex(most, 4) + "-" + hex(least >>> 48, 4) + "-" + hex(least, 12);
    }

    @Override public int hashCode() {
        long bits = most ^ least;
        return (int) (bits >> 32) ^ (int) bits;
    }

    @Override public boolean equals(Object other) {
        return other instanceof UUID id && id.most == most && id.least == least;
    }

    @Override public int compareTo(UUID other) {
        return most != other.most ? Long.compare(most, other.most) : Long.compare(least, other.least);
    }
}
