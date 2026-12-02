// SPDX-License-Identifier: GPL-3.0-or-later
import info.openrocket.core.document.*;
import info.openrocket.core.file.GeneralRocketLoader;
import info.openrocket.core.file.openrocket.OpenRocketSaver;
import info.openrocket.core.logging.*;
import info.openrocket.core.rocketcomponent.*;
import info.openrocket.core.startup.Application;
import java.io.*;

/** Step-by-step save and load, for finding conversion problems. */
public final class Steps {
    static String tree(RocketComponent c) {
        var text = new StringBuilder(c.getClass().getSimpleName() + "(" + c.getChildCount() + "/" + c.getChildren().size());
        for (var child : c.getChildren()) text.append(" ").append(tree(child));
        return text.append(")").toString();
    }

    public static void main(String[] args) throws Exception {
        Application.initialize(Steps.class.getResourceAsStream("/motors.bin"));
        var document = OpenRocketDocumentFactory.createNewRocket();
        var rocket = document.getRocket();
        System.out.println("1 new " + tree(rocket));
        rocket.getStage(0).addChild(new NoseCone());
        System.out.println("2 nose " + tree(rocket));
        var out = new ByteArrayOutputStream();
        var warnings = new WarningSet();
        var errors = new ErrorSet();
        new OpenRocketSaver().save(out, document, new StorageOptions(), warnings, errors);
        String xml = out.toString(java.nio.charset.StandardCharsets.UTF_8);
        System.out.println("3 saved " + out.size() + " sub=" + xml.contains("<subcomponents>") + " nose=" + xml.contains("<nosecone>") + " w=" + warnings + " e=" + errors);
        System.out.println("3b " + xml.replaceAll("\\s+", " "));
        var loader = new GeneralRocketLoader(new File("design.ork"));
        var loaded = loader.load(new ByteArrayInputStream(out.toByteArray()), "design.ork");
        System.out.println("4 loaded " + tree(loaded.getRocket()) + " w=" + loader.getWarnings());
        var copy = (Rocket) loaded.getRocket().copyWithOriginalID();
        System.out.println("5 copied " + tree(copy));
    }
}
