// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios.sax;

/** Stands in for the JDK's org.xml.sax type of this name, whose code is not put into the app (see Stage). */
public class DefaultHandler {
    public void startDocument() throws SAXException {}
    public void endDocument() throws SAXException {}
    public void startElement(String uri, String local, String name, Attributes attributes) throws SAXException {}
    public void endElement(String uri, String local, String name) throws SAXException {}
    public void characters(char[] text, int start, int length) throws SAXException {}
}
