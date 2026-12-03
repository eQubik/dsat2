package com.equbik.dsat.core.plugins;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.Action;
import com.equbik.dsat.api.ApiVersion;
import com.equbik.dsat.testing.PluginJars;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;

import static org.junit.jupiter.api.Assertions.*;

class PluginDirectoryTest {

    private static final ClassLoader PARENT = PluginDirectoryTest.class.getClassLoader();

    @TempDir
    Path dir;

    private PluginDirectory open() {
        return PluginDirectory.open(dir, PARENT);
    }

    @Test
    void anEmptyDirectoryIsFine() {
        try (PluginDirectory plugins = open()) {
            assertTrue(plugins.jars().isEmpty());
        }
    }

    @Test
    void aMissingDirectoryIsAnErrorNamingIt() {
        Path missing = dir.resolve("nope");

        DsatException e = assertThrows(DsatException.class, () -> PluginDirectory.open(missing, PARENT));

        assertTrue(e.getMessage().contains(missing.toString()), e.getMessage());
        assertTrue(e.getMessage().contains("does not exist"), e.getMessage());
    }

    @Test
    void aFileInsteadOfADirectoryIsAnError() throws IOException {
        Path file = Files.writeString(dir.resolve("x.jar"), "x");

        assertThrows(DsatException.class, () -> PluginDirectory.open(file, PARENT));
    }

    @Test
    void jarsAreReadInNameOrderAndOtherFilesAreIgnored() throws IOException {
        PluginJars.jar(dir, "b.jar").echoAction("com.acme.B", "demo", "B", "b").write();
        PluginJars.jar(dir, "a.JAR").echoAction("com.acme.A", "demo", "A", "a").write();
        Files.writeString(dir.resolve("readme.txt"), "not a jar");
        Files.createDirectory(dir.resolve("sub.jar"));

        try (PluginDirectory plugins = open()) {
            assertEquals(List.of("a.JAR", "b.jar"), plugins.jars().stream().map(PluginDirectory.Jar::name).toList());
            assertEquals(ApiVersion.CURRENT, plugins.jars().get(0).apiVersion());
            assertEquals(List.of("com.acme.A"), plugins.jars().get(0).services().get(Action.class.getName()));
        }
    }

    @Test
    void oneSharedLoaderFindsTheActionsOfEveryJar() {
        PluginJars.jar(dir, "a.jar").echoAction("com.acme.A", "demo", "A", "a").write();
        PluginJars.jar(dir, "b.jar").echoAction("com.acme.B", "demo", "B", "b").write();

        try (PluginDirectory plugins = open()) {
            List<? extends Class<?>> types = ServiceLoader.load(Action.class, plugins.classLoader()).stream()
                    .map(ServiceLoader.Provider::type).toList();

            assertEquals(List.of("com.acme.A", "com.acme.B"), types.stream().map(Class::getName).toList());
            assertSame(types.get(0).getClassLoader(), types.get(1).getClassLoader());
            assertSame(Action.class, types.get(0).getInterfaces()[0], "the API comes from the parent");
            assertEquals("a.jar", CodeSources.name(CodeSources.of(types.get(0)).orElseThrow()));
        }
    }

    @Test
    void aJarWithoutTheManifestAttributeIsNotAPlugin() {
        PluginJars.jar(dir, "lib.jar").apiVersion(null).echoAction("com.acme.A", "demo", "A", "a").write();

        DsatException e = assertThrows(DsatException.class, this::open);

        assertTrue(e.getMessage().contains("'lib.jar' is not a DSAT plug-in"), e.getMessage());
        assertTrue(e.getMessage().contains(ApiVersion.MANIFEST_ATTRIBUTE), e.getMessage());
    }

    @Test
    void aJarWithoutServiceFilesIsNotAPlugin() {
        PluginJars.jar(dir, "empty.jar").entry("readme.txt", "hello").write();

        DsatException e = assertThrows(DsatException.class, this::open);

        assertTrue(e.getMessage().contains("'empty.jar' is not a DSAT plug-in"), e.getMessage());
        assertTrue(e.getMessage().contains("META-INF/services"), e.getMessage());
    }

    @Test
    void aServiceFileWithOnlyCommentsDoesNotCount() {
        PluginJars.jar(dir, "comments.jar")
                .entry("META-INF/services/" + Action.class.getName(), "# nothing here\n\n").write();

        assertThrows(DsatException.class, this::open);
    }

    @Test
    void anIncompatibleApiVersionNamesTheJarAndBothVersions() {
        PluginJars.jar(dir, "old.jar").apiVersion("0.1.0").echoAction("com.acme.A", "demo", "A", "a").write();

        DsatException e = assertThrows(DsatException.class, () -> PluginDirectory.open(dir, PARENT, "0.2.0"));

        assertTrue(e.getMessage().contains("'old.jar'"), e.getMessage());
        assertTrue(e.getMessage().contains("dsat-api 0.1.0"), e.getMessage());
        assertTrue(e.getMessage().contains("dsat-api 0.2.0"), e.getMessage());
        assertTrue(e.getMessage().contains("0.2.x"), e.getMessage());
    }

    @Test
    void aPatchVersionDifferenceIsAccepted() {
        PluginJars.jar(dir, "patch.jar").apiVersion("0.2.9").echoAction("com.acme.A", "demo", "A", "a").write();

        try (PluginDirectory plugins = PluginDirectory.open(dir, PARENT, "0.2.0")) {
            assertEquals(1, plugins.jars().size());
        }
    }

    @Test
    void anInvalidVersionNamesTheJar() {
        PluginJars.jar(dir, "bad.jar").apiVersion("latest").echoAction("com.acme.A", "demo", "A", "a").write();

        DsatException e = assertThrows(DsatException.class, this::open);

        assertTrue(e.getMessage().contains("'bad.jar' declares an invalid " + ApiVersion.MANIFEST_ATTRIBUTE),
                e.getMessage());
    }

    @Test
    void aFileThatIsNotAZipNamesTheJar() throws IOException {
        Files.writeString(dir.resolve("broken.jar"), "this is not a zip");

        DsatException e = assertThrows(DsatException.class, this::open);

        assertTrue(e.getMessage().contains("'broken.jar' can't be read"), e.getMessage());
    }

    @Test
    void theSameServiceClassInTwoJarsNamesBothJars() {
        PluginJars.jar(dir, "one.jar").echoAction("com.acme.A", "demo", "A", "1").write();
        PluginJars.jar(dir, "two.jar").echoAction("com.acme.A", "demo", "A", "2").write();

        IllegalStateException e = assertThrows(IllegalStateException.class, this::open);

        assertTrue(e.getMessage().contains("one.jar"), e.getMessage());
        assertTrue(e.getMessage().contains("two.jar"), e.getMessage());
        assertTrue(e.getMessage().contains("com.acme.A"), e.getMessage());
    }

    @Test
    void aJarThatRedeclaresAServiceClassOfTheBundleNamesBoth() throws IOException {
        Path bundle = Files.createDirectories(dir.resolve("bundle").resolve("META-INF").resolve("services"));
        Files.writeString(bundle.resolve(Action.class.getName()), ParentAction.class.getName());
        Path plugins = Files.createDirectory(dir.resolve("plugins"));
        PluginJars.jar(plugins, "copy.jar").action(ParentAction.class.getName()).write();

        try (java.net.URLClassLoader parent = new java.net.URLClassLoader(
                new java.net.URL[]{dir.resolve("bundle").toUri().toURL()}, PARENT)) {
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> PluginDirectory.open(plugins, parent));

            assertTrue(e.getMessage().contains("copy.jar"), e.getMessage());
            assertTrue(e.getMessage().contains(ParentAction.class.getName()), e.getMessage());
        }
    }

    @Test
    void closeReleasesTheJars() throws IOException {
        Path jar = PluginJars.jar(dir, "a.jar").echoAction("com.acme.A", "demo", "A", "a").write();
        PluginDirectory plugins = open();
        ServiceLoader.load(Action.class, plugins.classLoader()).stream().forEach(p -> p.type());

        plugins.close();

        Files.delete(jar);
        assertFalse(Files.exists(jar));
    }

    public static class ParentAction implements Action {
        @Override
        public com.equbik.dsat.api.ActionResult execute(com.equbik.dsat.api.ActionContext context) {
            return com.equbik.dsat.api.ActionResult.success();
        }
    }

}
