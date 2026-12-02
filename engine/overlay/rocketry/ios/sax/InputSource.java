// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios.sax;

/** Stands in for the JDK's org.xml.sax type of this name, whose code is not put into the app (see Stage). */
public class InputSource {
    private java.io.InputStream bytes;
    private java.io.Reader characters;
    private String encoding;

    public InputSource() {}
    public InputSource(java.io.InputStream bytes) { this.bytes = bytes; }
    public InputSource(java.io.Reader characters) { this.characters = characters; }

    public java.io.InputStream getByteStream() { return bytes; }
    public java.io.Reader getCharacterStream() { return characters; }
    public String getEncoding() { return encoding; }
    public void setEncoding(String encoding) { this.encoding = encoding; }
}
