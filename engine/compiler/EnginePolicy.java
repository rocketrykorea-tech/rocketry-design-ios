// SPDX-License-Identifier: GPL-3.0-or-later
import org.teavm.extension.ExtensionEnvironment;
import org.teavm.extension.introspect.IntrospectClass;
import org.teavm.extension.introspect.IntrospectMember;
import org.teavm.extension.introspect.IntrospectMethod;
import org.teavm.extension.spi.reflection.ReflectionPolicy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Which engine members stay available to reflection: the counterpart of work/android/portable/r8.pro
 * (ORK reading and writing, the aerodynamic calculators, and the component settings).
 */
public final class EnginePolicy implements ReflectionPolicy {
    private static final String CORE = "info.openrocket.core.";
    private static final String PARTS = CORE + "rocketcomponent.";
    private static final String SAVERS = CORE + "file.openrocket.savers.";
    private static final String BARROWMAN = CORE + "aerodynamics.barrowman.";

    @Override public void initialize(ExtensionEnvironment environment) {}

    @Override public boolean isClassFoundByName(IntrospectClass<?> type) {
        String name = type.name();
        return name.startsWith(SAVERS) || name.startsWith(BARROWMAN);
    }

    @Override public Collection<IntrospectMember> classAccessibleMembers(IntrospectClass<?> type) {
        String name = type.name();
        boolean part = name.startsWith(PARTS);
        boolean bean = part || name.equals(CORE + "simulation.SimulationOptions") || name.startsWith(CORE + "models.wind.");
        boolean construct = part || name.startsWith(BARROWMAN) || name.equals(CORE + "simulation.BasicEventSimulationEngine");
        if (!bean && !construct && !name.startsWith(SAVERS)) return List.of();
        var members = new ArrayList<IntrospectMember>();
        for (IntrospectMethod method : type.declaredMethods()) {
            String m = method.name();
            if (method.isConstructor() ? construct
                    : name.startsWith(SAVERS) ? m.equals("getElements")
                    : bean && (m.startsWith("get") || m.startsWith("is") || m.startsWith("set") || m.equals("loadPreset"))) members.add(method);
        }
        return members;
    }
}
