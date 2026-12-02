// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.offline;

import info.openrocket.core.simulation.FlightDataType;
import info.openrocket.core.startup.Application;
import rocketry.figure.RocketFigureData;
import rocketry.geom.PathSink;
import rocketry.geom.Shape;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * What the iOS screens ask of the engine: a command with text arguments, answered in JSON. Holds
 * the open design and its last flight. The screens are in work/ios/web; like the Android ones they
 * contain no calculations.
 */
public final class Commands {
    private static final int SEED = 42, MOTOR_LIMIT = 80;

    private DesignSession session;
    private OfflineFlight.Result flight;
    /** The design or its conditions changed after {@link #flight}. */
    private boolean stale;

    /** Never throws: a failure is answered as {"error": text}. */
    public String call(String command, String... a) {
        try {
            return Json.write(run(command, a));
        } catch (Throwable e) {
            return Json.write(Json.of("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    private Object run(String command, String[] a) throws Exception {
        switch (command) {
            case "start": return start(a[0]);
            case "blank": return adopt(DesignSession.blank(Builder.newName()));
            case "open": return open(a[0], a[1]);
            case "export": return Json.of("ork", encode(flight != null && !stale ? flight.ork() : session.export()));
            case "example": return example(a[0]);
            case "exampleFlight": {
                var result = OfflineFlight.simulate(Builder.example(named(a[0])), SEED, null);
                return Json.of("apogee", result.apogeeMeters(), "landing", result.landingSpeedMetersPerSecond());
            }
            case "simulate": return simulate();
            case "motors": return motors(a);
            case "motor": return motor(a[0]);
            case "finProblem": return Json.of("problem", FinShape.problem(points(a[0])));
            case "select":
                session.select(a[0].isEmpty() ? null : a[0]);
                return answer(false);
            case "build": return answer(session.build(a[0]));
            case "buildMotor": return answer(session.buildMotor(a[0], delay(a[1])));
            case "add": return answer(session.add(a[0]));
            case "delete": return answer(session.delete());
            case "up": return answer(session.moveUp());
            case "down": return answer(session.moveDown());
            case "undo": return answer(session.undo());
            case "redo": return answer(session.redo());
            case "set": return answer(session.set(a[0], a[1]));
            case "condition": return answer(session.setCondition(a[0], a[1]));
            case "setMotor": {
                // The part that is selected stays selected.
                String selected = session.selected() == null ? null : session.selected().getID().toString();
                session.select(a[0]);
                boolean done = session.setMotor(a[1], delay(a[2]));
                session.select(selected);
                return answer(done);
            }
            case "removeMotor": return answer(session.removeMotor());
            case "setFin":
                session.select(a[0]);
                return answer(session.setFin(points(a[1])));
            default: throw new IllegalArgumentException("Unknown command " + command);
        }
    }

    private static String encode(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }

    private static double delay(String text) {
        return text.equals("P") ? info.openrocket.core.motor.Motor.PLUGGED_DELAY : Double.parseDouble(text);
    }

    private static String delayText(double delay) { return Double.isFinite(delay) ? String.valueOf(delay) : "P"; }

    /** "x,y;x,y;…" in mm. */
    private static double[][] points(String text) {
        String[] rows = text.split(";");
        double[][] points = new double[rows.length][];
        for (int i = 0; i < rows.length; i++) {
            String[] xy = rows[i].split(",");
            points[i] = new double[]{Double.parseDouble(xy[0]), Double.parseDouble(xy[1])};
        }
        return points;
    }

    // ---- Start

    private static String label(String key) {
        String text = DesignSession.text(key);
        return text.endsWith(":") ? text.substring(0, text.length() - 1).trim() : text;
    }

    /** {@code tags}: the preferred language tags in order ("ko-KR,en-US"); the first supported one is used. */
    private Object start(String tags) throws Exception {
        Lang.Language language = null;
        for (String tag : tags.split(",")) {
            for (var l : Lang.ALL) {
                if (language == null && l.tag().split("-")[0].equalsIgnoreCase(tag.trim().split("-")[0])) language = l;
            }
        }
        if (language == null) language = Lang.byTag("en");
        Lang.use(language);
        Application.initialize(Commands.class.getResourceAsStream("/motors.bin"));
        var labels = Json.of();
        for (String key : new String[]{"TCMotorSelPan.lbl.Selrocketmotor", "TCMotorSelPan.lbl.Ejectionchargedelay", "TCMotorSelPan.lbl.Search",
                "TCurveMotorCol.MANUFACTURER", "TCurveMotorCol.TOTAL_IMPULSE", "TCurveMotorCol.DIAMETER", "TCMotorSelPan.checkbox.limitdiameter",
                "TCMotorSelPan.lbl.nrOfMotors", "TCMotorSelPan.lbl.Totalimpulse", "TCMotorSelPan.lbl.Avgthrust", "TCMotorSelPan.lbl.Maxthrust",
                "TCMotorSelPan.lbl.Burntime", "TCMotorSelPan.lbl.Launchmass", "TCMotorSelPan.lbl.Emptymass", "TCMotorSelPan.lbl.Motortype",
                "TCMotorSelPan.lbl.Propinfo", "TCMotorSelPan.MotorMountDimensions"}) {
            labels.put(key, label(key));
        }
        var languages = new ArrayList<Object>();
        for (var l : Lang.ALL) languages.add(Json.of("tag", l.tag(), "name", l.name()));
        var examples = new ArrayList<Object>();
        for (var e : Builder.EXAMPLES) examples.add(Json.of("key", e.key(), "name", e.name(), "file", e.file() != null));
        return Json.of("language", language.tag(), "languages", languages, "texts", Lang.extra(language), "labels", labels,
                "examples", examples, "manufacturers", MotorChooser.manufacturers(), "classes", List.of(MotorChooser.CLASSES),
                "diameters", MotorChooser.DIAMETERS, "defaultMotor", Builder.MOTOR, "defaultDelay", delayText(Builder.MOTOR_DELAY));
    }

    // ---- The design

    private Object adopt(DesignSession next) {
        var shown = snapshot(next.snapshot(), next.selected()); // a design that cannot be shown does not replace the current one
        session = next;
        flight = null;
        stale = false;
        return Json.of("done", true, "snapshot", shown);
    }

    /** {@code from}: the language that a kept design was made in, whose own part names are translated; "" for a file. */
    private Object open(String ork, String from) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(ork);
        var next = DesignSession.open(bytes);
        if (!from.isEmpty()) {
            try {
                Builder.translateNames(next.rocket(), Lang.byTag(from));
            } catch (Exception e) {
                next = DesignSession.open(bytes); // the design matters more than its names
            }
        }
        return adopt(next);
    }

    private Object answer(boolean done) {
        if (done) stale = true;
        return Json.of("done", done, "snapshot", snapshot(session.snapshot(), session.selected()));
    }

    private static Builder.Example named(String key) {
        for (var e : Builder.EXAMPLES) if (e.key().equals(key)) return e;
        throw new IllegalArgumentException("No example " + key);
    }

    private static Object example(String key) throws Exception {
        byte[] ork = Builder.example(named(key));
        var shown = DesignSession.open(ork).snapshot();
        return Json.of("ork", encode(ork), "figure", figure(shown.figure()), "rows", rows(shown));
    }

    private static List<Object> rows(DesignSession.Snapshot s) {
        var rows = new ArrayList<Object>();
        for (var r : s.rows()) {
            rows.add(Json.of("id", r.id(), "name", r.name(), "type", r.type(), "depth", r.depth(), "icon", r.icon(), "size", r.size()));
        }
        return rows;
    }

    /** {@code part}: the selected part, which the settings belong to. */
    private static Object snapshot(DesignSession.Snapshot s, info.openrocket.core.rocketcomponent.RocketComponent part) {
        var add = new ArrayList<Object>();
        for (var o : s.add()) {
            add.add(Json.of("key", o.key(), "group", o.group(), "label", o.label(), "enabled", o.enabled(), "icon", o.icon(), "place", o.place()));
        }
        var mounts = new ArrayList<Object>();
        for (var m : s.mounts()) mounts.add(Json.of("id", m.id(), "name", m.name(), "motor", motorState(m.motor())));
        var built = Json.of();
        for (var e : new java.util.TreeMap<>(s.built()).entrySet()) built.put(e.getKey(), e.getValue());
        var fin = s.fin();
        return Json.of("rows", rows(s), "selected", s.selectedId(), "figure", figure(s.figure()), "add", add,
                "canDelete", s.canDelete(), "canMoveUp", s.canMoveUp(), "canMoveDown", s.canMoveDown(),
                "canUndo", s.canUndo(), "canRedo", s.canRedo(),
                "fields", fields(s.fields(), part), "conditions", fields(s.conditions(), null), "fieldError", s.fieldError(),
                "motor", motorState(s.motor()), "mounts", mounts, "built", built,
                "fin", fin == null ? null : Json.of("id", fin.id(), "points", fin.points(), "flat", fin.flat()),
                "motorRoom", s.motorRoom());
    }

    private static Object motorState(DesignSession.MotorState m) {
        return m == null ? null : Json.of("mount", m.mount(), "diameter", m.mountDiameter(), "length", m.mountLength(), "digest", m.digest(),
                "name", m.digest() == null ? null : m.manufacturer() + " " + m.designation(),
                "delay", m.digest() == null ? null : delayText(m.delay()));
    }

    /** Launch conditions that can be negative (ComponentFields.conditionSpecs; the temperature is in °C). */
    private static final java.util.Set<String> SIGNED = java.util.Set.of("LaunchTemperature", "LaunchLatitude", "LaunchLongitude", "LaunchRodAngle");

    /**
     * Every field, whether it also belongs to the basic view, and whether it can be negative: the
     * iPhone's number keyboard has no minus sign. For a part's setting, -1 is checked but not applied.
     */
    private static List<Object> fields(List<ComponentFields.Field> all, info.openrocket.core.rocketcomponent.RocketComponent part) {
        var basic = ComponentFields.basic(all);
        var list = new ArrayList<Object>();
        for (var f : all) {
            list.add(Json.of("key", f.key(), "label", f.label(), "kind", f.kind().name(), "unit", f.unit(), "value", f.value(),
                    "choices", f.choices(), "choice", f.choice(), "basic", basic.contains(f), "signed",
                    f.kind() == ComponentFields.Kind.NUMBER
                            && (part == null ? SIGNED.contains(f.key()) : ComponentFields.set(part, f.key(), "-1", false) == null)));
        }
        return list;
    }

    // ---- The drawing (millimetres, y upwards)

    private static double round(double mm) { return Math.round(mm * 10000) / 10000.0; }

    /** An SVG path in mm with y downwards, as screens draw it. */
    private static String path(Shape shape) {
        var d = new StringBuilder();
        shape.emit(new PathSink() {
            private void point(double x, double y) { d.append(round(x * 1000)).append(' ').append(round(-y * 1000)).append(' '); }

            @Override public void moveTo(double x, double y) { d.append('M'); point(x, y); }

            @Override public void lineTo(double x, double y) { d.append('L'); point(x, y); }

            @Override public void cubicTo(double x1, double y1, double x2, double y2, double x3, double y3) {
                d.append('C');
                point(x1, y1);
                point(x2, y2);
                point(x3, y3);
            }

            @Override public void close() { d.append('Z'); }
        });
        return d.toString().trim();
    }

    private static double[] box(Shape shape) {
        var b = shape.getBounds2D();
        return new double[]{round(b.getMinX() * 1000), round(-b.getMaxY() * 1000), round(b.getWidth() * 1000), round(b.getHeight() * 1000)};
    }

    private static Object picture(RocketFigureData.Picture picture) {
        var outlines = new ArrayList<Object>();
        for (var o : picture.outlines()) {
            double[] dashes = new double[o.dashes() == null ? 0 : o.dashes().length];
            for (int i = 0; i < dashes.length; i++) dashes[i] = o.dashes()[i];
            outlines.add(Json.of("d", path(o.shape()), "box", box(o.shape()), "color", o.defaultColor() ? null : (o.argb() & 0xffffff),
                    "dashes", dashes, "id", o.componentId(), "hit", o.hitOnly(), "ink", o.ink().name()));
        }
        var motors = new ArrayList<Object>();
        for (var m : picture.motors()) motors.add(path(m));
        return Json.of("outlines", outlines, "motors", motors, "box", box(picture.bounds()));
    }

    private static Object figure(RocketFigureData f) {
        var s = f.summary;
        return Json.of("side", picture(f.side), "back", picture(f.back),
                "summary", Json.of("name", s.name(), "length", s.lengthMeters(), "diameter", s.maxDiameterMeters(),
                        "mass", s.massWithMotorsKg(), "cgX", s.cgX(), "cgY", s.cgY(), "cpX", s.cpX(), "cpY", s.cpY(),
                        "calibers", s.stabilityCalibers(), "percent", s.stabilityPercent(), "mach", s.mach(),
                        "warnings", s.warnings(), "motors", s.motors()));
    }

    // ---- Flight

    private Object simulate() throws Exception {
        var result = OfflineFlight.simulate(session.export(), SEED, null);
        flight = result;
        stale = false;
        var series = new ArrayList<Object>();
        for (var type : List.of(FlightDataType.TYPE_ALTITUDE, FlightDataType.TYPE_VELOCITY_Z, FlightDataType.TYPE_ACCELERATION_Z,
                FlightDataType.TYPE_THRUST_FORCE, FlightDataType.TYPE_DRAG_FORCE, FlightDataType.TYPE_STABILITY)) {
            var s = result.series(type.getName());
            series.add(s == null ? null : Json.of("name", s.name(), "unit", s.unit(), "values", s.values()));
        }
        var stats = new ArrayList<Object>();
        for (var s : result.stats()) stats.add(Json.of("value", s.value(), "unit", s.unit()));
        var events = new ArrayList<Object>();
        for (var e : result.events()) events.add(Json.of("label", e.label(), "time", e.time(), "ejection", e.ejection()));
        return Json.of("time", result.time(), "series", series, "stats", stats, "events", events, "warnings", result.warnings());
    }

    // ---- Motors

    private static Map<String, Object> row(MotorChooser.Row r) {
        return Json.of("digest", r.digest(), "name", r.digest().equals(Builder.MOTOR) ? "Estes A3-4T" : r.manufacturer() + " " + r.designation(),
                "manufacturer", r.manufacturer(), "diameter", r.diameter(), "length", r.length(), "impulse", r.totalImpulse(), "class", r.impulseClass());
    }

    /** Manufacturer, class, diameter index, mount diameter (empty: any), search. */
    private static Object motors(String[] a) {
        var found = MotorChooser.list(new MotorChooser.Filter(a[0].isEmpty() ? null : a[0], a[1].isEmpty() ? null : a[1],
                Integer.parseInt(a[2]), a[3].isEmpty() ? null : Double.valueOf(a[3]), a[4]));
        var rows = new ArrayList<Object>();
        for (int i = 0; i < Math.min(MOTOR_LIMIT, found.size()); i++) rows.add(row(found.get(i)));
        return Json.of("count", found.size(), "limit", MOTOR_LIMIT, "rows", rows);
    }

    private static Object motor(String digest) {
        var d = MotorChooser.detail(digest);
        if (d == null) throw new IllegalArgumentException("Unknown motor " + digest);
        var delays = new ArrayList<Double>(d.delays());
        if (delays.isEmpty()) delays.add(info.openrocket.core.motor.Motor.PLUGGED_DELAY);
        var choices = new ArrayList<Object>();
        for (double delay : delays) {
            choices.add(Json.of("value", delayText(delay), "label", MotorChooser.delay(delay) + (Double.isFinite(delay) ? " s" : ""),
                    "name", d.row().manufacturer() + " " + RocketFigureData.motorName(MotorChooser.motor(digest), delay)));
        }
        var row = row(d.row());
        row.put("delays", choices);
        row.put("average", d.averageThrust());
        row.put("max", d.maxThrust());
        row.put("burn", d.burnTime());
        row.put("launchMass", d.launchMass());
        row.put("emptyMass", d.burnoutMass());
        row.put("type", d.type());
        row.put("propellant", d.propellant());
        row.put("time", d.time());
        row.put("thrust", d.thrust());
        return row;
    }
}
