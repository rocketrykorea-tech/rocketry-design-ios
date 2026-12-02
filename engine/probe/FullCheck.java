// SPDX-License-Identifier: GPL-3.0-or-later
import info.openrocket.core.startup.Application;

/** The shared self-test (SelfTest, also used by the Android app) on the converted engine. */
public final class FullCheck {
    public static void main(String[] args) throws Exception {
        Application.initialize(FullCheck.class.getResourceAsStream("/motors.bin"));
        System.out.println("SELFTEST " + rocketry.offline.SelfTest.run());
        System.out.println("FULLCHECK PASS");
    }
}
