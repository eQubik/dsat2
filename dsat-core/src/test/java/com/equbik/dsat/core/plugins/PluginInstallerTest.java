package com.equbik.dsat.core.plugins;

import com.equbik.dsat.DsatException;
import com.equbik.dsat.api.ApiVersion;
import com.equbik.dsat.testing.PluginJars;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PluginInstallerTest {

    private static final ClassLoader HOST = PluginInstallerTest.class.getClassLoader();

    @TempDir
    Path dir;

    private final List<String> log = new ArrayList<>();
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private Path plugins() {
        return dir.resolve("plugins");
    }

    private PluginInstaller installer() {
        return installer(null);
    }

    private PluginInstaller installer(String repository) {
        return new PluginInstaller(plugins(), repository, ApiVersion.CURRENT, HOST, log::add);
    }

    private Path source(String fileName, String className) throws IOException {
        Path sources = Files.createDirectories(dir.resolve("src"));
        return PluginJars.jar(sources, fileName).echoAction(className, "demo", className, "ok").write();
    }

    private List<String> installedFiles() throws IOException {
        try (Stream<Path> files = Files.list(plugins())) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    private static String sha1(Path file) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(Files.readAllBytes(file)));
    }

    private Path repositoryEntry(String path, Path jar, String checksum) throws IOException {
        Path target = dir.resolve("repo").resolve(path);
        Files.createDirectories(target.getParent());
        Files.copy(jar, target);
        if (checksum != null) {
            Files.writeString(target.resolveSibling(target.getFileName() + ".sha1"), checksum + "  file.jar\n");
        }
        return target;
    }

    @Test
    void addsAJarFileAndCreatesTheFolder() throws IOException {
        Path jar = source("demo.jar", "com.acme.A");

        PluginInstaller.Installed installed = installer().add(jar.toString());

        assertFalse(installed.replaced());
        assertEquals(plugins().resolve("demo.jar"), installed.file());
        assertEquals(ApiVersion.CURRENT, installed.jar().apiVersion());
        assertEquals(List.of("demo.jar"), installedFiles(), "no staging leftovers");
    }

    @Test
    void addingAgainReplacesTheJar() throws IOException {
        Path jar = source("demo.jar", "com.acme.A");
        installer().add(jar.toString());

        PluginInstaller.Installed again = installer().add(jar.toString());

        assertTrue(again.replaced());
        assertEquals(List.of("demo.jar"), installedFiles());
    }

    @Test
    void aJarThatIsNotAPluginIsRefusedAndNothingIsLeft() throws IOException {
        Path jar = PluginJars.jar(Files.createDirectories(dir.resolve("src")), "lib.jar").apiVersion(null)
                .echoAction("com.acme.A", "demo", "A", "a").write();

        DsatException e = assertThrows(DsatException.class, () -> installer().add(jar.toString()));

        assertTrue(e.getMessage().contains("'lib.jar' is not a DSAT plug-in"), e.getMessage());
        assertEquals(List.of(), installedFiles());
    }

    @Test
    void aJarForAnotherApiVersionIsRefused() throws IOException {
        Path jar = PluginJars.jar(Files.createDirectories(dir.resolve("src")), "old.jar").apiVersion("9.9.0")
                .echoAction("com.acme.A", "demo", "A", "a").write();

        DsatException e = assertThrows(DsatException.class, () -> installer().add(jar.toString()));

        assertTrue(e.getMessage().contains("built against dsat-api 9.9.0"), e.getMessage());
        assertEquals(List.of(), installedFiles());
    }

    @Test
    void aServiceClassOfAnotherJarIsRefusedAndTheFolderIsAsItWas() throws IOException {
        installer().add(source("a.jar", "com.acme.A").toString());
        Path b = source("b.jar", "com.acme.B");
        installer().add(b.toString());
        byte[] before = Files.readAllBytes(plugins().resolve("b.jar"));
        Path conflicting = PluginJars.jar(dir.resolve("src"), "b.jar")
                .echoAction("com.acme.A", "demo", "A", "other message here").write();

        DsatException e = assertThrows(DsatException.class, () -> installer().add(conflicting.toString()));

        assertTrue(e.getMessage().contains("duplicate Action com.acme.A"), e.getMessage());
        assertTrue(e.getMessage().contains("Nothing was changed"), e.getMessage());
        assertEquals(List.of("a.jar", "b.jar"), installedFiles());
        assertArrayEquals(before, Files.readAllBytes(plugins().resolve("b.jar")), "the old b.jar is back");
    }

    @Test
    void aServiceClassTheHostAlreadyHasIsRefused() throws IOException {
        Path hostJar = source("host.jar", "com.acme.A");
        Path other = PluginJars.jar(dir.resolve("src"), "other.jar").echoAction("com.acme.A", "demo", "A", "x").write();
        try (URLClassLoader host = new URLClassLoader(new URL[]{hostJar.toUri().toURL()}, HOST)) {
            PluginInstaller installer = new PluginInstaller(plugins(), null, ApiVersion.CURRENT, host, log::add);

            DsatException e = assertThrows(DsatException.class, () -> installer.add(other.toString()));

            assertTrue(e.getMessage().contains("duplicate Action com.acme.A"), e.getMessage());
            assertEquals(List.of(), installedFiles());
        }
    }

    @Test
    void coordinatesAreResolvedAgainstARepositoryDirectoryAndTheChecksumIsChecked() throws Exception {
        Path jar = source("x.jar", "com.acme.A");
        repositoryEntry("com/acme/demo/1.0/demo-1.0-plugin.jar", jar, sha1(jar));

        PluginInstaller.Installed installed = installer(dir.resolve("repo").toString()).add("com.acme:demo:1.0:plugin");

        assertEquals("demo-1.0-plugin.jar", installed.file().getFileName().toString());
        assertTrue(log.stream().noneMatch(line -> line.contains("not verified")), log.toString());
    }

    @Test
    void aWrongChecksumStopsTheInstallation() throws Exception {
        Path jar = source("x.jar", "com.acme.A");
        repositoryEntry("com/acme/demo/1.0/demo-1.0.jar", jar, "0".repeat(40));

        DsatException e = assertThrows(DsatException.class,
                () -> installer(dir.resolve("repo").toString()).add("com.acme:demo:1.0"));

        assertTrue(e.getMessage().contains("Checksum mismatch"), e.getMessage());
        assertEquals(List.of(), installedFiles());
    }

    @Test
    void aMissingChecksumIsReportedNotFatal() throws Exception {
        Path jar = source("x.jar", "com.acme.A");
        repositoryEntry("com/acme/demo/1.0/demo-1.0.jar", jar, null);

        installer(dir.resolve("repo").toString()).add("com.acme:demo:1.0");

        assertTrue(log.stream().anyMatch(line -> line.contains("not verified")), log.toString());
        assertEquals(List.of("demo-1.0.jar"), installedFiles());
    }

    @Test
    void anAliasIsTheSelfContainedPluginJarOfTheRunningVersion() throws Exception {
        Path jar = source("x.jar", "com.acme.A");
        String version = ApiVersion.CURRENT;
        repositoryEntry("com/equbik/dsat/dsat-executor-selenium/" + version + "/dsat-executor-selenium-" + version
                + "-plugin.jar", jar, sha1(jar));

        PluginInstaller.Installed installed = installer(dir.resolve("repo").toString()).add("Selenium");

        assertEquals("dsat-executor-selenium-" + version + "-plugin.jar", installed.file().getFileName().toString());
    }

    @Test
    void anArtifactThatIsNotInTheRepositoryIsNotFound() {
        DsatException e = assertThrows(DsatException.class,
                () -> installer(dir.resolve("repo").toString()).add("com.acme:nothing:1.0"));

        assertTrue(e.getMessage().startsWith("Not found: "), e.getMessage());
        assertFalse(Files.exists(plugins().resolve("nothing-1.0.jar")));
    }

    @Test
    void unusableNamesAreRefused() {
        for (String spec : List.of("", "no-such-file.jar", "com.acme:..:1.0", "ftp://host/a.jar", "http://host/dir/",
                "just words")) {
            assertThrows(DsatException.class, () -> installer().add(spec), spec);
        }
    }

    @Test
    void aJarIsDownloadedFromAUrlAndFromAnHttpRepository() throws Exception {
        Path jar = source("x.jar", "com.acme.A");
        Path second = source("y.jar", "com.acme.B");
        Map<String, byte[]> files = new HashMap<>();
        files.put("/files/direct.jar", Files.readAllBytes(jar));
        files.put("/maven/com/acme/demo/2.0/demo-2.0.jar", Files.readAllBytes(second));
        files.put("/maven/com/acme/demo/2.0/demo-2.0.jar.sha1", sha1(second).getBytes(StandardCharsets.UTF_8));
        String base = serve(files);

        PluginInstaller.Installed direct = installer().add(base + "/files/direct.jar?token=1");
        PluginInstaller.Installed maven = installer(base + "/maven/").add("com.acme:demo:2.0");

        assertEquals("direct.jar", direct.file().getFileName().toString());
        assertEquals("demo-2.0.jar", maven.file().getFileName().toString());
        assertTrue(log.stream().noneMatch(line -> line.contains("not verified")), log.toString());
    }

    @Test
    void anHttpErrorIsReported() throws Exception {
        String base = serve(Map.of());

        DsatException missing = assertThrows(DsatException.class, () -> installer().add(base + "/a.jar"));
        DsatException missingArtifact = assertThrows(DsatException.class, () -> installer(base).add("com.acme:demo:3.0"));

        assertTrue(missing.getMessage().startsWith("Not found: "), missing.getMessage());
        assertTrue(missingArtifact.getMessage().startsWith("Not found: "), missingArtifact.getMessage());
        assertEquals(List.of(), installedFiles());
    }

    @Test
    void listShowsEachJarAndWhyAnotherIsNotAPlugin() throws IOException {
        installer().add(source("demo.jar", "com.acme.A").toString());
        Files.writeString(plugins().resolve("broken.jar"), "not a zip");
        Files.writeString(plugins().resolve("notes.txt"), "ignored");

        List<PluginInstaller.Entry> entries = installer().list();

        assertEquals(List.of("broken.jar", "demo.jar"), entries.stream().map(PluginInstaller.Entry::name).toList());
        assertNull(entries.get(0).jar());
        assertNotNull(entries.get(0).problem());
        assertNull(entries.get(1).problem());
        assertEquals(List.of("com.acme.A"), entries.get(1).jar().services().get("com.equbik.dsat.api.Action"));
    }

    @Test
    void listNeedsTheFolder() {
        assertThrows(DsatException.class, () -> installer().list());
    }

    @Test
    void removeFindsAJarByFileNameArtifactOrAlias() throws IOException {
        Files.createDirectories(plugins());
        for (String name : List.of("one.jar", "two.jar", "dsat-executor-selenium-0.2.0-plugin.jar")) {
            Files.writeString(plugins().resolve(name), "x");
        }

        PluginInstaller installer = installer();

        assertEquals("one.jar", installer.remove("one.jar").getFileName().toString());
        assertEquals("two.jar", installer.remove("TWO").getFileName().toString());
        assertEquals("dsat-executor-selenium-0.2.0-plugin.jar", installer.remove("selenium").getFileName().toString());
        assertEquals(List.of(), installedFiles());
    }

    @Test
    void removeRefusesAnUnknownOrAnAmbiguousName() throws IOException {
        Files.createDirectories(plugins());
        Files.writeString(plugins().resolve("demo-1.0.jar"), "x");
        Files.writeString(plugins().resolve("demo-2.0.jar"), "x");

        DsatException ambiguous = assertThrows(DsatException.class, () -> installer().remove("demo"));
        DsatException unknown = assertThrows(DsatException.class, () -> installer().remove("other"));

        assertTrue(ambiguous.getMessage().contains("demo-1.0.jar, demo-2.0.jar"), ambiguous.getMessage());
        assertTrue(unknown.getMessage().contains("No plug-in jar matches 'other'"), unknown.getMessage());
        assertEquals(List.of("demo-1.0.jar", "demo-2.0.jar"), installedFiles());
    }

    @Test
    void removeCannotLeaveTheFolder() throws IOException {
        Files.createDirectories(plugins());
        Path outside = Files.writeString(dir.resolve("outside.jar"), "x");

        assertThrows(DsatException.class, () -> installer().remove("../outside.jar"));

        assertTrue(Files.exists(outside));
    }

    private String serve(Map<String, byte[]> files) throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", exchange -> {
            byte[] body = files.get(exchange.getRequestURI().getPath());
            if (body == null) {
                exchange.sendResponseHeaders(404, -1);
            } else {
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
            exchange.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

}
