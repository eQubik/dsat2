package com.equbik.dsat.cli;

import com.equbik.dsat.Dsat;
import com.equbik.dsat.core.plugins.CodeSources;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public class Launcher {

    /*
     * Launcher class to start the app using CMD. Just provide the path to your environment and scenarios.
     * It is a thin main: the arguments go to Dsat.builder(), and the result decides the exit code.
     * Plug-in jars are taken from the folder given with --plugins, else from a plugins folder next to the jar
     * the launcher runs from (nothing happens when there is none). "plugin add|list|remove" manages that folder
     * (PluginCommand)
     */

    static final String PLUGINS_OPTION = "--plugins";
    static final String VERSION_OPTION = "--version";
    static final String PLUGINS_FOLDER = "plugins";

    static final String USAGE = "Usage: java -jar dsat.jar [--plugins <directory>] <environment.json> <scenario> [<scenario> ...]"
            + System.lineSeparator()
            + "  <scenario> is a file or a directory; name the format explicitly with a prefix, e.g. json:scenario.txt"
            + System.lineSeparator()
            + "  --plugins <directory> loads the plug-in jars of that directory; without it a '" + PLUGINS_FOLDER
            + "' directory next to the jar is used when it exists"
            + System.lineSeparator()
            + "       java -jar dsat.jar plugin add|list|remove ...   manages the plug-in jars (run it without arguments for help)"
            + System.lineSeparator()
            + "       java -jar dsat.jar " + VERSION_OPTION + "   prints the version";

    /**
     * The arguments without the options: the plug-ins directory (if given) and the environment with the scenarios.
     **/
    record Arguments(Path pluginDir, List<String> positional) {

        static Arguments parse(String[] args) {
            Path pluginDir = null;
            List<String> positional = new ArrayList<>();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                if (arg.equals(PLUGINS_OPTION)) {
                    if (i + 1 >= args.length || pluginDir != null) {
                        return null;
                    }
                    pluginDir = Path.of(args[++i]);
                } else if (arg.startsWith(PLUGINS_OPTION + "=")) {
                    if (pluginDir != null) {
                        return null;
                    }
                    pluginDir = Path.of(arg.substring(PLUGINS_OPTION.length() + 1));
                } else {
                    positional.add(arg);
                }
            }
            return positional.size() < 2 ? null : new Arguments(pluginDir, positional);
        }

    }

    public static void main(String[] args) {
        System.setProperty("file.encoding", "UTF-8");

        if (args.length == 1 && args[0].equals(VERSION_OPTION)) {
            System.out.println("dsat " + version());
            System.exit(0);
            return;
        }
        if (args.length > 0 && args[0].equals(PluginCommand.NAME)) {
            System.exit(PluginCommand.run(Arrays.copyOfRange(args, 1, args.length),
                    pluginFolderBesideJar().orElse(null), System.getenv(), System.out, System.err));
            return;
        }
        Arguments arguments = Arguments.parse(args);
        if (arguments == null) {
            System.err.println(USAGE);
            System.exit(2);
            return;
        }
        List<String> positional = arguments.positional();
        Path pluginDir = arguments.pluginDir() != null ? arguments.pluginDir() : defaultPluginDir().orElse(null);

        Dsat dsat;
        try {
            dsat = Dsat.builder().env(positional.get(0))
                    .scenarios(positional.subList(1, positional.size()).toArray(new String[0]))
                    .pluginDir(pluginDir).startupListing(System.out::println).build();
        } catch (RuntimeException e) {
            // Set-up failures (DsatException, a source or plug-in that throws) are exit 2; 1 is for failed actions
            System.err.println(e.getMessage() == null ? e.getClass().getName() : e.getMessage());
            System.exit(2);
            return;
        }
        int exitCode;
        try (dsat) {
            exitCode = dsat.run().exitCode();
        }
        System.exit(exitCode);
    }

    /**
     * The version from the manifest of the jar the launcher runs from; "unknown" when it does not run from a
     * jar that has one.
     **/
    static String version() {
        String version = Launcher.class.getPackage().getImplementationVersion();
        return version == null ? "unknown" : version;
    }

    /**
     * The plugins folder next to the jar this launcher runs from, if it exists.
     **/
    static Optional<Path> defaultPluginDir() {
        return pluginFolderBesideJar().filter(Files::isDirectory);
    }

    /**
     * Where the plugins folder is (or would be) when the launcher runs from a jar; nothing when it does not.
     **/
    static Optional<Path> pluginFolderBesideJar() {
        return CodeSources.of(Launcher.class)
                .filter(Files::isRegularFile)
                .map(jar -> jar.resolveSibling(PLUGINS_FOLDER));
    }

}
