// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios.sax;

/** Stands in for the JDK's org.xml.sax type of this name, whose code is not put into the app (see Stage). */
public interface Attributes {
    int getLength();
    int getIndex(String name);
    String getLocalName(int index);
    String getValue(int index);
}
