// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import info.openrocket.core.motor.Manufacturer;
import info.openrocket.core.motor.Motor;
import info.openrocket.core.motor.ThrustCurveMotor;
import info.openrocket.core.util.Coordinate;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The bundled motors in a plain binary format, because TeaVM cannot read Java's serialized objects.
 * Written on the PC by MotorConvert, which also checks that nothing is lost. Doubles keep all bits.
 */
public final class MotorData {
    private static final int MAGIC = 0x524d4f31; // "RMO1"

    private MotorData() {}

    public static void write(List<ThrustCurveMotor> motors, OutputStream stream) throws IOException {
        var out = new DataOutputStream(stream);
        out.writeInt(MAGIC);
        out.writeInt(motors.size());
        for (var m : motors) {
            out.writeUTF(m.getDigest());
            out.writeUTF(m.getManufacturer().getSimpleName());
            out.writeUTF(m.getCode());
            out.writeUTF(m.getCommonName());
            out.writeUTF(m.getDesignation());
            out.writeUTF(m.getDescription());
            out.writeUTF(m.getMotorType().name());
            out.writeUTF(m.getCaseInfo() == null ? "\0" : m.getCaseInfo());
            out.writeUTF(m.getPropellantInfo() == null ? "\0" : m.getPropellantInfo());
            out.writeBoolean(m.isAvailable());
            out.writeDouble(m.getDiameter());
            out.writeDouble(m.getLength());
            out.writeDouble(m.getInitialMass());
            doubles(out, m.getStandardDelays());
            doubles(out, m.getTimePoints());
            doubles(out, m.getThrustPoints());
            for (Coordinate c : m.getCGPoints()) {
                out.writeDouble(c.x);
                out.writeDouble(c.y);
                out.writeDouble(c.z);
                out.writeDouble(c.weight);
            }
        }
        out.flush();
    }

    private static void doubles(DataOutputStream out, double[] values) throws IOException {
        out.writeInt(values.length);
        for (double v : values) out.writeDouble(v);
    }

    public static List<ThrustCurveMotor> read(InputStream stream) throws IOException {
        if (stream == null) throw new IOException("The motor data is missing");
        var in = new DataInputStream(new java.io.ByteArrayInputStream(stream.readAllBytes()));
        if (in.readInt() != MAGIC) throw new IOException("Unexpected motor data");
        int count = in.readInt();
        var motors = new ArrayList<ThrustCurveMotor>(count);
        for (int i = 0; i < count; i++) {
            var b = new ThrustCurveMotor.Builder();
            b.setDigest(in.readUTF());
            b.setManufacturer(Manufacturer.getManufacturer(in.readUTF()));
            b.setCode(in.readUTF());
            b.setCommonName(in.readUTF());
            b.setDesignation(in.readUTF());
            b.setDescription(in.readUTF());
            b.setMotorType(Motor.Type.valueOf(in.readUTF()));
            b.setCaseInfo(nullable(in.readUTF()));
            b.setPropellantInfo(nullable(in.readUTF()));
            b.setAvailability(in.readBoolean());
            b.setDiameter(in.readDouble());
            b.setLength(in.readDouble());
            b.setInitialMass(in.readDouble());
            b.setStandardDelays(doubles(in));
            double[] time = doubles(in);
            b.setTimePoints(time);
            b.setThrustPoints(doubles(in));
            var cg = new Coordinate[time.length];
            for (int c = 0; c < cg.length; c++) {
                cg[c] = new Coordinate(in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble());
            }
            b.setCGPoints(cg);
            motors.add(b.build());
        }
        return motors;
    }

    private static String nullable(String text) { return text.equals("\0") ? null : text; }

    private static double[] doubles(DataInputStream in) throws IOException {
        double[] values = new double[in.readInt()];
        for (int i = 0; i < values.length; i++) values[i] = in.readDouble();
        return values;
    }
}
