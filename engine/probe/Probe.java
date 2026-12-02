// SPDX-License-Identifier: GPL-3.0-or-later
import info.openrocket.core.startup.Application;
import rocketry.offline.Builder;
import rocketry.offline.DesignSession;
import rocketry.offline.OfflineFlight;

/** The smallest end-to-end check, run on the PC (JVM) and after conversion (browser). */
public final class Probe {
    public static void main(String[] args) throws Exception {
        long start = System.currentTimeMillis();
        Application.initialize(Probe.class.getResourceAsStream("/motors.bin"));
        long ready = System.currentTimeMillis();
        var session = DesignSession.blank("Probe");
        System.out.println("BLANK " + new String(session.export(), java.nio.charset.StandardCharsets.UTF_8).replaceAll("\\s+", " "));
        System.out.println("ROWS " + session.snapshot().rows());
        System.out.println("COMPAT " + new info.openrocket.core.rocketcomponent.AxialStage().isCompatible(info.openrocket.core.rocketcomponent.BodyTube.class)
                + " " + info.openrocket.core.rocketcomponent.BodyComponent.class.isAssignableFrom(info.openrocket.core.rocketcomponent.BodyTube.class));
        System.out.println("BUILD " + session.build("Bodytube"));
        System.out.println("BUILD " + session.build("Trapezoidal"));
        System.out.println("BUILD " + session.buildMotor(Builder.MOTOR, Builder.MOTOR_DELAY));
        System.out.println("BUILD " + session.build("Parachute"));
        byte[] ork = session.export();
        long built = System.currentTimeMillis();
        var xml = new String(ork, java.nio.charset.StandardCharsets.UTF_8);
        int mount = xml.indexOf("<motormount>");
        System.out.println("ORK " + ork.length + " " + (mount < 0 ? "no motormount" : xml.substring(mount, xml.indexOf("</motormount>", mount)).replaceAll("\\s+", " ")));
        System.out.println("REOPENED " + DesignSession.open(ork).snapshot().mounts());
        for (var row : session.snapshot().mounts()) System.out.println("SESSION " + row);
        System.out.println("DB " + Application.getThrustCurveMotorSetDatabase().getMotorSets().size());
        var flight = OfflineFlight.simulate(ork, 42, null);
        long done = System.currentTimeMillis();
        System.out.println("RESULT apogee=" + flight.apogeeMeters() + " landing=" + flight.landingSpeedMetersPerSecond()
                + " cal=" + session.snapshot().figure().summary.stabilityCalibers());
        System.out.println("TIMES start=" + (ready - start) + " build=" + (built - ready) + " flight=" + (done - built));
        System.out.println("PROBE DONE");
    }
}
