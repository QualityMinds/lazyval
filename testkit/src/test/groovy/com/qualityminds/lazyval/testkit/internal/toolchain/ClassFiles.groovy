package com.qualityminds.lazyval.testkit.internal.toolchain

import java.nio.file.Files
import java.nio.file.Path

/** Reads the class-file version, the observable of a compiler's JVM target. */
final class ClassFiles {

    private ClassFiles() {
    }

    /** The major version in the header of the given class file: magic (4 bytes), minor (2), major (2). */
    static int majorVersion(Path classFile) {
        def bytes = Files.readAllBytes(classFile)
        ((bytes[6] & 0xFF) << 8) | (bytes[7] & 0xFF)
    }

    /** The major version a compiler writes for the given Java feature version, e.g. 61 for 17. */
    static int majorVersionOf(int javaVersion) {
        44 + javaVersion
    }
}
