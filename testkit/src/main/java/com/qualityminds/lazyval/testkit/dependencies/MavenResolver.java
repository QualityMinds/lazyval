package com.qualityminds.lazyval.testkit.dependencies;

import com.qualityminds.lazyval.collections.NonEmptySet;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility class to resolve Maven dependencies for dynamic classloading during testing.
 * <p>
 * A jar is looked up in Maven's local repository first, then in the Testkit's own cache, and downloaded into
 * that cache last. Maven's local repository is only ever read: Maven takes any jar it finds there for one it
 * downloaded or installed itself and never checks it again, so nothing the Testkit fetched may end up in it.
 * That is why the cache has to be a folder of its own, neither Maven's repository nor inside or around it.
 * <p>
 * A downloaded jar only reaches the cache once it has passed every check:
 * <ul>
 *     <li>the mirror answered {@code 200}; a redirect is followed only from https to https;</li>
 *     <li>it opens as a jar;</li>
 *     <li>its content matches the checksum the mirror publishes next to it ({@code .sha256}, else {@code .sha1});
 *     a jar without a published checksum is rejected.</li>
 * </ul>
 * A jar found in either repository is used only while it opens as a jar and matches the {@code .sha1} beside
 * it, where there is one. Otherwise, one in the cache is downloaded again, and one in Maven's repository is
 * left alone in favor of the cache.
 * <p>
 * Nothing the mirror sends or the coordinates say decides where a file is written: coordinates that are no
 * plain Maven coordinates are rejected before any path is built, writes never go through a symbolic link in
 * the cache, and a download is capped in size and time.
 * <p>
 * The mirror has to use https, unless it is on this machine; credentials go only to a mirror configured
 * explicitly, and only to its origin. Messages and logs show URLs without user info and query.
 */
class MavenResolver {

    /** The Testkit's own cache of downloaded jars, read and written. */
    static final String PROP_RESOLVER_REPO = "lazyval.testkit.maven-repo";
    /** Maven's local repository, only read. A blank value turns reading it off. */
    static final String PROP_RESOLVER_MAVEN_LOCAL_REPO = "lazyval.testkit.maven-local-repo";
    static final String PROP_RESOLVER_MIRROR = "lazyval.testkit.maven-mirror";
    /** The largest download accepted, in bytes. */
    static final String PROP_RESOLVER_MAX_DOWNLOAD_SIZE = "lazyval.testkit.max-download-size";
    /** The longest one file may take to download, in seconds, from connecting to its last byte. */
    static final String PROP_RESOLVER_DOWNLOAD_TIMEOUT = "lazyval.testkit.download-timeout";
    static final String ENV_RESOLVER_MIRROR_USERNAME = "LAZYVAL_TESTKIT_MIRROR_USERNAME";
    static final String ENV_RESOLVER_MIRROR_PASSWORD = "LAZYVAL_TESTKIT_MIRROR_PASSWORD";

    // well above the largest jar a scenario plausibly needs (the Kotlin compiler is below 100 MiB), and low enough
    // that a mirror sending without end cannot fill the disk
    private static final long DEFAULT_MAX_DOWNLOAD_SIZE = 512L * 1024 * 1024;
    // ample for the largest jar on a slow line, and a mirror that hangs still fails the test within minutes
    private static final long DEFAULT_DOWNLOAD_TIMEOUT_SECONDS = 300;
    // a mirror that cannot be reached fails this early, whatever the download timeout allows
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);
    private static final Pattern IPV4_LITERAL = Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}");
    // Maven's own rule for groupId and artifactId; versions additionally use '+'. None of these characters
    // separates paths, and together with the segment rule below the parts only ever name directories inside a
    // repository.
    private static final Pattern GROUP_OR_ARTIFACT_ID = Pattern.compile("[A-Za-z0-9_.-]+");
    private static final Pattern VERSION = Pattern.compile("[A-Za-z0-9_.+-]+");
    private static final int MAX_REDIRECTS = 5;
    // a checksum file is a few dozen bytes; a body longer than this is not one
    private static final int MAX_CHECKSUM_FILE_BYTES = 4096;
    private static final List<ChecksumAlgorithm> PUBLISHED_CHECKSUMS = List.of(
            new ChecksumAlgorithm("SHA-256", "sha256", 64),
            new ChecksumAlgorithm("SHA-1", "sha1", 40));
    private static final ChecksumAlgorithm LOCAL_CHECKSUM = PUBLISHED_CHECKSUMS.get(1);
    // names the temporary files this JVM writes, so leftovers of a killed one can be told apart
    private static final long PID = ProcessHandle.current().pid();

    // replaced by tests, which cannot set environment variables of their own JVM
    static Function<String, @Nullable String> environment = System::getenv;

    private static final Logger logger = LoggerFactory.getLogger(MavenResolver.class);
    private static final String userHome = System.getProperty("user.home");
    private static final String defaultCacheRepo = userHome + "/.m2/lazyval-testkit/repository";
    private static final String defaultMavenLocalRepo = userHome + "/.m2/repository";
    private static final String defaultMavenMirror = "https://repo1.maven.org/maven2/";

    private static File getCacheRepo() {
        return new File(System.getProperty(PROP_RESOLVER_REPO, defaultCacheRepo));
    }

    private static @Nullable File getMavenLocalRepo() {
        var repo = System.getProperty(PROP_RESOLVER_MAVEN_LOCAL_REPO, defaultMavenLocalRepo);
        return repo.isBlank() ? null : new File(repo);
    }

    private static String ensureTrailingSlash(String url) {
        return url.endsWith("/") ? url : url + "/";
    }

    static NonEmptySet<File> resolveDependencies(String... coordinates) {
        // Throw on the first failing coordinate with the coord embedded in the message. The previous
        // behavior — log-at-WARN and continue, then let NonEmptySet.collector() throw a misleading
        // "non-empty set required" — buried the actual cause in SLF4J output the test author would
        // typically not have configured visibly.
        List<File> files = new ArrayList<>();

        for (String coord : coordinates) {
            var parts = coord.split(":", -1);
            if (parts.length < 3 || parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) {
                throw new IllegalStateException(
                        "could not resolve '" + coord + "' — expected coordinate format is "
                                + "'groupId:artifactId:version'");
            }

            requirePlainCoordinates(coord, parts[0], parts[1], parts[2]);
            files.add(resolve(coord, parts[0], parts[1], parts[2]));
        }

        return NonEmptySet.ofAll(files);
    }

    /**
     * Rejects coordinates that would not name a directory inside a repository: a groupId starting with a dot
     * becomes an absolute path once its dots turn into separators, and a {@code ..} part walks out of the
     * repository. Checked before any path is built or the mirror is asked.
     */
    private static void requirePlainCoordinates(String coord, String groupId, String artifactId, String version) {
        boolean plain = GROUP_OR_ARTIFACT_ID.matcher(groupId).matches()
                && Arrays.stream(groupId.split("\\.", -1)).allMatch(MavenResolver::isPlainSegment)
                && GROUP_OR_ARTIFACT_ID.matcher(artifactId).matches() && isPlainSegment(artifactId)
                && VERSION.matcher(version).matches() && isPlainSegment(version);
        if (!plain) {
            throw new IllegalStateException("could not resolve '" + coord + "' — groupId and artifactId may only consist "
                    + "of letters, digits, '_', '-' and '.', a version also of '+', and no part may be empty, '.' or '..'");
        }
    }

    private static boolean isPlainSegment(String segment) {
        return !segment.isEmpty() && !segment.equals(".") && !segment.equals("..");
    }

    private static File resolve(String coord, String groupId, String artifactId, String version) {
        var cacheRepo = getCacheRepo();
        var mavenRepo = getMavenLocalRepo();

        if (mavenRepo != null) {
            requireSeparateRepositories(cacheRepo, mavenRepo);
            var mavenJar = findInLocalRepository(mavenRepo, groupId, artifactId, version);
            if (mavenJar.isFile()) {
                var problem = problemWithCachedJar(mavenJar.toPath());
                if (problem == null) {
                    logger.debug("Found in Maven's local repository: {}", mavenJar);
                    return mavenJar;
                }
                logger.warn("Not using {} from Maven's local repository ({}); leaving it alone and using the Testkit's "
                        + "cache in {} instead", mavenJar, problem, cacheRepo);
            }
        }

        var cachedJar = findInLocalRepository(cacheRepo, groupId, artifactId, version);
        if (cachedJar.isFile()) {
            var problem = problemWithCachedJar(cachedJar.toPath());
            if (problem == null) {
                logger.debug("Found in the Testkit's cache: {}", cachedJar);
                deleteLeftoverDownloadsBeside(cacheRepo.toPath(), cachedJar.toPath());
                return cachedJar;
            }
            logger.warn("Not using {} from the Testkit's cache ({}); downloading it again", cachedJar, problem);
        }
        return downloadToCache(cacheRepo, coord, groupId, artifactId, version);
    }

    /**
     * Fails if the Testkit's cache and Maven's local repository are the same folder, or one lies inside the
     * other, links resolved: what the Testkit downloads would land in Maven's repository, where Maven takes it
     * for its own.
     */
    private static void requireSeparateRepositories(File cacheRepo, File mavenRepo) {
        var cache = withLinksResolved(cacheRepo.toPath());
        var maven = withLinksResolved(mavenRepo.toPath());
        if (cache.startsWith(maven) || maven.startsWith(cache)) {
            throw new IllegalStateException(PROP_RESOLVER_REPO + " (" + cacheRepo + ") must not be Maven's local "
                    + "repository (" + mavenRepo + "), nor lie inside it or contain it, since the Testkit writes into "
                    + "its cache: point it to a folder of its own, or set " + PROP_RESOLVER_MAVEN_LOCAL_REPO
                    + " to an empty value to stop reading Maven's repository");
        }
    }

    /** {@code path} made absolute, with its links resolved as far as it exists. */
    private static Path withLinksResolved(Path path) {
        var absolute = path.toAbsolutePath().normalize();
        var existing = absolute;
        while (existing != null && !Files.exists(existing)) {
            existing = existing.getParent();
        }
        if (existing == null) {
            return absolute;
        }
        try {
            return existing.toRealPath().resolve(existing.relativize(absolute));
        } catch (IOException e) {
            return absolute;
        }
    }

    /**
     * Why a jar already in a local repository cannot be used, or {@code null} if it can: it has to open as a
     * jar, and match the {@code .sha1} beside it where there is one. A jar Maven installed locally has no
     * checksum file, so its absence is no reason to reject it.
     */
    private static @Nullable String problemWithCachedJar(Path jar) {
        try {
            assertIsJar(jar);
        } catch (IOException e) {
            return "it is not a readable jar: " + e.getMessage();
        }
        var checksumFile = checksumFileOf(jar);
        if (!Files.isRegularFile(checksumFile)) {
            return null;
        }
        try {
            var recorded = LOCAL_CHECKSUM.parse(readAtMost(checksumFile));
            return recorded != null && recorded.equals(digest(jar, LOCAL_CHECKSUM))
                    ? null
                    : "it does not match " + checksumFile.getFileName();
        } catch (IOException e) {
            return "its " + checksumFile.getFileName() + " cannot be read: " + e.getMessage();
        }
    }

    private static File findInLocalRepository(File localRepo, String groupId, String artifactId, String version) {
        var groupPath = groupId.replace('.', File.separatorChar);
        var artifactPath = groupPath + File.separator + artifactId + File.separator +
                version + File.separator + artifactId + "-" + version + ".jar";

        return new File(localRepo, artifactPath);
    }

    private static File downloadToCache(File cacheRepo, String coord,
                                        String groupId, String artifactId, String version) {
        // configuration first, so a mistake in it fails before anything is created or sent
        var mirror = getMavenMirror();
        var maxDownloadSize = getMaxDownloadSize();
        var timeoutSeconds = getDownloadTimeoutSeconds();

        var groupPath = groupId.replace('.', '/');
        var jarName = artifactId + "-" + version + ".jar";
        var uri = mirror.resolve(groupPath + "/" + artifactId + "/" + version + "/" + jarName);
        var directory = cacheRepo.toPath().resolve(groupPath).resolve(artifactId).resolve(version);
        var target = directory.resolve(jarName);

        Path tempFile = null;
        try {
            createDirectoriesWithin(cacheRepo.toPath(), directory);
            deleteLeftoverDownloads(directory, jarName);
            tempFile = createTempFileIn(directory, jarName);

            logger.debug("Downloading {}", describe(uri));
            try (InputStream input = openVerified(uri, mirror, timeoutSeconds)) {
                if (input == null) {
                    throw new IllegalStateException("could not resolve " + coord + " — artifact not found at " + describe(uri));
                }
                try (OutputStream output = Files.newOutputStream(tempFile)) {
                    copyAtMost(input, output, maxDownloadSize, uri);
                }
            }

            try {
                assertIsJar(tempFile);
            } catch (IOException e) {
                throw new IllegalStateException(
                        "could not resolve " + coord + " — " + describe(uri) + " is not a jar: " + e.getMessage(), e);
            }
            verifyPublishedChecksum(coord, uri, mirror, timeoutSeconds, tempFile);

            moveIntoPlace(tempFile, target);
            // what the next lookup checks the cached jar against
            writeAtomically(directory, checksumFileOf(target), digest(target, LOCAL_CHECKSUM));
            logger.debug("Downloaded and cached: {} ({} bytes)", target.getFileName(), Files.size(target));
            return target.toFile();

        } catch (IOException e) {
            throw new IllegalStateException(
                    "could not resolve " + coord + " — download failed: " + e.getMessage(), e);
        } finally {
            deleteQuietly(tempFile);
        }
    }

    /**
     * Compares the download with the first checksum the mirror publishes for it, SHA-256 before SHA-1. A jar
     * without any published checksum is rejected: nothing would tell a corrupted or substituted jar apart.
     */
    private static void verifyPublishedChecksum(String coord, URI jar, URI mirror, long timeoutSeconds, Path download)
            throws IOException {
        for (var algorithm : PUBLISHED_CHECKSUMS) {
            var checksum = URI.create(jar + "." + algorithm.extension());
            String published;
            try (InputStream input = openVerified(checksum, mirror, timeoutSeconds)) {
                if (input == null) {
                    continue;
                }
                published = algorithm.parse(new String(input.readNBytes(MAX_CHECKSUM_FILE_BYTES), StandardCharsets.US_ASCII));
            }
            if (published == null) {
                throw new IllegalStateException("could not resolve " + coord + " — " + describe(checksum)
                        + " does not hold a " + algorithm.name() + " checksum");
            }
            var actual = digest(download, algorithm);
            if (!published.equals(actual)) {
                throw new IllegalStateException(
                        "could not resolve " + coord + " — " + describe(jar) + " does not match its published "
                                + algorithm.name() + " checksum (expected " + published + ", got " + actual + ")");
            }
            return;
        }
        throw new IllegalStateException("could not resolve " + coord + " — no checksum is published for " + describe(jar)
                + " (tried " + PUBLISHED_CHECKSUMS.stream().map(ChecksumAlgorithm::extension).toList() + ")");
    }

    /**
     * The mirror downloads come from, checked before anything is sent to it (see {@link #problemWithMirror}).
     * Credentials from the environment need a mirror configured explicitly, so they never go to Maven Central
     * just because nobody set one.
     */
    private static URI getMavenMirror() {
        var configured = System.getProperty(PROP_RESOLVER_MIRROR, "");
        var explicit = !configured.isBlank();
        URI mirror;
        try {
            mirror = new URI(ensureTrailingSlash(explicit ? configured.strip() : defaultMavenMirror));
        } catch (URISyntaxException e) {
            // the reason only: the value itself may hold a password
            throw new IllegalStateException(PROP_RESOLVER_MIRROR + " is not a valid URL: " + e.getReason());
        }
        var problem = problemWithMirror(mirror);
        if (problem != null) {
            throw new IllegalStateException(PROP_RESOLVER_MIRROR + " " + problem);
        }
        // also fails here, before anything is created, if only one of the two credentials is set
        var authorization = mirrorAuthorization();
        if (!explicit && authorization != null) {
            throw new IllegalStateException(ENV_RESOLVER_MIRROR_USERNAME + " and " + ENV_RESOLVER_MIRROR_PASSWORD
                    + " are set, but " + PROP_RESOLVER_MIRROR + " is not: the Testkit sends credentials only to a mirror "
                    + "you configured, never to " + defaultMavenMirror);
        }
        return mirror;
    }

    /**
     * Why {@code mirror} cannot be used, or {@code null} if it can. It has to use https, plain http to this
     * machine only, or name a local directory as a {@code file:} URL; over http to anyone else, whoever is on
     * the network path could replace a jar and its checksum alike. It must not hold user info, a query or a
     * fragment: credentials come from the environment, and whatever is in the URL ends up in messages.
     */
    static @Nullable String problemWithMirror(URI mirror) {
        if (!mirror.isAbsolute() || mirror.isOpaque()) {
            return "must be an absolute URL such as " + defaultMavenMirror;
        }
        if (mirror.getRawUserInfo() != null) {
            return "must not contain a user name or password; set " + ENV_RESOLVER_MIRROR_USERNAME + " and "
                    + ENV_RESOLVER_MIRROR_PASSWORD + " instead";
        }
        if (mirror.getRawQuery() != null || mirror.getRawFragment() != null) {
            return "must not have a query or fragment";
        }
        return switch (mirror.getScheme().toLowerCase(Locale.ROOT)) {
            case "https" -> mirror.getHost() == null ? "must name a valid host" : null;
            case "http" -> isLoopback(mirror) ? null : "must use https; plain http is only accepted for this machine "
                    + "(localhost, 127.0.0.1, [::1]), since anyone on the network path could replace a jar and its "
                    + "checksum alike";
            case "file" -> mirror.getRawAuthority() == null ? null : "must not name a host in a file: URL";
            default -> "must use https, plain http to localhost, or file:";
        };
    }

    /**
     * Whether {@code uri} names this machine. Only {@code localhost} and address literals count; no name is
     * looked up, so no DNS answer can make a remote host pass for a local one.
     */
    private static boolean isLoopback(URI uri) {
        var host = uri.getHost();
        if (host == null) {
            return false;
        }
        if (host.equalsIgnoreCase("localhost")) {
            return true;
        }
        if (!IPV4_LITERAL.matcher(host).matches() && !host.startsWith("[")) {
            return false;
        }
        try {
            // a literal is parsed, not resolved
            return InetAddress.getByName(host).isLoopbackAddress();
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /**
     * The {@code Authorization} header for the mirror, or {@code null} without credentials. An empty variable
     * counts as unset, since that is how CI systems pass a secret they do not have. Built when a request needs
     * it and never kept, so no object that might get logged holds it.
     */
    private static @Nullable String mirrorAuthorization() {
        var username = nonEmpty(environment.apply(ENV_RESOLVER_MIRROR_USERNAME));
        var password = nonEmpty(environment.apply(ENV_RESOLVER_MIRROR_PASSWORD));
        if (username == null && password == null) {
            return null;
        }
        if (username == null || password == null) {
            throw new IllegalStateException(
                    "set both " + ENV_RESOLVER_MIRROR_USERNAME + " and " + ENV_RESOLVER_MIRROR_PASSWORD + ", or neither");
        }
        return "Basic " + Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    private static @Nullable String nonEmpty(@Nullable String value) {
        return value == null || value.isEmpty() ? null : value;
    }

    /**
     * Opens {@code uri} and returns its body, or {@code null} if the mirror does not have it. Only a {@code 200}
     * counts as content: any other status fails, since its body is an error or a redirect page rather than the
     * file. A redirect is followed only from https to https, at most {@link #MAX_REDIRECTS} times, and carries
     * the mirror's credentials only while it stays on the mirror's origin. Everything, redirects and body
     * included, has to arrive within {@code timeoutSeconds}.
     */
    private static @Nullable InputStream openVerified(URI uri, URI mirror, long timeoutSeconds) throws IOException {
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return openFile(uri);
        }
        // saturates instead of overflowing; differences of System.nanoTime() values stay right either way
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        var current = uri;
        for (int redirectsFollowed = 0; ; redirectsFollowed++) {
            var response = send(current, mirror, deadline, timeoutSeconds);
            int status = response.statusCode();
            if (status == 200) {
                return new DeadlineInputStream(response.body(), deadline, current, timeoutSeconds);
            }
            response.body().close();
            if (status == 404) {
                return null;
            }
            var next = followableRedirectTarget(current, response, status);
            if (redirectsFollowed == MAX_REDIRECTS) {
                throw new IOException("more than " + MAX_REDIRECTS + " redirects for " + describe(uri));
            }
            current = next;
        }
    }

    /** Sends a {@code GET} for {@code uri} and returns once the response headers have arrived. */
    private static HttpResponse<InputStream> send(URI uri, URI mirror, long deadline, long timeoutSeconds)
            throws IOException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) {
            throw timedOut(uri, timeoutSeconds);
        }
        HttpRequest.Builder request;
        try {
            request = HttpRequest.newBuilder(uri).timeout(Duration.ofNanos(remaining)).GET();
        } catch (IllegalArgumentException e) {
            // its message would repeat the whole URL, user info included
            throw new IOException("cannot request " + describe(uri));
        }
        if (sameOrigin(uri, mirror)) {
            var authorization = mirrorAuthorization();
            if (authorization != null) {
                request.header("Authorization", authorization);
            }
        }
        try {
            return Http.CLIENT.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            // the exception type does not tell the two timeouts apart, the time left does: the connect
            // timeout fires 30 s in, so only before the deadline if the download timeout is longer
            if (deadline - System.nanoTime() > TimeUnit.MILLISECONDS.toNanos(500)) {
                throw new IOException("could not connect to " + describe(uri) + " within "
                        + CONNECT_TIMEOUT.toSeconds() + " s", e);
            }
            throw timedOut(uri, timeoutSeconds);
        } catch (IOException e) {
            throw new IOException("could not download " + describe(uri) + ": " + e, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("interrupted while downloading " + describe(uri));
        }
    }

    /**
     * Where the answer {@code status} from {@code current} redirects to. Fails if the answer is no redirect,
     * names no valid target, or leads somewhere {@link #isFollowableRedirect} does not allow.
     */
    private static URI followableRedirectTarget(URI current, HttpResponse<?> response, int status) throws IOException {
        if (!isRedirect(status)) {
            throw new IOException("unexpected HTTP status " + status + " from " + describe(current));
        }
        var location = response.headers().firstValue("Location").orElse(null);
        if (location == null) {
            throw new IOException("HTTP status " + status + " without a Location from " + describe(current));
        }
        URI next;
        try {
            next = current.resolve(new URI(location));
        } catch (URISyntaxException e) {
            // not repeated: a redirect location often carries a signed token
            throw new IOException("invalid redirect location from " + describe(current));
        }
        if (!isFollowableRedirect(current, next)) {
            throw new IOException("refusing the redirect from " + describe(current) + " to " + describe(next)
                    + ": only redirects from https to https are followed");
        }
        return next;
    }

    /**
     * A file of a {@code file:} mirror, or {@code null} if there is none. Only a regular file counts: a pipe or
     * a device would never end, or block the test.
     */
    private static @Nullable InputStream openFile(URI uri) throws IOException {
        Path file;
        try {
            file = Path.of(uri);
        } catch (IllegalArgumentException | FileSystemNotFoundException e) {
            throw new IOException("cannot read " + describe(uri) + ": " + e.getMessage(), e);
        }
        return Files.isRegularFile(file) ? Files.newInputStream(file) : null;
    }

    private static IOException timedOut(URI uri, long timeoutSeconds) {
        return new IOException(describe(uri) + " did not arrive within " + timeoutSeconds + " s ("
                + PROP_RESOLVER_DOWNLOAD_TIMEOUT + ")");
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    /**
     * Whether a redirect from {@code from} to {@code to} is followed: only from https to https, so a download
     * never leaves TLS once it had it, nor continues over a connection it did not start on.
     */
    static boolean isFollowableRedirect(URI from, URI to) {
        return "https".equalsIgnoreCase(from.getScheme()) && "https".equalsIgnoreCase(to.getScheme())
                && to.getHost() != null;
    }

    static boolean sameOrigin(URI a, URI b) {
        return a.getScheme() != null && a.getScheme().equalsIgnoreCase(b.getScheme())
                && a.getHost() != null && a.getHost().equalsIgnoreCase(b.getHost())
                && effectivePort(a) == effectivePort(b);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    /**
     * {@code uri} for a message or a log line: without user info, query and fragment, the parts that hold
     * secrets when a URL holds any. A token in the path cannot be told apart from a directory and stays.
     */
    static String describe(URI uri) {
        var path = Objects.requireNonNullElse(uri.getRawPath(), "");
        if ("file".equalsIgnoreCase(uri.getScheme())) {
            return "file:" + path;
        }
        var host = uri.getHost();
        if (host == null) {
            return "a URL without a valid host";
        }
        return uri.getScheme() + "://" + host + (uri.getPort() == -1 ? "" : ":" + uri.getPort()) + path;
    }

    /**
     * The body of a download, closed by the watchdog once its deadline has passed: a read blocked on a mirror
     * that went silent fails then instead of waiting forever, and so does one on a mirror that keeps sending
     * a byte now and then.
     */
    private static final class DeadlineInputStream extends FilterInputStream {

        private final URI uri;
        private final long timeoutSeconds;
        private final AtomicBoolean expired = new AtomicBoolean();
        private final ScheduledFuture<?> watchdog;

        DeadlineInputStream(InputStream body, long deadline, URI uri, long timeoutSeconds) {
            super(body);
            this.uri = uri;
            this.timeoutSeconds = timeoutSeconds;
            this.watchdog = Http.WATCHDOG.schedule(this::expire, deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
        }

        private void expire() {
            expired.set(true);
            try {
                // unblocks a read waiting for the next bytes
                in.close();
            } catch (IOException e) {
                logger.debug("Could not abort the download of {}", describe(uri), e);
            }
        }

        @Override
        public int read() throws IOException {
            int read;
            try {
                read = super.read();
            } catch (IOException e) {
                throwIfExpired();
                throw e;
            }
            throwIfExpired();
            return read;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read;
            try {
                read = super.read(buffer, offset, length);
            } catch (IOException e) {
                throwIfExpired();
                throw e;
            }
            throwIfExpired();
            return read;
        }

        private void throwIfExpired() throws IOException {
            if (expired.get()) {
                throw timedOut(uri, timeoutSeconds);
            }
        }

        @Override
        public void close() throws IOException {
            watchdog.cancel(false);
            super.close();
        }
    }

    /**
     * The HTTP client and the watchdog that enforces download deadlines. Created with the first download, so a
     * run that finds every jar locally starts no thread.
     */
    private static final class Http {

        static final HttpClient CLIENT = HttpClient.newBuilder()
                // one file per request gains nothing from HTTP/2, and plain http would try an h2c upgrade
                .version(HttpClient.Version.HTTP_1_1)
                // each redirect is checked before it is followed
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(CONNECT_TIMEOUT)
                .build();

        static final ScheduledThreadPoolExecutor WATCHDOG = newWatchdog();

        private static ScheduledThreadPoolExecutor newWatchdog() {
            var watchdog = new ScheduledThreadPoolExecutor(1, task -> {
                var thread = new Thread(task, "lazyval-testkit-download-watchdog");
                thread.setDaemon(true);
                return thread;
            });
            watchdog.setRemoveOnCancelPolicy(true);
            // the thread ends while no download runs
            watchdog.setKeepAliveTime(10, TimeUnit.SECONDS);
            watchdog.allowCoreThreadTimeOut(true);
            return watchdog;
        }
    }

    private static void assertIsJar(Path file) throws IOException {
        // opening reads the zip's central directory, which an HTML page or a truncated download does not have;
        // entries are never extracted, so their names and sizes cannot reach the file system
        try (var jar = new JarFile(file.toFile())) {
            jar.size();
        } catch (RuntimeException e) {
            // a malformed archive is a broken file, whatever the zip implementation of this JDK reports it as
            throw new IOException("malformed zip: " + e, e);
        }
    }

    private static long getMaxDownloadSize() {
        return positiveLongProperty(PROP_RESOLVER_MAX_DOWNLOAD_SIZE, DEFAULT_MAX_DOWNLOAD_SIZE);
    }

    private static long getDownloadTimeoutSeconds() {
        return positiveLongProperty(PROP_RESOLVER_DOWNLOAD_TIMEOUT, DEFAULT_DOWNLOAD_TIMEOUT_SECONDS);
    }

    /** The value of {@code property}, or {@code defaultValue} if it is unset or blank; anything else fails. */
    private static long positiveLongProperty(String property, long defaultValue) {
        var value = System.getProperty(property, "");
        if (value.isBlank()) {
            return defaultValue;
        }
        try {
            long parsed = Long.parseLong(value.strip());
            if (parsed > 0) {
                return parsed;
            }
        } catch (NumberFormatException e) {
            // reported below, like a value that is not positive
        }
        throw new IllegalStateException(property + " must be a positive whole number, not '" + value + "'");
    }

    private static void copyAtMost(InputStream input, OutputStream output, long limit, URI uri) throws IOException {
        var buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > limit) {
                throw new IOException(describe(uri) + " is larger than " + limit + " bytes (" + PROP_RESOLVER_MAX_DOWNLOAD_SIZE + ")");
            }
            output.write(buffer, 0, read);
        }
    }

    private static String readAtMost(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            return new String(input.readNBytes(MavenResolver.MAX_CHECKSUM_FILE_BYTES), StandardCharsets.US_ASCII);
        }
    }

    /**
     * Creates {@code directory} inside {@code repo} one segment at a time, refusing to go through a symbolic
     * link: a link planted inside the cache would otherwise send the download, and everything written next to
     * it, wherever it points.
     */
    private static void createDirectoriesWithin(Path repo, Path directory) throws IOException {
        Files.createDirectories(repo);
        var current = repo;
        for (var segment : repo.relativize(directory)) {
            current = current.resolve(segment);
            requireNoLink(current);
            if (!Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                try {
                    Files.createDirectory(current);
                } catch (FileAlreadyExistsException e) {
                    // a concurrent resolution created it in the meantime, which is fine if it is a plain directory
                    requireNoLink(current);
                    if (!Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                        throw new IOException(current + " is in the way of a directory of the Testkit's cache", e);
                    }
                }
            }
        }
    }

    private static void requireNoLink(Path path) throws IOException {
        if (Files.isSymbolicLink(path)) {
            throw new IOException(path + " is a symbolic link; the Testkit does not write through links in its cache");
        }
    }

    /** Whether every directory from {@code repo} down to {@code directory} is a plain one, none of them a link. */
    private static boolean isPlainDirectoryWithin(Path repo, Path directory) {
        var current = repo;
        for (var segment : repo.relativize(directory)) {
            current = current.resolve(segment);
            if (!Files.isDirectory(current, LinkOption.NOFOLLOW_LINKS)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Writes {@code content} to {@code target} through a temporary file moved over it, which replaces whatever
     * is at {@code target} (a symbolic link included) instead of writing through it, and never leaves a
     * half-written file for a concurrent reader.
     */
    private static void writeAtomically(Path directory, Path target, String content) throws IOException {
        var tempFile = createTempFileIn(directory, target.getFileName().toString());
        try {
            Files.writeString(tempFile, content, StandardCharsets.US_ASCII);
            moveIntoPlace(tempFile, target);
        } finally {
            deleteQuietly(tempFile);
        }
    }

    /**
     * A new temporary file in {@code directory} for {@code name}, readable by the owner only, and named
     * {@code <name>.<pid>.<random>.tmp}: unique, so a concurrent download of the same file by another JVM is
     * left alone, and marked with this process, so {@link #deleteLeftoverDownloads} can tell whether its
     * writer still runs.
     */
    private static Path createTempFileIn(Path directory, String name) throws IOException {
        return Files.createTempFile(directory, name + "." + PID + ".", ".tmp");
    }

    /**
     * Deletes the temporary files that downloads of {@code jarName}, and of its checksum, left in
     * {@code directory} when their JVM was killed. A file of a JVM that still runs, this one included, is left
     * alone.
     */
    private static void deleteLeftoverDownloads(Path directory, String jarName) {
        var names = List.of(jarName, jarName + "." + LOCAL_CHECKSUM.extension());
        try (var files = Files.newDirectoryStream(directory, file -> Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS))) {
            for (var file : files) {
                var fileName = file.getFileName().toString();
                names.stream()
                        .map(name -> writerOfTempFile(fileName, name))
                        .filter(Objects::nonNull)
                        .findFirst()
                        .filter(writer -> ProcessHandle.of(writer).isEmpty())
                        .ifPresent(writer -> {
                            logger.debug("Deleting {}, left behind by process {}", file, writer);
                            deleteQuietly(file);
                        });
            }
        } catch (IOException e) {
            logger.debug("Could not look for leftover downloads in {}", directory, e);
        }
    }

    /**
     * {@link #deleteLeftoverDownloads} for a jar found in the cache: once another JVM has downloaded it, nothing
     * downloads it again, and the leftovers of one killed meanwhile would stay. Skipped where a directory on the
     * way is a link, since what it deletes would then be outside the cache.
     */
    private static void deleteLeftoverDownloadsBeside(Path repo, Path jar) {
        var directory = jar.getParent();
        if (directory != null && isPlainDirectoryWithin(repo, directory)) {
            deleteLeftoverDownloads(directory, jar.getFileName().toString());
        }
    }

    /** The process that wrote {@code fileName} as a temporary file for {@code name}, or {@code null} if it is none. */
    private static @Nullable Long writerOfTempFile(String fileName, String name) {
        var prefix = name + ".";
        if (!fileName.startsWith(prefix) || !fileName.endsWith(".tmp")) {
            return null;
        }
        var rest = fileName.substring(prefix.length());
        var dot = rest.indexOf('.');
        if (dot <= 0) {
            return null;
        }
        try {
            return Long.parseLong(rest.substring(0, dot));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void moveIntoPlace(Path download, Path target) throws IOException {
        try {
            Files.move(download, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(download, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Path checksumFileOf(Path jar) {
        return jar.resolveSibling(jar.getFileName() + "." + MavenResolver.LOCAL_CHECKSUM.extension());
    }

    private static String digest(Path file, ChecksumAlgorithm algorithm) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance(algorithm.name());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(algorithm.name() + " is not available in this JVM", e);
        }
        try (var input = Files.newInputStream(file)) {
            var buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void deleteQuietly(@Nullable Path file) {
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            logger.debug("Could not delete {}", file, e);
        }
    }

    /**
     * A checksum algorithm as Maven repositories publish it.
     *
     * @param name      the {@link MessageDigest} algorithm name
     * @param extension the suffix of the checksum file next to the artifact
     * @param hexLength the length of a digest in hex digits
     */
    private record ChecksumAlgorithm(String name, String extension, int hexLength) {

        /**
         * The digest a checksum file holds, lower-cased, or {@code null} if it holds none. Repositories write
         * either the bare digest or the digest followed by the file name, so only the first token counts.
         */
        @Nullable String parse(String checksumFile) {
            var tokens = checksumFile.trim().split("\\s+", 2);
            var candidate = tokens[0].toLowerCase(Locale.ROOT);
            return candidate.length() == hexLength && candidate.chars().allMatch(c -> Character.digit(c, 16) >= 0)
                    ? candidate
                    : null;
        }
    }

    /**
     * Resolves the compiled classes of the given module for testing purposes.
     * Is especially needed when no `mvn install` was run before, like when checking out the project and directly
     * running a test from the IDE.
     */
    static NonEmptySet<File> getModuleClasses(String relativeModulePath) {
        File mavenWorkspace = findMavenWorkspaceRoot();
        List<File> compiledClasses = new ArrayList<>();

        File moduleClassesDir = new File(mavenWorkspace, relativeModulePath + "/target/classes");
        if (moduleClassesDir.exists() && moduleClassesDir.isDirectory()) {
            compiledClasses.add(moduleClassesDir);
            logger.debug("Added module classes: " + moduleClassesDir.getAbsolutePath());
        }

        if (compiledClasses.isEmpty()) {
            throw new RuntimeException("No compiled classes found in Maven output. Make sure to run proper reactor build.");
        }

        return NonEmptySet.ofAll(compiledClasses);
    }

    private static File findMavenWorkspaceRoot() {
        File currentDir = new File(".").getAbsoluteFile();
        int depth = 0;
        while (currentDir != null && depth++ < 3) {
            var pomFile = new File(currentDir, "pom.xml");
            if (pomFile.exists() && isLazyvalProjectPom(pomFile)) {
                return currentDir;
            }
            currentDir = currentDir.getParentFile();
        }
        throw new RuntimeException("Could not find Lazyvals Maven workspace root (no pom.xml found)");
    }


    /**
     * The relative module lookup is only needed when running tests within this source tree.
     * Make sure that it is our source tree, otherwise side effects may occur.
     */
    private static boolean isLazyvalProjectPom(File pomFile) {
        try {
            String content = Files.readString(pomFile.toPath());

            // 1. Find the <parent> block using DOTALL mode to include newlines
            Matcher parentMatcher = Pattern.compile("<parent>(.*?)</parent>", Pattern.DOTALL).matcher(content);

            if (parentMatcher.find()) {
                String parentContent = parentMatcher.group(1);

                // 2. Check for GroupId and ArtifactId within that block
                // Using regex handles varying whitespace around the values
                boolean hasGroupId = Pattern.compile("<groupId>\\s*com\\.qualityminds\\.lazyval\\s*</groupId>")
                        .matcher(parentContent).find();

                boolean hasArtifactId = Pattern.compile("<artifactId>\\s*lazyval-parent\\s*</artifactId>")
                        .matcher(parentContent).find();

                // Both must be present, but version is ignored
                return hasGroupId && hasArtifactId;
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }
}