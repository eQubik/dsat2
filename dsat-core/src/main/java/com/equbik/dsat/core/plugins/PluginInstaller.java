package com.equbik.dsat.core.plugins;

import com.equbik.dsat.DsatException;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Emil Vasilyev
 * https://www.linkedin.com/in/emilvas/
 **/

public final class PluginInstaller {

    /*
     * PluginInstaller class is what "dsat plugin add / list / remove" does with the plugins/ folder (decision 9.1,
     * option 4). A plug-in is named by an alias (selenium, restassured, sqlite: the self-contained "plugin" jar of the
     * built-in plug-in at the version of the running dsat-api), by Maven coordinates group:artifact:version[:classifier]
     * (resolved against a repository: Maven Central by default, any http(s) URL or a local directory such as
     * ~/.m2/repository), by an http(s) / file URL, or by a jar file on disk. A jar from a repository is checked against
     * its published .sha1 when there is one.
     * The jar is first downloaded into a hidden staging directory inside the folder and checked alone by
     * PluginDirectory.inspect (manifest, API version, service files). Only then it is moved in, the whole folder is
     * opened once more (this finds a service class that two jars or a jar and the host declare), and when that fails
     * the folder is put back as it was
     */

    public static final String GROUP_ID = "com.equbik.dsat";
    public static final String DEFAULT_REPOSITORY = "https://repo.maven.apache.org/maven2";
    public static final String PLUGIN_CLASSIFIER = "plugin";

    private static final Map<String, String> ALIASES = Map.of(
            "selenium", "dsat-executor-selenium",
            "restassured", "dsat-executor-restassured",
            "sqlite", "dsat-elements-sqlite");
    private static final Pattern COORDINATES = Pattern.compile(
            "([A-Za-z0-9_.-]+):([A-Za-z0-9_.-]+):([A-Za-z0-9_.+-]+)(?::([A-Za-z0-9_.-]+))?");
    private static final Pattern WEB_URL = Pattern.compile("(?i)https?://.*");

    /**
     * A jar of a Maven repository.
     **/
    public record Artifact(String groupId, String artifactId, String version, String classifier) {

        public String fileName() {
            return artifactId + "-" + version + (classifier == null ? "" : "-" + classifier) + ".jar";
        }

        public String path() {
            return groupId.replace('.', '/') + "/" + artifactId + "/" + version + "/" + fileName();
        }

    }

    public record Installed(Path file, PluginDirectory.Jar jar, boolean replaced, String source) {
    }

    /**
     * A jar of the folder: {@code jar} is set when it is a usable plug-in, else {@code problem} says why not.
     **/
    public record Entry(Path file, PluginDirectory.Jar jar, String problem) {

        public String name() {
            return file.getFileName().toString();
        }

    }

    private record Source(String description, String fileName, URI uri, boolean checksum) {
    }

    private final Path directory;
    private final String repository;
    private final String apiVersion;
    private final ClassLoader host;
    private final Consumer<String> log;
    private HttpClient client;

    /**
     * @param host the class loader of the running bundle: a plug-in whose service class it already has is refused
     **/
    public PluginInstaller(Path directory, String repository, String apiVersion, ClassLoader host,
                           Consumer<String> log) {
        this.directory = directory.toAbsolutePath().normalize();
        this.repository = repository == null || repository.isBlank() ? DEFAULT_REPOSITORY : repository.trim();
        this.apiVersion = apiVersion;
        this.host = host;
        this.log = log;
    }

    /**
     * The aliases and the artifact each one stands for.
     **/
    public static Map<String, String> aliases() {
        return new TreeMap<>(ALIASES);
    }

    public Path directory() {
        return directory;
    }

    public Installed add(String spec) {
        Source source = resolve(spec);
        try {
            Files.createDirectories(directory);
        } catch (IOException e) {
            throw new DsatException("Can't create the plug-in directory '" + directory + "': " + e.getMessage(), e);
        }
        Path staging = stagingDirectory();
        try {
            Path staged = staging.resolve(source.fileName());
            String sha1 = download(source.uri(), staged);
            if (source.checksum()) {
                verifyChecksum(source, sha1);
            }
            PluginDirectory.Jar jar = PluginDirectory.inspect(staged, apiVersion);
            return place(source, staged, jar, staging);
        } finally {
            deleteQuietly(staging);
        }
    }

    public List<Entry> list() {
        requireDirectory();
        return PluginDirectory.listJars(directory).stream().map(file -> {
            try {
                return new Entry(file, PluginDirectory.inspect(file, apiVersion), null);
            } catch (DsatException e) {
                return new Entry(file, null, e.getMessage());
            }
        }).toList();
    }

    /**
     * Deletes the one jar the name stands for: its file name (with or without {@code .jar}), or an artifact id /
     * alias followed by the version (selenium, dsat-executor-selenium).
     **/
    public Path remove(String name) {
        requireDirectory();
        if (name == null || name.isBlank()) {
            throw new DsatException("Name the plug-in jar to remove");
        }
        String wanted = name.trim();
        String artifact = ALIASES.getOrDefault(wanted.toLowerCase(Locale.ROOT), wanted);
        List<Path> jars = PluginDirectory.listJars(directory);
        List<Path> found = jars.stream().filter(file -> matches(file.getFileName().toString(), wanted, artifact))
                .toList();
        if (found.isEmpty()) {
            throw new DsatException("No plug-in jar matches '" + wanted + "' in '" + directory + "'"
                    + (jars.isEmpty() ? " (it has no jars)" : " (it has: " + names(jars) + ")"));
        }
        if (found.size() > 1) {
            throw new DsatException("'" + wanted + "' matches several jars in '" + directory + "': " + names(found)
                    + ". Give the whole file name");
        }
        try {
            Files.delete(found.get(0));
        } catch (IOException e) {
            throw new DsatException("Can't delete '" + found.get(0) + "': " + e.getMessage(), e);
        }
        return found.get(0);
    }

    private Installed place(Source source, Path staged, PluginDirectory.Jar jar, Path staging) {
        Path target = directory.resolve(source.fileName());
        boolean replaced = Files.exists(target);
        Path backup = staging.resolve("previous-" + source.fileName());
        try {
            if (replaced) {
                Files.move(target, backup);
            }
            Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            restore(target, replaced ? backup : null);
            throw new DsatException("Can't put '" + source.fileName() + "' into '" + directory + "': "
                    + e.getMessage(), e);
        }
        try {
            PluginDirectory.open(directory, host, apiVersion).close();
        } catch (RuntimeException e) {
            restore(target, replaced ? backup : null);
            throw new DsatException("Can't install '" + source.fileName() + "': " + e.getMessage()
                    + ". Nothing was changed", e);
        }
        return new Installed(target, jar, replaced, source.description());
    }

    private void restore(Path target, Path backup) {
        try {
            Files.deleteIfExists(target);
            if (backup != null && Files.exists(backup)) {
                Files.move(backup, target);
            }
        } catch (IOException e) {
            throw new DsatException("Can't restore '" + target + "': " + e.getMessage(), e);
        }
    }

    private Source resolve(String spec) {
        String text = spec == null ? "" : spec.trim();
        if (text.isEmpty()) {
            throw new DsatException("Name the plug-in to install: " + hint());
        }
        String alias = ALIASES.get(text.toLowerCase(Locale.ROOT));
        if (alias != null) {
            return fromRepository(new Artifact(GROUP_ID, alias, apiVersion, PLUGIN_CLASSIFIER), text);
        }
        if (WEB_URL.matcher(text).matches() || text.regionMatches(true, 0, "file:", 0, 5)) {
            return fromUri(text);
        }
        Path file = pathOf(text);
        if (file != null && Files.isRegularFile(file)) {
            return new Source(file.toAbsolutePath().toString(), checkedName(file.getFileName().toString(), text),
                    file.toAbsolutePath().toUri(), false);
        }
        Matcher coordinates = COORDINATES.matcher(text);
        if (coordinates.matches()) {
            for (int i = 1; i <= 4; i++) {
                String part = coordinates.group(i);
                if (part != null && (part.contains("..") || part.startsWith("."))) {
                    throw new DsatException("'" + text + "' is not a valid group:artifact:version");
                }
            }
            return fromRepository(new Artifact(coordinates.group(1), coordinates.group(2), coordinates.group(3),
                    coordinates.group(4)), text);
        }
        throw new DsatException("'" + text + "' is not " + hint());
    }

    private static String hint() {
        return "a known alias (" + String.join(", ", aliases().keySet())
                + "), group:artifact:version[:classifier], an http(s) or file URL, or an existing jar file";
    }

    private Source fromRepository(Artifact artifact, String text) {
        String base = repository;
        URI uri;
        try {
            if (WEB_URL.matcher(base).matches() || base.regionMatches(true, 0, "file:", 0, 5)) {
                uri = URI.create((base.endsWith("/") ? base : base + "/") + artifact.path());
            } else {
                uri = Path.of(base).toAbsolutePath().resolve(artifact.path()).toUri();
            }
        } catch (IllegalArgumentException e) {
            throw new DsatException("'" + base + "' is not a usable repository (an http(s) URL or a directory): "
                    + e.getMessage(), e);
        }
        String description = artifact.groupId() + ":" + artifact.artifactId() + ":" + artifact.version()
                + (artifact.classifier() == null ? "" : ":" + artifact.classifier()) + " from " + base;
        return new Source(description, artifact.fileName(), uri, true);
    }

    private Source fromUri(String text) {
        URI uri;
        try {
            uri = URI.create(text);
        } catch (IllegalArgumentException e) {
            throw new DsatException("'" + text + "' is not a valid URL: " + e.getMessage(), e);
        }
        String path = uri.getPath() == null ? "" : uri.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        return new Source(text, checkedName(name, text), uri, false);
    }

    private static String checkedName(String name, String origin) {
        if (name.isEmpty() || name.startsWith(".") || !name.toLowerCase(Locale.ROOT).endsWith(".jar")
                || name.contains("/") || name.contains("\\") || name.contains(":")) {
            throw new DsatException("'" + origin + "' does not name a .jar file");
        }
        return name;
    }

    private static Path pathOf(String text) {
        try {
            return Path.of(text);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private String download(URI uri, Path target) {
        MessageDigest sha1;
        try {
            sha1 = MessageDigest.getInstance("SHA-1");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        log.accept("Downloading " + uri);
        try (InputStream in = new DigestInputStream(open(uri), sha1)) {
            Files.copy(in, target);
        } catch (FileNotFoundException e) {
            throw new DsatException("Not found: " + uri, e);
        } catch (IOException e) {
            throw new DsatException("Can't download " + uri + ": " + e.getMessage(), e);
        }
        return HexFormat.of().formatHex(sha1.digest());
    }

    private void verifyChecksum(Source source, String actual) {
        URI checksum = URI.create(source.uri() + ".sha1");
        String published;
        try (InputStream in = open(checksum)) {
            published = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (FileNotFoundException e) {
            log.accept("No checksum is published for " + source.fileName() + ", it was not verified");
            return;
        } catch (IOException e) {
            throw new DsatException("Can't read the checksum " + checksum + ": " + e.getMessage(), e);
        }
        String expected = published.split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (!expected.equals(actual)) {
            throw new DsatException("Checksum mismatch for " + source.uri() + ": the repository publishes " + expected
                    + ", the download is " + actual);
        }
    }

    private InputStream open(URI uri) throws IOException {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (scheme.equals("file")) {
            Path file = Path.of(uri);
            if (!Files.isRegularFile(file)) {
                throw new FileNotFoundException(file.toString());
            }
            return Files.newInputStream(file);
        }
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new IOException("unsupported URL scheme '" + scheme + "'");
        }
        HttpResponse<InputStream> response;
        try {
            response = httpClient().send(HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(5)).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted", e);
        }
        if (response.statusCode() == 200) {
            return response.body();
        }
        response.body().close();
        if (response.statusCode() == 404) {
            throw new FileNotFoundException(uri.toString());
        }
        throw new IOException("HTTP " + response.statusCode() + " from " + uri);
    }

    private HttpClient httpClient() {
        if (client == null) {
            client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                    .connectTimeout(Duration.ofSeconds(15)).build();
        }
        return client;
    }

    private Path stagingDirectory() {
        try {
            return Files.createTempDirectory(directory, ".dsat-install-");
        } catch (IOException e) {
            throw new DsatException("Can't write into the plug-in directory '" + directory + "': "
                    + e.getMessage(), e);
        }
    }

    private void requireDirectory() {
        if (!Files.isDirectory(directory)) {
            throw new DsatException("The plug-in directory '" + directory + "' does not exist or is not a directory");
        }
    }

    private static boolean matches(String fileName, String wanted, String artifact) {
        if (fileName.equalsIgnoreCase(wanted) || fileName.equalsIgnoreCase(wanted + ".jar")) {
            return true;
        }
        int version = artifact.length() + 1;
        return fileName.regionMatches(true, 0, artifact + "-", 0, version) && fileName.length() > version
                && Character.isDigit(fileName.charAt(version));
    }

    private static String names(List<Path> files) {
        return String.join(", ", files.stream().map(file -> file.getFileName().toString()).toList());
    }

    private static void deleteQuietly(Path directory) {
        try (Stream<Path> files = Files.walk(directory)) {
            files.sorted(Comparator.reverseOrder()).forEach(file -> file.toFile().delete());
        } catch (IOException ignored) {
            // a leftover hidden staging directory is harmless
        }
    }

}
