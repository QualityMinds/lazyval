package com.qualityminds.lazyval.testkit.dependencies

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import com.sun.net.httpserver.HttpServer
import spock.lang.Specification
import spock.lang.TempDir

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.Callable
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.function.Function
import java.util.jar.Attributes
import java.util.jar.JarEntry
import java.util.jar.JarFile
import java.util.jar.JarOutputStream
import java.util.jar.Manifest

/**
 * What {@link MavenResolver} accepts as a jar, and where it puts it
 * (<a href="https://github.com/QualityMinds/lazyval/issues/183">#183</a>).
 * <p>
 * A download is only stored when the mirror answered {@code 200}, the body opens as a jar and it matches the
 * checksum the mirror publishes next to it, and it is stored in the Testkit's own cache. Maven's local
 * repository is read but never written: Maven uses any jar it finds there without checking it again. A jar
 * found in either is only used while it opens as a jar and matches its {@code .sha1}.
 * <p>
 * Where downloads may come from, what they may take, and that credentials go nowhere else: only https, or plain
 * http to this machine, within the download timeout, and the mirror's credentials only to the mirror. No message
 * repeats a secret that sits in a URL.
 * <p>
 * Both repositories are {@code @TempDir}s and the mirror a loopback {@link HttpServer}, so nothing touches
 * {@code ~/.m2} or the network. Each feature resolves its own coordinates because {@link Dependency}
 * caches resolutions for the lifetime of the JVM.
 */
class MavenResolverDownloadValidationSpec extends Specification {

    private static final byte[] HTML_PAGE =
            '<html><body>Please log in to the corporate proxy</body></html>'.getBytes(StandardCharsets.UTF_8)

    @TempDir
    Path cacheRepo

    @TempDir
    Path mavenRepo

    HttpServer mirror
    ExecutorService mirrorThreads
    volatile Closure<Void> answer
    final AtomicInteger requests = new AtomicInteger()
    /** The {@code Authorization} header of every request, {@code null} where there was none. */
    final List<String> authorizations = new CopyOnWriteArrayList<>()
    /** Lets a mirror that stalls on purpose finish once the feature is over. */
    final CountDownLatch release = new CountDownLatch(1)
    Map<String, String> previousProperties
    Function<String, String> previousEnvironment

    def setup() {
        previousProperties = [MavenResolver.PROP_RESOLVER_REPO, MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO,
                              MavenResolver.PROP_RESOLVER_MIRROR, MavenResolver.PROP_RESOLVER_MAX_DOWNLOAD_SIZE,
                              MavenResolver.PROP_RESOLVER_DOWNLOAD_TIMEOUT]
                .collectEntries { [(it): System.getProperty(it)] }
        previousEnvironment = MavenResolver.environment
        MavenResolver.environment = environment([:])
        mirror = HttpServer.create(new InetSocketAddress('127.0.0.1', 0), 0)
        mirror.createContext('/', { HttpExchange exchange ->
            requests.incrementAndGet()
            authorizations << exchange.requestHeaders.getFirst('Authorization')
            answer.call(exchange)
        } as HttpHandler)
        // so a stalling answer does not hold up the server, nor its stop
        mirrorThreads = Executors.newCachedThreadPool()
        mirror.executor = mirrorThreads
        mirror.start()
        System.setProperty(MavenResolver.PROP_RESOLVER_REPO, cacheRepo.toString())
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, mavenRepo.toString())
        System.setProperty(MavenResolver.PROP_RESOLVER_MIRROR, "http://127.0.0.1:${mirror.address.port}/maven2/")
    }

    def cleanup() {
        release.countDown()
        mirror?.stop(0)
        mirrorThreads?.shutdownNow()
        MavenResolver.environment = previousEnvironment
        previousProperties.each { key, value -> restore(key, value) }
    }

    void "a 200 response carrying an HTML page is not stored as the jar"() {
        given: 'a captive portal answering every request with a login page'
        answer = { HttpExchange exchange -> send(exchange, 200, HTML_PAGE, ['Content-Type': 'text/html']) }

        when:
        new Dependency('resolver.validation', 'html-page', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('is not a jar')
        and: 'nothing is stored anywhere'
        noFilesIn(cacheRepo)
        noFilesIn(mavenRepo)
    }

    void "a redirect to another protocol is not stored as the jar"() {
        given: 'a mirror moved to https; the redirect would leave the connection the download started on'
        answer = { HttpExchange exchange ->
            def target = "https://127.0.0.1:${mirror.address.port}${exchange.requestURI.rawPath}"
            send(exchange, 302, '<html><body>302 Found - moved to https</body></html>'.getBytes(StandardCharsets.UTF_8),
                    ['Location': target, 'Content-Type': 'text/html'])
        }

        when:
        new Dependency('resolver.validation', 'moved-to-https', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('only redirects from https to https are followed')
        and: 'nothing is stored anywhere'
        noFilesIn(cacheRepo)
        noFilesIn(mavenRepo)
    }

    void "a status other than 200 is an error, not an artifact"() {
        given:
        answer = { HttpExchange exchange -> send(exchange, 500, HTML_PAGE) }

        when:
        new Dependency('resolver.validation', 'server-error', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('unexpected HTTP status 500')
        noFilesIn(cacheRepo)
    }

    void "a jar that does not match its published sha1 is rejected"() {
        given: 'a mirror serving a jar together with the checksum of different content'
        answer = serving(jarBytes('mismatch'), [sha1: sha1('some other content'.bytes)])

        when:
        new Dependency('resolver.validation', 'checksum-mismatch', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('does not match its published SHA-1 checksum')
        and: 'nothing is stored anywhere'
        noFilesIn(cacheRepo)
        noFilesIn(mavenRepo)
    }

    void "a jar the mirror publishes no checksum for is rejected"() {
        given:
        answer = serving(jarBytes('unchecked'), [:])

        when:
        new Dependency('resolver.validation', 'no-checksum', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('no checksum is published')
        noFilesIn(cacheRepo)
    }

    void "the sha256 published next to the jar takes precedence over its sha1"() {
        given: 'a matching sha256 and a sha1 that would not match'
        def jar = jarBytes('sha256')
        answer = serving(jar, [sha256: sha256(jar), sha1: sha1('some other content'.bytes)])

        when:
        def resolved = new Dependency('resolver.validation', 'sha256-first', '1.0').resolve()

        then:
        Files.readAllBytes(resolved.first().toPath()) == jar
    }

    void "a verified download goes into the Testkit's cache with its sha1, and Maven's local repository stays untouched"() {
        given:
        def jar = jarBytes('downloaded')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        def resolved = new Dependency('resolver.validation', 'downloaded', '1.0').resolve().first().toPath()

        then: 'the jar sits in the cache, laid out like a Maven repository, next to its checksum'
        def dir = versionDir(cacheRepo, 'resolver.validation', 'downloaded', '1.0')
        resolved == dir.resolve('downloaded-1.0.jar')
        Files.readAllBytes(resolved) == jar
        Files.readString(dir.resolve('downloaded-1.0.jar.sha1')) == sha1(jar)
        and: 'no temporary file is left behind'
        filesIn(dir).toSet() == ['downloaded-1.0.jar', 'downloaded-1.0.jar.sha1'] as Set
        and: 'Maven never sees the download'
        noFilesIn(mavenRepo)
    }

    void "a jar in Maven's local repository is used where it is, without asking the mirror"() {
        given: 'a jar Maven downloaded, with its checksum'
        def jar = jarBytes('from-maven')
        def existing = place(mavenRepo, 'resolver.validation', 'from-maven', '1.0', jar)
        Files.writeString(existing.resolveSibling('from-maven-1.0.jar.sha1'), sha1(jar))
        and: 'a mirror that would fail every request'
        answer = { HttpExchange exchange -> send(exchange, 500, new byte[0]) }

        when:
        def resolved = new Dependency('resolver.validation', 'from-maven', '1.0').resolve()

        then:
        resolved.first().toPath() == existing
        requests.get() == 0
        noFilesIn(cacheRepo)
    }

    void "a jar Maven installed locally is used as it is, although it has no checksum file"() {
        given: 'what mvn install leaves behind: a jar and no checksum'
        def existing = place(mavenRepo, 'resolver.validation', 'installed', '1.0', jarBytes('installed'))
        answer = { HttpExchange exchange -> send(exchange, 500, new byte[0]) }

        when:
        def resolved = new Dependency('resolver.validation', 'installed', '1.0').resolve()

        then:
        resolved.first().toPath() == existing
        requests.get() == 0
    }

    void "a corrupt jar in Maven's local repository is left alone, and a verified one is downloaded into the cache"() {
        given:
        def corrupt = place(mavenRepo, 'resolver.validation', 'corrupt-in-maven', '1.0', HTML_PAGE)
        def jar = jarBytes('corrupt-in-maven')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        def resolved = new Dependency('resolver.validation', 'corrupt-in-maven', '1.0').resolve().first().toPath()

        then:
        resolved.startsWith(cacheRepo)
        Files.readAllBytes(resolved) == jar
        and: "Maven's copy is not the Testkit's to repair"
        Files.readAllBytes(corrupt) == HTML_PAGE
    }

    void "with reading Maven's local repository turned off, its jars are not used"() {
        given:
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')
        place(mavenRepo, 'resolver.validation', 'not-read', '1.0', jarBytes('in maven'))
        def jar = jarBytes('from the mirror')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        def resolved = new Dependency('resolver.validation', 'not-read', '1.0').resolve().first().toPath()

        then:
        resolved.startsWith(cacheRepo)
        Files.readAllBytes(resolved) == jar
    }

    void "a corrupt file in the Testkit's cache is not returned as-is"() {
        given: 'an earlier poisoned download sits where the jar belongs'
        place(cacheRepo, 'resolver.validation', 'poisoned', '1.0', HTML_PAGE)
        and: 'the mirror would serve the real jar with a matching checksum'
        def jar = jarBytes('poisoned')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        def resolved = new Dependency('resolver.validation', 'poisoned', '1.0').resolve()

        then: 'the corrupt file is replaced by the jar from the mirror'
        isReadableJar(resolved.first())
        Files.readAllBytes(resolved.first().toPath()) == jar
    }

    void "a cached jar that does not match its sha1 is downloaded again"() {
        given: 'a cached jar whose checksum file describes different content'
        def existing = place(cacheRepo, 'resolver.validation', 'tampered', '1.0', jarBytes('tampered'))
        Files.writeString(existing.resolveSibling('tampered-1.0.jar.sha1'), sha1('the original'.bytes))
        and:
        def jar = jarBytes('original')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        def resolved = new Dependency('resolver.validation', 'tampered', '1.0').resolve()

        then:
        Files.readAllBytes(resolved.first().toPath()) == jar
    }

    void "a cached jar matching its sha1 is used without asking the mirror"() {
        given:
        def jar = jarBytes('cached')
        def existing = place(cacheRepo, 'resolver.validation', 'cached', '1.0', jar)
        Files.writeString(existing.resolveSibling('cached-1.0.jar.sha1'), sha1(jar))
        and: 'a mirror that would fail every request'
        answer = { HttpExchange exchange -> send(exchange, 500, new byte[0]) }

        when:
        def resolved = new Dependency('resolver.validation', 'cached', '1.0').resolve()

        then:
        resolved.first().toPath() == existing
        requests.get() == 0
    }

    void "coordinates #coordinates that would not name a directory inside the repository are rejected before anything is fetched"() {
        given:
        def jar = jarBytes('escape')
        answer = serving(jar, [sha1: sha1(jar)])
        def (groupId, artifactId, version) = coordinates.split(':', -1)

        when:
        new Dependency(groupId, artifactId, version).resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('no part may be empty')
        and: 'the mirror is never asked, and nothing is written'
        requests.get() == 0
        noFilesIn(cacheRepo)

        where:
        coordinates << [
                '.tmp.escape:a:1',           // dots become separators: an absolute path
                'a..b:escape:1',             // an empty groupId segment
                'escape.:a:1',
                'g:..:1',                    // walks out of the group directory
                'g:a:..',
                'g:.:1',
                'g:a:1/../../escape',        // a separator inside a part
                'g:a\\b:1',
                'g:a:1 0',
        ]
    }

    void "a symbolic link planted where the sha1 goes is replaced, not written through"() {
        given: 'a file of the user, and a link to it where the checksum of the next download will be written'
        def victim = Files.writeString(mavenRepo.resolve('victim.txt'), 'precious user data')
        def dir = Files.createDirectories(versionDir(cacheRepo, 'resolver.validation', 'linked-sha1', '1.0'))
        Files.createSymbolicLink(dir.resolve('linked-sha1-1.0.jar.sha1'), victim)
        and:
        def jar = jarBytes('linked-sha1')
        answer = serving(jar, [sha1: sha1(jar)])
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')

        when:
        new Dependency('resolver.validation', 'linked-sha1', '1.0').resolve()

        then:
        Files.readString(victim) == 'precious user data'
        !Files.isSymbolicLink(dir.resolve('linked-sha1-1.0.jar.sha1'))
        Files.readString(dir.resolve('linked-sha1-1.0.jar.sha1')) == sha1(jar)
    }

    void "a symbolic link inside the cache is not written through"() {
        given: 'a directory of the cache replaced by a link to somewhere else'
        def elsewhere = Files.createDirectories(mavenRepo.resolve('elsewhere'))
        Files.createDirectories(versionDir(cacheRepo, 'resolver.validation', 'x', 'x').parent.parent)
        Files.createSymbolicLink(cacheRepo.resolve('resolver/validation/linked-dir'), elsewhere)
        and:
        def jar = jarBytes('linked-dir')
        answer = serving(jar, [sha1: sha1(jar)])
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')

        when:
        new Dependency('resolver.validation', 'linked-dir', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('is a symbolic link')
        noFilesIn(elsewhere)
    }

    void "a download larger than the configured maximum is refused and not kept"() {
        given:
        System.setProperty(MavenResolver.PROP_RESOLVER_MAX_DOWNLOAD_SIZE, '1024')
        and: 'a mirror sending more than that; the cap applies to the bytes on the wire'
        def body = new byte[8192]
        answer = serving(body, [sha1: sha1(body)])

        when:
        new Dependency('resolver.validation', 'too-large', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('is larger than 1024 bytes')
        noFilesIn(cacheRepo)
    }

    void "concurrent resolutions of artifacts sharing a new group all succeed"() {
        given: 'many threads that start at once, each creating the same group directories'
        def jar = jarBytes('concurrent')
        answer = serving(jar, [sha1: sha1(jar)])
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')
        def threads = Executors.newFixedThreadPool(16)

        when:
        def failures = (1..10).collectMany { round ->
            def start = new CountDownLatch(1)
            def resolutions = (1..16).collect { artifact ->
                threads.submit({
                    start.await()
                    new Dependency("resolver.concurrent.round${round}", "artifact${artifact}", '1.0').resolve()
                } as Callable)
            }
            start.countDown()
            resolutions.findResults { resolution ->
                try {
                    resolution.get()
                    null
                } catch (ExecutionException e) {
                    e.cause.message
                }
            }
        }

        then:
        failures == []

        cleanup:
        threads.shutdownNow()
    }

    void "a cache that #relation Maven's local repository is refused before anything is fetched"() {
        given:
        def (cache, maven) = repositories(relation)
        System.setProperty(MavenResolver.PROP_RESOLVER_REPO, cache.toString())
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, maven.toString())
        def jar = jarBytes('overlapping')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        new Dependency('resolver.validation', "overlapping-${relation.replace(' ', '-')}", '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains("must not be Maven's local repository")
        e.message.contains(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO)
        requests.get() == 0
        noFilesIn(cacheRepo)
        noFilesIn(mavenRepo)

        where:
        relation << ['is', 'lies inside', 'contains', 'links to']
    }

    void "a cache next to Maven's local repository is fine, even with a name that starts the same"() {
        given:
        def maven = Files.createDirectories(mavenRepo.resolve('repository'))
        def cache = mavenRepo.resolve('repository-cache')
        System.setProperty(MavenResolver.PROP_RESOLVER_REPO, cache.toString())
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, maven.toString())
        def jar = jarBytes('next-to-maven')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        def resolved = new Dependency('resolver.validation', 'next-to-maven', '1.0').resolve().first().toPath()

        then:
        resolved.startsWith(cache)
        noFilesIn(maven)
    }

    void "temporary files of a killed JVM are deleted on a cache hit too"() {
        given: 'a jar another JVM finished downloading, next to what a killed download of it left'
        long gone = 999_999_999L
        assert ProcessHandle.of(gone).isEmpty()
        def jar = jarBytes('hit-leftovers')
        def cached = place(cacheRepo, 'resolver.validation', 'hit-leftovers', '1.0', jar)
        Files.writeString(cached.resolveSibling('hit-leftovers-1.0.jar.sha1'), sha1(jar))
        def leftover = Files.write(cached.resolveSibling("hit-leftovers-1.0.jar.${gone}.1.tmp"), new byte[100])
        def inProgress = Files.write(cached.resolveSibling("hit-leftovers-1.0.jar.${ProcessHandle.current().pid()}.2.tmp"), new byte[100])
        and: 'a mirror that would fail every request'
        answer = { HttpExchange exchange -> send(exchange, 500, new byte[0]) }
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')

        when:
        def resolved = new Dependency('resolver.validation', 'hit-leftovers', '1.0').resolve().first().toPath()

        then:
        resolved == cached
        requests.get() == 0
        !Files.exists(leftover)
        Files.exists(inProgress)
    }

    void "on a cache hit through a linked directory, nothing is deleted where the link points"() {
        given: 'a cached jar whose artifact directory is a link to a folder outside the cache'
        long gone = 999_999_999L
        def elsewhere = Files.createDirectories(mavenRepo.resolve('elsewhere'))
        def jar = jarBytes('linked-hit')
        def outside = Files.write(Files.createDirectories(elsewhere.resolve('1.0')).resolve('linked-hit-1.0.jar'), jar)
        Files.writeString(outside.resolveSibling('linked-hit-1.0.jar.sha1'), sha1(jar))
        def foreign = Files.write(outside.resolveSibling("linked-hit-1.0.jar.${gone}.1.tmp"), new byte[10])
        Files.createDirectories(cacheRepo.resolve('resolver/validation'))
        Files.createSymbolicLink(cacheRepo.resolve('resolver/validation/linked-hit'), elsewhere)
        answer = { HttpExchange exchange -> send(exchange, 500, new byte[0]) }
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')

        when:
        new Dependency('resolver.validation', 'linked-hit', '1.0').resolve()

        then:
        requests.get() == 0
        Files.exists(foreign)
    }

    void "a redirect from #from to #to is #outcome"() {
        expect:
        MavenResolver.isFollowableRedirect(URI.create(from), URI.create(to)) == followed

        where:
        from                        | to                               || followed
        'https://mirror.example/a'  | 'https://cdn.example/a'          || true
        'https://mirror.example/a'  | 'http://mirror.example/a'        || false
        'http://mirror.example/a'   | 'https://mirror.example/a'       || false
        'http://mirror.example/a'   | 'http://mirror.example/b'        || false
        'https://mirror.example/a'  | 'https://cdn_example/a'          || false   // no valid host

        outcome = followed ? 'followed' : 'refused'
    }

    void "the mirror #mirrorUrl is #outcome"() {
        expect:
        (MavenResolver.problemWithMirror(URI.create(mirrorUrl)) == null) == accepted

        where:
        mirrorUrl                                        || accepted
        'https://repo.example/maven2/'                   || true
        'http://127.0.0.1:8081/maven2/'                  || true
        'http://127.1.2.3/maven2/'                       || true
        'http://localhost:8081/maven2/'                  || true
        'http://[::1]:8081/maven2/'                      || true
        'file:/srv/maven2/'                              || true
        'file:///srv/maven2/'                            || true
        'http://repo.example/maven2/'                    || false   // the network path could swap jar and checksum
        'http://10.0.0.1/maven2/'                        || false
        'http://localhost.example/maven2/'               || false
        'http://127.0.0.1.nip.io/maven2/'                || false   // a name is never looked up
        'ftp://repo.example/maven2/'                     || false
        'jar:file:/srv/repo.jar!/maven2/'                || false
        'https://user:secret@repo.example/maven2/'       || false   // credentials come from the environment
        'https://token@repo.example/maven2/'             || false
        'https://repo.example/maven2/?token=secret'      || false
        'https://repo.example/maven2/#part'              || false
        'https://repo_example/maven2/'                   || false
        'file://host/srv/maven2/'                        || false
        'repo.example/maven2/'                           || false

        outcome = accepted ? 'accepted' : 'refused'
    }

    void "a mirror #description is refused before anything is sent, and the message does not repeat the secret"() {
        given:
        System.setProperty(MavenResolver.PROP_RESOLVER_MIRROR, mirrorUrl.replace('PORT', "${mirror.address.port}"))
        answer = serving(jarBytes('refused-mirror'), [:])

        when:
        new Dependency('resolver.validation', "refused-mirror-${artifact}", '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains(expected)
        messagesOf(e).every { !it.contains('CANARY') }
        requests.get() == 0
        noFilesIn(cacheRepo)

        where:
        description                     | artifact   | mirrorUrl                                         || expected
        'with a password in its URL'    | 'password' | 'http://user:CANARY@127.0.0.1:PORT/maven2/'       || 'must not contain a user name or password'
        'with a token in its query'     | 'query'    | 'http://127.0.0.1:PORT/maven2/?token=CANARY'      || 'must not have a query'
        'whose URL does not parse'      | 'invalid'  | 'https://user:CANARY@repo example/maven2/'        || 'is not a valid URL'
        'on another machine over http'  | 'http'     | 'http://mirror.example/CANARY/'                   || 'must use https'
    }

    void "credentials go to the configured mirror, with every request"() {
        given:
        MavenResolver.environment = environment((MavenResolver.ENV_RESOLVER_MIRROR_USERNAME): 'tester',
                (MavenResolver.ENV_RESOLVER_MIRROR_PASSWORD): 's3cret')
        def jar = jarBytes('authenticated')
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        new Dependency('resolver.validation', 'authenticated', '1.0').resolve()

        then: 'the jar, the missing sha256 and the sha1 were all asked for with them'
        authorizations.size() == 3
        authorizations.every { it == 'Basic ' + 'tester:s3cret'.getBytes(StandardCharsets.UTF_8).encodeBase64() }
    }

    void "no credentials are sent when #description"() {
        given:
        MavenResolver.environment = environment(variables)
        def jar = jarBytes("anonymous-${artifact}")
        answer = serving(jar, [sha1: sha1(jar)])

        when:
        new Dependency('resolver.validation', "anonymous-${artifact}", '1.0').resolve()

        then:
        authorizations.size() == 3
        authorizations.every { it == null }

        where:
        description                     | artifact | variables
        'none are set'                  | 'unset'  | [:]
        'both are empty, as CI passes a secret it does not have' | 'empty' | [(MavenResolver.ENV_RESOLVER_MIRROR_USERNAME): '', (MavenResolver.ENV_RESOLVER_MIRROR_PASSWORD): '']
    }

    void "credentials without a configured mirror are refused instead of going to Maven Central"() {
        given:
        System.clearProperty(MavenResolver.PROP_RESOLVER_MIRROR)
        MavenResolver.environment = environment((MavenResolver.ENV_RESOLVER_MIRROR_USERNAME): 'tester',
                (MavenResolver.ENV_RESOLVER_MIRROR_PASSWORD): 's3cret')

        when:
        new Dependency('resolver.validation', 'credentials-for-central', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('never to https://repo1.maven.org/maven2/')
        noFilesIn(cacheRepo)
    }

    void "only #variable of the two credentials is an error"() {
        given:
        MavenResolver.environment = environment((variable): 'set')
        answer = serving(jarBytes('one-credential'), [:])

        when:
        new Dependency('resolver.validation', "one-credential-${variable}", '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('set both')
        requests.get() == 0
        noFilesIn(cacheRepo)

        where:
        variable << [MavenResolver.ENV_RESOLVER_MIRROR_USERNAME, MavenResolver.ENV_RESOLVER_MIRROR_PASSWORD]
    }

    void "a redirect to #description is refused without repeating its secrets"() {
        given:
        answer = { HttpExchange exchange ->
            send(exchange, 302, new byte[0], ['Location': location.replace('PORT', "${mirror.address.port}")])
        }

        when:
        new Dependency('resolver.validation', "redirect-secret-${artifact}", '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains(expected)
        messagesOf(e).every { !it.contains('CANARY') }
        noFilesIn(cacheRepo)

        where:
        description                       | artifact  | location                                                || expected
        'a URL with user info and query'  | 'userinfo'| 'http://user:CANARY@127.0.0.1:PORT/x?token=CANARY#CANARY' || 'only redirects from https to https'
        'a signed storage URL'            | 'signed'  | 'https://storage.example/x?X-Amz-Signature=CANARY'      || 'only redirects from https to https'
        'a location that does not parse'  | 'invalid' | 'https://storage example/x?token=CANARY'                 || 'invalid redirect location'
    }

    void "a mirror that #behavior is cut off after the download timeout"() {
        given:
        System.setProperty(MavenResolver.PROP_RESOLVER_DOWNLOAD_TIMEOUT, '1')
        answer = { HttpExchange exchange -> stalling.call(exchange, release) }

        when:
        long started = System.nanoTime()
        new Dependency('resolver.validation', "stalling-${artifact}", '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains('did not arrive within 1 s (lazyval.testkit.download-timeout)')
        TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - started) < 10
        and: 'what had arrived is deleted'
        noFilesIn(cacheRepo)

        where:
        behavior                             | artifact   | stalling
        'never answers'                      | 'silent'   | { HttpExchange exchange, CountDownLatch release -> release.await(30, TimeUnit.SECONDS) }
        'goes silent after the first bytes'  | 'stuck'    | { HttpExchange exchange, CountDownLatch release ->
            exchange.sendResponseHeaders(200, 1000)
            exchange.responseBody.write(new byte[10])
            exchange.responseBody.flush()
            release.await(30, TimeUnit.SECONDS)
        }
        'sends a byte now and then'          | 'trickle'  | { HttpExchange exchange, CountDownLatch release ->
            exchange.sendResponseHeaders(200, 1000)
            for (int i = 0; i < 1000 && !release.await(100, TimeUnit.MILLISECONDS); i++) {
                exchange.responseBody.write(0)
                exchange.responseBody.flush()
            }
        }
    }

    void "#property=#value is refused before anything is fetched"() {
        given:
        System.setProperty(property, value)
        answer = serving(jarBytes('bad-setting'), [:])

        when:
        new Dependency('resolver.validation', 'bad-setting', '1.0').resolve()

        then:
        def e = thrown(IllegalStateException)
        e.message.contains("${property} must be a positive whole number")
        requests.get() == 0

        where:
        [property, value] << [[MavenResolver.PROP_RESOLVER_DOWNLOAD_TIMEOUT, MavenResolver.PROP_RESOLVER_MAX_DOWNLOAD_SIZE],
                              ['0', '-5', 'ten', '1.5']].combinations()
    }

    void "a file: mirror is read from its directory"() {
        given: 'a directory laid out like a repository, with Maven\'s local repository out of the way'
        def jar = jarBytes('file-mirror')
        def placed = place(mavenRepo, 'resolver.validation', 'file-mirror', '1.0', jar)
        Files.writeString(placed.resolveSibling('file-mirror-1.0.jar.sha1'), sha1(jar))
        System.setProperty(MavenResolver.PROP_RESOLVER_MIRROR, mavenRepo.toUri().toString())
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')

        when:
        def resolved = new Dependency('resolver.validation', 'file-mirror', '1.0').resolve().first().toPath()

        then:
        resolved.startsWith(cacheRepo)
        Files.readAllBytes(resolved) == jar
    }

    void "temporary files of a killed JVM are deleted when the jar is downloaded again, and nothing else"() {
        given: 'a process id no process has, and our own'
        long gone = 999_999_999L
        assert ProcessHandle.of(gone).isEmpty()
        long running = ProcessHandle.current().pid()
        and: 'what a killed download leaves next to the jar, and files that are not its'
        def dir = Files.createDirectories(versionDir(cacheRepo, 'resolver.validation', 'leftovers', '1.0'))
        def leftJar = Files.write(dir.resolve("leftovers-1.0.jar.${gone}.123.tmp"), new byte[100])
        def leftSha1 = Files.write(dir.resolve("leftovers-1.0.jar.sha1.${gone}.456.tmp"), new byte[10])
        def inProgress = Files.write(dir.resolve("leftovers-1.0.jar.${running}.789.tmp"), new byte[100])
        def unrelated = Files.write(dir.resolve("notes.${gone}.1.tmp"), new byte[10])
        def victim = Files.writeString(mavenRepo.resolve('victim.txt'), 'precious user data')
        def link = Files.createSymbolicLink(dir.resolve("leftovers-1.0.jar.${gone}.999.tmp"), victim)
        and:
        def jar = jarBytes('leftovers')
        answer = serving(jar, [sha1: sha1(jar)])
        System.setProperty(MavenResolver.PROP_RESOLVER_MAVEN_LOCAL_REPO, '')

        when:
        new Dependency('resolver.validation', 'leftovers', '1.0').resolve()

        then:
        !Files.exists(leftJar)
        !Files.exists(leftSha1)
        and: 'a download that may still run, a file of someone else and a link are left alone'
        Files.exists(inProgress)
        Files.exists(unrelated)
        Files.isSymbolicLink(link)
        Files.readString(victim) == 'precious user data'
    }

    /** Serves {@code jar} and the given checksums by extension ({@code sha256}, {@code sha1}); anything else is a 404. */
    private static Closure<Void> serving(byte[] jar, Map<String, String> checksums) {
        return { HttpExchange exchange ->
            def path = exchange.requestURI.rawPath
            def checksum = checksums.find { extension, value -> path.endsWith(".jar.${extension}") }
            if (path.endsWith('.jar')) {
                send(exchange, 200, jar)
            } else if (checksum != null) {
                send(exchange, 200, checksum.value.getBytes(StandardCharsets.US_ASCII))
            } else {
                send(exchange, 404, new byte[0])
            }
        }
    }

    private static Path versionDir(Path repo, String groupId, String artifactId, String version) {
        repo.resolve(groupId.replace('.', '/')).resolve(artifactId).resolve(version)
    }

    private static Path place(Path repo, String groupId, String artifactId, String version, byte[] content) {
        def jar = versionDir(repo, groupId, artifactId, version).resolve("${artifactId}-${version}.jar")
        Files.createDirectories(jar.parent)
        Files.write(jar, content)
    }

    private static List<String> filesIn(Path dir) {
        if (!Files.isDirectory(dir)) {
            return []
        }
        Files.list(dir).withCloseable { stream -> stream.map { it.fileName.toString() }.toList() }
    }

    private static boolean noFilesIn(Path repo) {
        Files.walk(repo).withCloseable { stream -> stream.noneMatch { Files.isRegularFile(it) } }
    }

    private static boolean isReadableJar(File file) {
        try {
            new JarFile(file).withCloseable { it.entries().hasMoreElements() }
        } catch (IOException ignored) {
            false
        }
    }

    private static byte[] jarBytes(String marker) {
        def bytes = new ByteArrayOutputStream()
        def manifest = new Manifest()
        manifest.mainAttributes.put(Attributes.Name.MANIFEST_VERSION, '1.0')
        new JarOutputStream(bytes, manifest).withCloseable { jar ->
            jar.putNextEntry(new JarEntry('resolver/marker.txt'))
            jar.write(marker.getBytes(StandardCharsets.UTF_8))
            jar.closeEntry()
        }
        bytes.toByteArray()
    }

    private static String sha1(byte[] content) {
        MessageDigest.getInstance('SHA-1').digest(content).encodeHex().toString()
    }

    private static String sha256(byte[] content) {
        MessageDigest.getInstance('SHA-256').digest(content).encodeHex().toString()
    }

    private static void send(HttpExchange exchange, int status, byte[] body, Map<String, String> headers = [:]) {
        headers.each { name, value -> exchange.responseHeaders.add(name, value) }
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length)
        if (body.length > 0) {
            exchange.responseBody.withCloseable { it.write(body) }
        }
        exchange.close()
    }

    /** A cache and a Maven repository in {@code relation}, both inside the feature's two temporary directories. */
    private List<Path> repositories(String relation) {
        switch (relation) {
            case 'is':
                return [mavenRepo, mavenRepo]
            case 'lies inside':
                return [mavenRepo.resolve('lazyval-testkit'), mavenRepo]
            case 'contains':
                return [cacheRepo, Files.createDirectories(cacheRepo.resolve('repository'))]
            case 'links to':
                return [Files.createSymbolicLink(cacheRepo.resolve('alias'), mavenRepo), mavenRepo]
            default:
                throw new IllegalArgumentException(relation)
        }
    }

    /** The message of {@code e} and of everything it carries along: causes and suppressed exceptions. */
    private static List<String> messagesOf(Throwable e) {
        def messages = []
        def pending = [e] as LinkedList<Throwable>
        while (!pending.isEmpty()) {
            def current = pending.removeFirst()
            messages << current.toString()
            if (current.cause != null) {
                pending << current.cause
            }
            pending.addAll(current.suppressed)
        }
        messages
    }

    private static Function<String, String> environment(Map<String, String> variables) {
        return { String name -> variables[name] } as Function<String, String>
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key)
        } else {
            System.setProperty(key, value)
        }
    }
}
