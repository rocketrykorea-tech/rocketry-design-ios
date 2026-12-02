// SPDX-License-Identifier: GPL-3.0-or-later
import org.teavm.extension.ExtensionEnvironment;
import org.teavm.extension.spi.resources.ResourcesPolicy;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.zip.ZipFile;

/** Data files that the converted engine contains: motors, texts and examples (all from the staged JAR). */
public final class EngineResources implements ResourcesPolicy {
    private final ArrayList<String> names = new ArrayList<>();

    @Override public void initialize(ExtensionEnvironment environment) {
        String staged = System.getProperty("rocketry.staged");
        if (staged == null || !Files.exists(Path.of(staged))) throw new IllegalStateException("No staged JAR");
        try (var zip = new ZipFile(staged)) {
            zip.stream().map(java.util.zip.ZipEntry::getName).filter(name -> !name.endsWith(".class"))
                    .filter(name -> name.matches("motors\\.bin|build\\.properties|l10n/texts\\.tsv|datafiles/.+\\.ork"
                            + "|l10n/messages(_ko|_en|_ja|_zh|_zh_CN|_es|_fr|_de)?\\.properties"))
                    .forEach(names::add);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override public String[] supplyResources(Collection<? extends String> loaders) {
        return names.toArray(new String[0]);
    }
}
