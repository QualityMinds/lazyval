package jvmtarget

/** Compiles only against the API of JDK 21 or later, which added [java.util.SequencedCollection]. */
data class Stops(val names: java.util.SequencedCollection<String>)
