// SPDX-License-Identifier: GPL-3.0-or-later
package org.slf4j;

/** The iOS build keeps no log; this also leaves out the provider lookup, which needs class loading. */
public final class LoggerFactory {
    private LoggerFactory() {}

    public static Logger getLogger(String name) { return org.slf4j.helpers.NOPLogger.NOP_LOGGER; }

    public static Logger getLogger(Class<?> type) { return org.slf4j.helpers.NOPLogger.NOP_LOGGER; }
}
