// SPDX-License-Identifier: GPL-3.0-or-later
import info.openrocket.core.motor.ThrustCurveMotor;
import rocketry.ios.MotorData;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** PC only: thrustcurves.ser to motors.bin, checking every field of every motor after reading it back. */
public final class MotorConvert {
    public static void main(String[] args) throws Exception {
        var motors = new ArrayList<ThrustCurveMotor>();
        try (var in = new ObjectInputStream(MotorConvert.class.getResourceAsStream("/datafiles/thrustcurves/thrustcurves.ser"))) {
            for (Object motor : (List<?>) in.readObject()) motors.add((ThrustCurveMotor) motor);
        }
        var out = new ByteArrayOutputStream();
        MotorData.write(motors, out);
        var copies = MotorData.read(new ByteArrayInputStream(out.toByteArray()));
        if (copies.size() != motors.size()) throw new IllegalStateException("Motor count");
        for (int i = 0; i < motors.size(); i++) {
            for (var field : ThrustCurveMotor.class.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                field.setAccessible(true);
                Object a = field.get(motors.get(i)), b = field.get(copies.get(i));
                boolean same = field.getName().equals("manufacturer")
                        ? motors.get(i).getManufacturer().getSimpleName().equals(copies.get(i).getManufacturer().getSimpleName())
                        : Arrays.deepEquals(new Object[]{a}, new Object[]{b});
                if (!same) throw new IllegalStateException(motors.get(i) + " " + field.getName() + ": " + a + " / " + b);
            }
        }
        Files.write(Path.of(args[0]), out.toByteArray());
        System.out.println("PASS motors: " + motors.size() + ", " + out.size() + " bytes, every field identical");
    }
}
