// SPDX-License-Identifier: GPL-3.0-or-later
package rocketry.ios;

import info.openrocket.core.file.wavefrontobj.export.OBJExportOptions;
import info.openrocket.core.material.Material;
import info.openrocket.core.preferences.ApplicationPreferences;
import info.openrocket.core.preset.ComponentPreset;
import info.openrocket.core.rocketcomponent.Rocket;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Engine preferences in memory: always the engine's defaults, as in the Android app. */
public final class MemoryPreferences extends ApplicationPreferences {
    private final Map<String, String> values = new HashMap<>();

    @Override public boolean getBoolean(String key, boolean def) {
        String v = values.get(key);
        return v == null ? def : Boolean.parseBoolean(v);
    }

    @Override public void putBoolean(String key, boolean value) { values.put(key, String.valueOf(value)); }

    @Override public int getInt(String key, int def) {
        String v = values.get(key);
        try { return v == null ? def : Integer.parseInt(v); } catch (NumberFormatException e) { return def; }
    }

    @Override public void putInt(String key, int value) { values.put(key, String.valueOf(value)); }

    @Override public double getDouble(String key, double def) {
        String v = values.get(key);
        try { return v == null ? def : Double.parseDouble(v); } catch (NumberFormatException e) { return def; }
    }

    @Override public void putDouble(String key, double value) { values.put(key, String.valueOf(value)); }

    @Override public String getString(String key, String def) { return values.getOrDefault(key, def); }

    @Override public void putString(String key, String value) { put(key, value); }

    @Override public String getString(String directory, String key, String def) {
        return values.getOrDefault(directory + "/" + key, def);
    }

    @Override public void putString(String directory, String key, String value) { put(directory + "/" + key, value); }

    private void put(String key, String value) {
        if (value == null) values.remove(key); else values.put(key, value);
    }

    // OBJ export is a desktop feature; a document only keeps its options.
    @Override public void saveOBJExportOptions(OBJExportOptions options) {}
    @Override public OBJExportOptions loadOBJExportOptions(Rocket rocket) { return new OBJExportOptions(rocket); }

    @Override public java.util.prefs.Preferences getNode(String nodeName) { throw new UnsupportedOperationException(); }
    @Override public java.util.prefs.Preferences getPreferences() { throw new UnsupportedOperationException(); }

    @Override public void addUserMaterial(Material m) {}
    @Override public Set<Material> getUserMaterials() { return new HashSet<>(); }
    @Override public void removeUserMaterial(Material m) {}
    @Override public void setComponentFavorite(ComponentPreset preset, ComponentPreset.Type type, boolean favorite) {}
    @Override public Set<String> getComponentFavorites(ComponentPreset.Type type) { return new HashSet<>(); }
}
