// SPDX-License-Identifier: GPL-3.0-or-later
package info.openrocket.core.file.simplesax;

import info.openrocket.core.logging.WarningSet;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import java.io.IOException;

/** OpenRocket's SimpleSAX on rocketry.ios.XmlParser, because TeaVM has no XML parser. */
public class SimpleSAX {
    public static void readXML(InputSource source, ElementHandler initialHandler, WarningSet warnings)
            throws IOException, SAXException {
        rocketry.ios.XmlParser.parse(source, new DelegatorHandler(initialHandler, warnings));
    }
}
