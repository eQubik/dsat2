package com.equbik.dsat.cli;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.ApiVersion;
import com.equbik.dsat.core.plugins.PluginInstaller;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

final class PluginCommand {

    /*
     * PluginCommand class is "dsat plugin add | list | remove": the installer CLI of decision 9.1 (option 4). It only
     * reads the arguments and prints; the work is done by PluginInstaller. The folder is --plugins <directory>, else the
     * plugins folder next to the jar the launcher runs from. The repository of "add" is --repo <url or directory>, else
     * the DSAT_PLUGIN_REPO environment variable, else Maven Central. Exit code 0 done, 1 the operation failed, 2 usage
     */

    static final String NAME = "plugin";
    static final String REPOSITORY_ENV = "DSAT_PLUGIN_REPO";
    private static final String PLUGINS_OPTION = "--plugins";
    private static final String REPO_OPTION = "--repo";

    static final String USAGE = String.join(System.lineSeparator(),
            "Usage: java -jar dsat.jar plugin add <plugin> [<plugin> ...] [--plugins <directory>] [--repo <url|directory>]",
            "       java -jar dsat.jar plugin list [--plugins <directory>]",
            "       java -jar dsat.jar plugin remove <name> [<name> ...] [--plugins <directory>]",
            "  <plugin> is an alias (" + String.join(", ", PluginInstaller.aliases().keySet())
                    + "), group:artifact:version[:classifier], an http(s) or file URL, or a jar file",
            "  <name> is a jar file name or an artifact id / alias, e.g. selenium",
            "  --plugins <directory> is the plug-in folder; without it the '" + Launcher.PLUGINS_FOLDER
                    + "' directory next to the jar is used",
            "  --repo is the Maven repository of aliases and coordinates (default " + PluginInstaller.DEFAULT_REPOSITORY
                    + ", or the " + REPOSITORY_ENV + " environment variable)");

    /**
     * The arguments after {@code plugin}: the command, its names and the two options.
     **/
    record Arguments(String command, List<String> names, Path pluginDir, String repository) {

        static Arguments parse(String[] args) {
            String command = null;
            Path pluginDir = null;
            String repository = null;
            List<String> names = new ArrayList<>();
            for (int i = 0; i < args.length; i++) {
                String arg = args[i];
                String option = optionOf(arg);
                if (option == null) {
                    if (command == null) {
                        command = arg;
                    } else {
                        names.add(arg);
                    }
                    continue;
                }
                String value;
                if (arg.equals(option)) {
                    if (i + 1 >= args.length) {
                        return null;
                    }
                    value = args[++i];
                } else {
                    value = arg.substring(option.length() + 1);
                }
                if (option.equals(PLUGINS_OPTION)) {
                    if (pluginDir != null) {
                        return null;
                    }
                    pluginDir = Path.of(value);
                } else {
                    if (repository != null) {
                        return null;
                    }
                    repository = value;
                }
            }
            if (command == null) {
                return null;
            }
            boolean valid = switch (command) {
                case "list" -> names.isEmpty();
                case "add", "remove" -> !names.isEmpty();
                default -> false;
            };
            return valid ? new Arguments(command, List.copyOf(names), pluginDir, repository) : null;
        }

        private static String optionOf(String arg) {
            for (String option : List.of(PLUGINS_OPTION, REPO_OPTION)) {
                if (arg.equals(option) || arg.startsWith(option + "=")) {
                    return option;
                }
            }
            return null;
        }

    }

    private PluginCommand() {
    }

    static int run(String[] args, Path jarFolder, Map<String, String> environment, PrintStream out, PrintStream err) {
        Arguments arguments = Arguments.parse(args);
        if (arguments == null) {
            err.println(USAGE);
            return 2;
        }
        Path directory = arguments.pluginDir() != null ? arguments.pluginDir() : jarFolder;
        if (directory == null) {
            err.println("The launcher does not run from a jar: say which folder to use with " + PLUGINS_OPTION
                    + " <directory>");
            return 2;
        }
        String repository = arguments.repository() != null ? arguments.repository()
                : environment.get(REPOSITORY_ENV);
        PluginInstaller installer = new PluginInstaller(directory, repository, ApiVersion.CURRENT,
                PluginCommand.class.getClassLoader(), out::println);
        try {
            switch (arguments.command()) {
                case "add" -> add(installer, arguments.names(), out);
                case "remove" -> remove(installer, arguments.names(), out);
                default -> {
                    return list(installer, out);
                }
            }
            return 0;
        } catch (DsatException e) {
            err.println(e.getMessage());
            return 1;
        }
    }

    private static void add(PluginInstaller installer, List<String> specs, PrintStream out) {
        for (String spec : specs) {
            PluginInstaller.Installed installed = installer.add(spec);
            out.println((installed.replaced() ? "Replaced " : "Installed ") + installed.file().getFileName()
                    + " (dsat-api " + installed.jar().apiVersion() + ") in " + installer.directory());
        }
    }

    private static void remove(PluginInstaller installer, List<String> names, PrintStream out) {
        for (String name : names) {
            out.println("Removed " + installer.remove(name).getFileName() + " from " + installer.directory());
        }
    }

    private static int list(PluginInstaller installer, PrintStream out) {
        List<PluginInstaller.Entry> entries = installer.list();
        if (entries.isEmpty()) {
            out.println("No plug-in jars in " + installer.directory());
            return 0;
        }
        out.println("Plug-in jars in " + installer.directory() + " (" + entries.size() + "):");
        boolean problem = false;
        for (PluginInstaller.Entry entry : entries) {
            if (entry.jar() == null) {
                problem = true;
                out.println("  " + entry.name() + "  NOT A PLUG-IN: " + entry.problem());
                continue;
            }
            out.println("  " + entry.name() + "  (dsat-api " + entry.jar().apiVersion() + ")");
            entry.jar().services().forEach((service, classes) -> out.println("    "
                    + service.substring(service.lastIndexOf('.') + 1) + ": " + String.join(", ", classes)));
        }
        return problem ? 1 : 0;
    }

}
