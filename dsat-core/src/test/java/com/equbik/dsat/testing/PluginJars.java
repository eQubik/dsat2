package com.equbik.dsat.testing;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ApiVersion;
import com.equbik.dsat.api.DsatPlugin;
import com.equbik.dsat.core.plugins.CodeSources;

import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
import java.util.stream.Stream;

/**
 * Builds thin plug-in jars at test time: a manifest with the dsat-api version, META-INF/services files and classes
 * compiled from source strings (only against dsat-api, they are not on the test class path, so a jar is the only
 * place they can come from).
 **/
public final class PluginJars {

    private final Path file;
    private String apiVersion = ApiVersion.CURRENT;
    private final Map<String, List<String>> services = new LinkedHashMap<>();
    private final Map<String, String> sources = new LinkedHashMap<>();
    private final Map<String, String> entries = new LinkedHashMap<>();

    private PluginJars(Path file) {
        this.file = file;
    }

    public static PluginJars jar(Path directory, String fileName) {
        return new PluginJars(directory.resolve(fileName));
    }

    /**
     * Null leaves the DSAT-API-Version attribute out of the manifest.
     **/
    public PluginJars apiVersion(String version) {
        this.apiVersion = version;
        return this;
    }

    public PluginJars action(String className) {
        services.computeIfAbsent(Action.class.getName(), k -> new ArrayList<>()).add(className);
        return this;
    }

    public PluginJars plugin(String className) {
        services.computeIfAbsent(DsatPlugin.class.getName(), k -> new ArrayList<>()).add(className);
        return this;
    }

    public PluginJars source(String className, String source) {
        sources.put(className, source);
        return this;
    }

    /**
     * Any other entry, e.g. a text file.
     **/
    public PluginJars entry(String name, String content) {
        entries.put(name, content);
        return this;
    }

    /**
     * A single action class {@code executor:name} that returns a successful result with {@code message}.
     **/
    public PluginJars echoAction(String className, String executor, String name, String message) {
        String simple = className.substring(className.lastIndexOf('.') + 1);
        String pkg = className.substring(0, className.lastIndexOf('.'));
        return source(className, "package " + pkg + ";\n"
                + "import com.equbik.dsat.api.*;\n"
                + "import java.util.Map;\n"
                + "@DsatAction(executor = \"" + executor + "\", name = \"" + name + "\")\n"
                + "public class " + simple + " implements Action {\n"
                + "    public ActionResult execute(ActionContext context) {\n"
                + "        return ActionResult.of(Status.Success, \"" + message + "\", Map.of());\n"
                + "    }\n"
                + "}\n").action(className);
    }

    /**
     * A {@code DsatPlugin} with the given id that contributes the executor type {@code executor}; its sessions do
     * nothing, so a scenario can run without any technology.
     **/
    public PluginJars stubPlugin(String className, String id, String executor) {
        String simple = className.substring(className.lastIndexOf('.') + 1);
        String pkg = className.substring(0, className.lastIndexOf('.'));
        return source(className, "package " + pkg + ";\n"
                + "import com.equbik.dsat.api.*;\n"
                + "public class " + simple + " implements DsatPlugin {\n"
                + "    public String id() { return \"" + id + "\"; }\n"
                + "    public void register(PluginRegistry registry) {\n"
                + "        registry.executor(new ExecutorPlugin() {\n"
                + "            public String type() { return \"" + executor + "\"; }\n"
                + "            public ExecutorSession open(ExecutorConfig config, ScenarioContext context) {\n"
                + "                return new ExecutorSession() {\n"
                + "                    public String type() { return \"" + executor + "\"; }\n"
                + "                    public void close() { }\n"
                + "                };\n"
                + "            }\n"
                + "        });\n"
                + "    }\n"
                + "}\n").plugin(className);
    }

    public Path write() {
        try {
            Path classes = Files.createTempDirectory("dsat-plugin-classes");
            try {
                compile(classes);
                writeJar(classes);
            } finally {
                try (Stream<Path> walk = Files.walk(classes)) {
                    walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                }
            }
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void compile(Path output) throws IOException {
        if (sources.isEmpty()) {
            return;
        }
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("The tests need a JDK (no system Java compiler)");
        }
        List<JavaFileObject> units = new ArrayList<>();
        sources.forEach((name, source) -> units.add(new javax.tools.SimpleJavaFileObject(
                URI.create("string:///" + name.replace('.', '/') + ".java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        }));
        Path api = CodeSources.of(Action.class).orElseThrow();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            boolean ok = compiler.getTask(null, files, null,
                    List.of("-classpath", api.toString(), "-d", output.toString(), "-proc:none"), null, units).call();
            if (!ok) {
                throw new IllegalStateException("The plug-in test sources do not compile: " + sources.keySet());
            }
        }
    }

    private void writeJar(Path classes) throws IOException {
        Manifest manifest = new Manifest();
        manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
        if (apiVersion != null) {
            manifest.getMainAttributes().putValue(ApiVersion.MANIFEST_ATTRIBUTE, apiVersion);
        }
        try (OutputStream out = Files.newOutputStream(file); JarOutputStream jar = new JarOutputStream(out, manifest)) {
            try (Stream<Path> walk = Files.walk(classes)) {
                for (Path path : walk.filter(Files::isRegularFile).sorted().toList()) {
                    add(jar, classes.relativize(path).toString().replace('\\', '/'), Files.readAllBytes(path));
                }
            }
            for (Map.Entry<String, List<String>> service : services.entrySet()) {
                add(jar, "META-INF/services/" + service.getKey(),
                        (String.join("\n", service.getValue()) + "\n").getBytes(StandardCharsets.UTF_8));
            }
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                add(jar, entry.getKey(), entry.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private static void add(JarOutputStream jar, String name, byte[] content) throws IOException {
        jar.putNextEntry(new JarEntry(name));
        jar.write(content);
        jar.closeEntry();
    }

}
