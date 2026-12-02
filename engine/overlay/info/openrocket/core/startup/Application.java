// SPDX-License-Identifier: GPL-3.0-or-later
package info.openrocket.core.startup;

import info.openrocket.core.database.ComponentPresetDao;
import info.openrocket.core.database.ComponentPresetDatabase;
import info.openrocket.core.database.motor.ThrustCurveMotorSetDatabase;
import info.openrocket.core.formatting.RocketDescriptor;
import info.openrocket.core.l10n.ExceptionSuppressingTranslator;
import info.openrocket.core.l10n.Translator;
import info.openrocket.core.preferences.ApplicationPreferences;
import info.openrocket.core.rocketcomponent.FlightConfigurationId;
import info.openrocket.core.rocketcomponent.Rocket;
import java.io.IOException;
import java.io.InputStream;

/**
 * Service registry of the iOS build. Same as work/android/portable/Application.java, except that the
 * motors come from rocketry.ios.MotorData (TeaVM has no Java serialization), short text keys do not need stack traces, and the preferences are
 * kept in memory.
 */
public final class Application {
    private static final RocketDescriptor descriptor = new RocketDescriptor() {
        public String format(Rocket rocket, FlightConfigurationId id) {
            return rocket.getFlightConfiguration(id).getName();
        }

        public String format(String name, Rocket rocket, FlightConfigurationId id) {
            return name;
        }
    };
    private static ApplicationPreferences preferences;
    private static Translator translator;
    private static ThrustCurveMotorSetDatabase motors;
    private static ComponentPresetDao presets;
    private static ExceptionHandler exceptionHandler;

    private Application() {}

    public static void initialize(InputStream bundledMotors) throws IOException {
        if (motors != null) throw new IllegalStateException("Already initialized");
        var database = new ThrustCurveMotorSetDatabase();
        for (var motor : rocketry.ios.MotorData.read(bundledMotors)) database.addMotor(motor);
        preferences = new rocketry.ios.MemoryPreferences();
        translator = rocketry.offline.Lang.translator();
        presets = new ComponentPresetDatabase();
        motors = database;
    }

    public static boolean useSafetyChecks() { return false; }

    public static Translator getTranslator() {
        return new ExceptionSuppressingTranslator(new rocketry.ios.OwnerTranslator(translator));
    }

    public static RocketDescriptor getRocketDescriptor() { return descriptor; }
    public static ApplicationPreferences getPreferences() { return preferences; }
    public static ExceptionHandler getExceptionHandler() { return exceptionHandler; }
    public static void setExceptionHandler(ExceptionHandler handler) { exceptionHandler = handler; }
    public static info.openrocket.core.database.motor.MotorDatabase getMotorSetDatabase() { return motors; }
    public static ThrustCurveMotorSetDatabase getThrustCurveMotorSetDatabase() { return motors; }
    public static ComponentPresetDao getComponentPresetDao() { return presets; }
}
