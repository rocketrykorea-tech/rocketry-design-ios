// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.offline;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;

/**
 * Entry point of the converted engine: sets window.rocketryEngine to a function that takes a
 * command and its arguments, separated by U+0001, and returns JSON (see {@link Commands}).
 */
public final class Bridge {
    @JSFunctor
    interface Call extends JSObject {
        String call(String request);
    }

    private Bridge() {}

    @JSBody(params = "call", script = "globalThis.rocketryEngine = call;")
    private static native void publish(Call call);

    public static void main(String[] args) {
        var commands = new Commands();
        publish(request -> {
            String[] parts = request.split("\u0001", -1);
            return commands.call(parts[0], java.util.Arrays.copyOfRange(parts, 1, parts.length));
        });
    }
}
