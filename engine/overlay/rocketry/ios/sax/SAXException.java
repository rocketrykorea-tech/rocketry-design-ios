// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios.sax;

/** Stands in for the JDK's org.xml.sax type of this name, whose code is not put into the app (see Stage). */
public class SAXException extends Exception {
    public SAXException() {}
    public SAXException(String message) { super(message); }
    public SAXException(Exception cause) { super(cause); }
    public SAXException(String message, Exception cause) { super(message, cause); }
}
