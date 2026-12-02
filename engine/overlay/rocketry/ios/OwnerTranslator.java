// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import info.openrocket.core.l10n.Translator;

import java.util.List;
import java.util.MissingResourceException;

/**
 * ClassBasedTranslator without stack traces, which JavaScript does not have: the short keys of the
 * classes that use them ("empty" for "MotorConfiguration.empty") are looked up by name. None of
 * these short keys exists on its own. The optimization classes also use short keys, but the app
 * does not contain them.
 */
public final class OwnerTranslator implements Translator {
    private static final List<String> OWNERS = List.of("MotorConfiguration", "RK4SimulationStepper", "GeodeticComputationStrategy");

    private final Translator texts;

    public OwnerTranslator(Translator texts) { this.texts = texts; }

    private String full(String key) {
        if (texts.checkIfKeyExists(key)) return key;
        for (String owner : OWNERS) if (texts.checkIfKeyExists(owner + "." + key)) return owner + "." + key;
        return null;
    }

    @Override public String get(String key) {
        String full = full(key);
        if (full == null) throw new MissingResourceException("No text for " + key, "messages", key);
        return texts.get(full);
    }

    @Override public String get(String base, String text) { return texts.get(base, text); }

    @Override public String getBaseText(String base, String translation) { return texts.getBaseText(base, translation); }

    @Override public boolean checkIfKeyExists(String key) { return full(key) != null; }
}
