package com.equbik.dsat.processor;

import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.DsatAction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

class DsatActionProcessorTest {

    private static final String HEADER = "import com.equbik.dsat.api.*;\n";
    private static final String BODY = "{ public ActionResult execute(ActionContext c) { return ActionResult.success(); } }\n";

    @TempDir
    Path out;

    private record Result(boolean ok, List<String> errors) {
    }

    private Result compile(Map<String, String> sources) throws Exception {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        List<JavaFileObject> units = new ArrayList<>();
        sources.forEach((name, source) -> units.add(new SimpleJavaFileObject(
                URI.create("string:///" + name.replace('.', '/') + ".java"), JavaFileObject.Kind.SOURCE) {
            @Override
            public CharSequence getCharContent(boolean ignoreEncodingErrors) {
                return source;
            }
        }));
        String api = Path.of(Action.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager files = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            var task = compiler.getTask(null, files, diagnostics,
                    List.of("-classpath", api, "-d", out.toString()), null, units);
            task.setProcessors(List.of(new DsatActionProcessor()));
            boolean ok = task.call();
            List<String> errors = diagnostics.getDiagnostics().stream()
                    .filter(d -> d.getKind() == Diagnostic.Kind.ERROR)
                    .map(d -> d.getMessage(null)).toList();
            return new Result(ok, errors);
        }
    }

    private Result compile(String className, String source) throws Exception {
        return compile(Map.of(className, source));
    }

    private Path serviceFile() {
        return out.resolve("META-INF/services/com.equbik.dsat.api.Action");
    }

    private static String action(String pkg, String simple, String executor, String name) {
        return "package " + pkg + ";\n" + HEADER + "@DsatAction(executor = \"" + executor + "\", name = \"" + name
                + "\")\npublic class " + simple + " implements Action " + BODY;
    }

    @Test
    void writesEveryAnnotatedClassSortedWithBinaryNamesOfNestedOnes() throws Exception {
        Map<String, String> sources = new LinkedHashMap<>();
        sources.put("com.acme.Zeta", action("com.acme", "Zeta", "selenium", "Zeta"));
        sources.put("com.acme.Alpha", action("com.acme", "Alpha", "selenium", "Alpha"));
        sources.put("com.acme.Holder", "package com.acme;\n" + HEADER
                + "public class Holder {\n @DsatAction(executor = \"api\", name = \"Nested\")\n"
                + " public static class Nested implements Action " + BODY + "}\n");

        Result result = compile(sources);

        assertTrue(result.ok(), result.toString());
        assertEquals(List.of("com.acme.Alpha", "com.acme.Holder$Nested", "com.acme.Zeta"),
                Files.readAllLines(serviceFile()));
    }

    @Test
    void theGeneratedFileIsLoadedByServiceLoaderWithTheAnnotationMetadata() throws Exception {
        assertTrue(compile("com.acme.VerifyText", action("com.acme", "VerifyText", "selenium", "VerifyText")).ok());

        try (URLClassLoader loader = new URLClassLoader(new URL[]{out.toUri().toURL()}, getClass().getClassLoader())) {
            List<ServiceLoader.Provider<Action>> providers = ServiceLoader.load(Action.class, loader).stream().toList();

            assertEquals(1, providers.size());
            DsatAction meta = providers.get(0).type().getAnnotation(DsatAction.class);
            assertEquals("selenium", meta.executor());
            assertEquals("VerifyText", meta.name());
            assertNotNull(providers.get(0).get());
        }
    }

    @Test
    void noAnnotatedClassMeansNoFile() throws Exception {
        Result result = compile("com.acme.Plain", "package com.acme;\npublic class Plain { }\n");

        assertTrue(result.ok(), result.toString());
        assertFalse(Files.exists(serviceFile()));
    }

    @Test
    void existingEntriesAreKeptAndNotRepeated() throws Exception {
        Files.createDirectories(serviceFile().getParent());
        Files.writeString(serviceFile(), "# hand written\ncom.old.Handwritten\ncom.acme.One # again\n");

        Result result = compile("com.acme.One", action("com.acme", "One", "api", "One"));

        assertTrue(result.ok(), result.toString());
        assertEquals(List.of("com.acme.One", "com.old.Handwritten"), Files.readAllLines(serviceFile()));
    }

    @Test
    void theProcessorIsFoundOnTheClassPathWithoutNamingIt() throws Exception {
        String api = Path.of(Action.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        String processor = Path.of(DsatActionProcessor.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        Path source = Files.writeString(Files.createDirectories(out.resolve("src")).resolve("Found.java"),
                action("com.acme", "Found", "api", "Found").replace("package com.acme;\n", ""));
        Path classes = Files.createDirectories(out.resolve("classes"));

        // JDK 23+ runs the processors of the class path only with -proc:full (Maven: <proc>full</proc>)
        int exit = compiler.run(null, null, null, "-proc:full", "-classpath", api + java.io.File.pathSeparator + processor,
                "-d", classes.toString(), source.toString());

        assertEquals(0, exit);
        assertEquals(List.of("Found"), Files.readAllLines(classes.resolve("META-INF/services/com.equbik.dsat.api.Action")));
    }

    @Test
    void anAbstractClassIsACompileError() throws Exception {
        Result result = compile("com.acme.Base", "package com.acme;\n" + HEADER
                + "@DsatAction(executor = \"a\", name = \"b\")\npublic abstract class Base implements Action { }\n");

        assertFalse(result.ok());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("com.acme.Base is abstract")), result.toString());
    }

    @Test
    void aClassThatIsNotPublicIsACompileError() throws Exception {
        Result result = compile("com.acme.Hidden", "package com.acme;\n" + HEADER
                + "@DsatAction(executor = \"a\", name = \"b\")\nclass Hidden implements Action " + BODY);

        assertFalse(result.ok());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("com.acme.Hidden must be public")), result.toString());
    }

    @Test
    void anInnerClassIsACompileError() throws Exception {
        Result result = compile("com.acme.Outer", "package com.acme;\n" + HEADER
                + "public class Outer {\n @DsatAction(executor = \"a\", name = \"b\")\n"
                + " public class Inner implements Action " + BODY + "}\n");

        assertFalse(result.ok());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("is an inner class: make it static")), result.toString());
    }

    @Test
    void aClassWithoutAPublicNoArgConstructorIsACompileError() throws Exception {
        Result result = compile("com.acme.Args", "package com.acme;\n" + HEADER
                + "@DsatAction(executor = \"a\", name = \"b\")\npublic class Args implements Action {\n"
                + " public Args(String s) { }\n"
                + " public ActionResult execute(ActionContext c) { return ActionResult.success(); }\n}\n");

        assertFalse(result.ok());
        assertTrue(result.errors().stream().anyMatch(e -> e.contains("com.acme.Args needs a public constructor")),
                result.toString());
    }

    @Test
    void aClassThatIsNotAnActionIsACompileError() throws Exception {
        Result result = compile("com.acme.NotAction", "package com.acme;\n" + HEADER
                + "@DsatAction(executor = \"a\", name = \"b\")\npublic class NotAction { }\n");

        assertFalse(result.ok());
        assertTrue(result.errors().stream().anyMatch(
                e -> e.contains("com.acme.NotAction must implement com.equbik.dsat.api.Action")), result.toString());
        assertFalse(Files.exists(serviceFile()));
    }

}
