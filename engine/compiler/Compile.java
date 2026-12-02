// SPDX-License-Identifier: GPL-3.0-or-later
import org.teavm.tooling.ConsoleTeaVMToolLog;
import org.teavm.tooling.TeaVMTargetType;
import org.teavm.tooling.TeaVMTool;
import org.teavm.tooling.TeaVMProblemRenderer;
import org.teavm.vm.TeaVMOptimizationLevel;

import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;

/** Compile MAIN_CLASS OUTPUT_DIR OUTPUT_FILE CLASSPATH [debug] */
public final class Compile {
    public static void main(String[] args) throws Exception {
        var urls = new ArrayList<URL>();
        for (String path : args[3].split(File.pathSeparator)) urls.add(new File(path).toURI().toURL());
        var tool = new TeaVMTool();
        tool.setClassLoader(new URLClassLoader(urls.toArray(new URL[0]), Compile.class.getClassLoader()));
        tool.setMainClass(args[0]);
        tool.setTargetDirectory(new File(args[1]));
        tool.setTargetFileName(args[2]);
        tool.setTargetType(TeaVMTargetType.JAVASCRIPT);
        boolean debug = args.length > 4;
        tool.setObfuscated(!debug);
        tool.setOptimizationLevel(debug ? TeaVMOptimizationLevel.SIMPLE : TeaVMOptimizationLevel.ADVANCED);
        // Java's exact behaviour for null, array bounds and casts: the engine relies on these exceptions.
        tool.setStrict(true);
        var log = new ConsoleTeaVMToolLog(false);
        tool.setLog(log);
        tool.generate();
        TeaVMProblemRenderer.describeProblems(tool.getDependencyInfo().getCallGraph(), tool.getProblemProvider(), log);
        if (!tool.getProblemProvider().getSevereProblems().isEmpty()) {
            System.err.println("FAILED: " + tool.getProblemProvider().getSevereProblems().size() + " problems");
            System.exit(1);
        }
        // Where each class came from, to check the license notices (see Build-Engine-iOS.ps1).
        var origins = new java.util.TreeSet<String>();
        for (String name : tool.getClasses()) {
            String path = name.replace('.', '/') + ".class";
            String own = name.startsWith("java.") ? "org/teavm/classlib/" + path.substring(0, path.lastIndexOf('/') + 1) + "T" + path.substring(path.lastIndexOf('/') + 1) : path;
            URL url = tool.getClassLoader().getResource(own);
            if (url == null) url = tool.getClassLoader().getResource(path);
            String from = url == null ? "generated" : url.getProtocol().equals("jrt") ? "JDK"
                    : url.toString().replaceAll(".*/([^/]+)\\.jar!.*", "$1");
            origins.add(from + "\t" + name);
        }
        java.nio.file.Files.write(new File(args[1], args[2] + ".classes.txt").toPath(), origins);
        // Every source needs its notice in work/ios/licenses or work/android/licenses first.
        for (String origin : origins) {
            if (!origin.matches("(staged\t(info\\.openrocket|rocketry|org\\.slf4j|org\\.locationtech\\.jts|de\\.congrace\\.exp4j)\\..+|staged\t\\w+(\\$.+)?"
                    + "|teavm-[\\w-]+-0\\.17\\.0\t.+|jzlib-1\\.1\\.3\t.+|generated\t.+)")) {
                System.err.println("FAILED: no license notice for " + origin.replace('\t', ' '));
                System.exit(1);
            }
        }
        System.out.println("PASS: " + tool.getClasses().size() + " classes");
    }
}
