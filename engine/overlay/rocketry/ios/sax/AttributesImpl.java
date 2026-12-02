// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios.sax;

/** Stands in for the JDK's org.xml.sax type of this name, whose code is not put into the app (see Stage). */
public class AttributesImpl implements Attributes {
    private final java.util.ArrayList<String[]> all = new java.util.ArrayList<>();

    public void addAttribute(String uri, String local, String name, String type, String value) {
        all.add(new String[]{local, name, value});
    }

    @Override public int getLength() { return all.size(); }

    @Override public int getIndex(String name) {
        for (int i = 0; i < all.size(); i++) if (all.get(i)[1].equals(name)) return i;
        return -1;
    }

    @Override public String getLocalName(int index) { return all.get(index)[0]; }

    @Override public String getValue(int index) { return all.get(index)[2]; }
}
