// SPDX-License-Identifier: GPL-3.0-or-later
package org.slf4j;

/** Log markers without the provider lookup; see LoggerFactory. */
public final class MarkerFactory {
    private static final IMarkerFactory MARKERS = new org.slf4j.helpers.BasicMarkerFactory();

    private MarkerFactory() {}

    public static Marker getMarker(String name) { return MARKERS.getMarker(name); }

    public static Marker getDetachedMarker(String name) { return MARKERS.getDetachedMarker(name); }

    public static IMarkerFactory getIMarkerFactory() { return MARKERS; }
}
