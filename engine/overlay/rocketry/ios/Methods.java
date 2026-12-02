// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;

/**
 * Class.getMethod in Java's order: the class itself, then its superclasses, then the interfaces.
 * TeaVM 0.17.0 can return a superclass's static method that the class hides; for the ORK writer
 * this silently left out parts of the rocket. Stage redirects the engine's and app's calls here.
 */
public final class Methods {
    private Methods() {}

    public static Method getMethod(Class<?> type, String name, Class<?>... parameters) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            var found = declared(c, name, parameters);
            if (found != null) return found;
        }
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            var found = inInterfaces(c, name, parameters);
            if (found != null) return found;
        }
        throw new NoSuchMethodException(type.getName() + "." + name);
    }

    private static Method inInterfaces(Class<?> type, String name, Class<?>[] parameters) {
        for (Class<?> c : type.getInterfaces()) {
            var found = declared(c, name, parameters);
            if (found != null && !Modifier.isStatic(found.getModifiers())) return found;
            found = inInterfaces(c, name, parameters);
            if (found != null) return found;
        }
        return null;
    }

    /** Of several with the same parameters (a bridge method), the one with the most specific result. */
    private static Method declared(Class<?> type, String name, Class<?>[] parameters) {
        Method best = null;
        for (Method m : type.getDeclaredMethods()) {
            if (!Modifier.isPublic(m.getModifiers()) || !m.getName().equals(name)
                    || !Arrays.equals(m.getParameterTypes(), parameters == null ? new Class<?>[0] : parameters)) continue;
            if (best == null || best.getReturnType() != m.getReturnType() && best.getReturnType().isAssignableFrom(m.getReturnType())) best = m;
        }
        return best;
    }
}
