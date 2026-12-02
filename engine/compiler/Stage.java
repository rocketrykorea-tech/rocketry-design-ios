// SPDX-License-Identifier: GPL-3.0-or-later
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Stage OUTPUT.jar ENGINE.jar FOLDER...: one JAR of the classes and data for the conversion. Earlier
 * folders win over later ones and over the engine. JDK classes that TeaVM lacks are replaced by
 * name in every class, so the same JAR can also be tested on the PC.
 */
public final class Stage {
    private static final Map<String, String> REPLACED = Map.of(
            "java/util/UUID", "rocketry/ios/UUID",
            "java/text/Collator", "rocketry/ios/Collator",
            // Only FlightConfiguration uses this queue, as a plain collection: both iterate over a stable state.
            "java/util/concurrent/ConcurrentLinkedQueue", "java/util/concurrent/CopyOnWriteArrayList",
            // TeaVM's ConcurrentHashMap.keySet() returns a plain Set.
            "java/util/concurrent/ConcurrentHashMap$KeySetView", "java/util/Set",
            // TeaVM would take these from the JDK, whose versions are OpenJDK code.
            "org/xml/sax/SAXException", "rocketry/ios/sax/SAXException",
            "org/xml/sax/Attributes", "rocketry/ios/sax/Attributes",
            "org/xml/sax/InputSource", "rocketry/ios/sax/InputSource",
            "org/xml/sax/helpers/AttributesImpl", "rocketry/ios/sax/AttributesImpl",
            "org/xml/sax/helpers/DefaultHandler", "rocketry/ios/sax/DefaultHandler");

    private static final Set<String> seen = new HashSet<>();

    public static void main(String[] args) throws Exception {
        try (var out = new ZipOutputStream(Files.newOutputStream(Path.of(args[0])))) {
            for (int i = 2; i < args.length; i++) {
                Path root = Path.of(args[i]);
                try (var files = Files.walk(root)) {
                    for (Path file : files.filter(Files::isRegularFile).sorted().toList()) {
                        add(out, root.relativize(file).toString().replace('\\', '/'), Files.readAllBytes(file));
                    }
                }
            }
            try (var engine = new ZipFile(args[1])) {
                for (var entries = engine.entries(); entries.hasMoreElements(); ) {
                    var entry = entries.nextElement();
                    String name = entry.getName();
                    if (entry.isDirectory() || !wanted(name)) continue;
                    try (var in = engine.getInputStream(entry)) {
                        add(out, name, in.readAllBytes());
                    }
                }
            }
        }
        System.out.println("PASS stage: " + seen.size() + " files");
    }

    /** Class.forName(name) uses the generated table of class literals; Class.getMethod uses Methods; String.format uses Format. */
    private static final class ForName extends org.objectweb.asm.ClassVisitor {
        ForName(ClassWriter writer) { super(org.objectweb.asm.Opcodes.ASM9, writer); }

        @Override public org.objectweb.asm.MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            return new org.objectweb.asm.MethodVisitor(org.objectweb.asm.Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
                @Override public void visitMethodInsn(int opcode, String owner, String method, String type, boolean isInterface) {
                    boolean lookup = owner.equals("java/lang/Class") && method.equals("forName") && type.equals("(Ljava/lang/String;)Ljava/lang/Class;");
                    if (owner.equals("java/lang/Class") && method.equals("getMethod")) {
                        // The instance becomes the first argument of the static replacement.
                        super.visitMethodInsn(org.objectweb.asm.Opcodes.INVOKESTATIC, "rocketry/ios/Methods", method,
                                type.replace("(", "(Ljava/lang/Class;"), false);
                        return;
                    }
                    if (owner.equals("java/lang/String") && method.equals("format")) owner = "rocketry/ios/Format";
                    super.visitMethodInsn(opcode, lookup ? "rocketry/ios/EngineClasses" : owner, method, type, isInterface);
                }
            };
        }
    }

    private static boolean wanted(String name) {
        if (name.endsWith(".class")) {
            return !name.matches("(META-INF/|module-info|info/openrocket/swing/|ch/qos/logback/|org/teavm/).*");
        }
        return name.matches("l10n/messages[^/]*\\.properties|build\\.properties");
    }

    private static void add(OutputStream out, String name, byte[] bytes) throws IOException {
        if (!seen.add(name)) return;
        if (name.endsWith(".class") && (name.startsWith("info/openrocket/") || name.startsWith("rocketry/"))) {
            var writer = new ClassWriter(0);
            // The replacements themselves may call what they replace.
            boolean own = name.startsWith("rocketry/ios/");
            new ClassReader(bytes).accept(new ClassRemapper(own ? writer : new ForName(writer), new SimpleRemapper(REPLACED)), 0);
            bytes = writer.toByteArray();
        } else if (name.endsWith(".properties")) {
            // One engine translation (German) is ISO-8859-1.
            try {
                StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes));
            } catch (CharacterCodingException e) {
                bytes = new String(bytes, StandardCharsets.ISO_8859_1).getBytes(StandardCharsets.UTF_8);
            }
        }
        var zip = (ZipOutputStream) out;
        var entry = new ZipEntry(name);
        entry.setTime(0);
        zip.putNextEntry(entry);
        zip.write(bytes);
        zip.closeEntry();
    }
}
