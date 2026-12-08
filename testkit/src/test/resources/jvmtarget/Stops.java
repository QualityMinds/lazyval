package jvmtarget;

/** Compiles only against the API of JDK 21 or later, which added {@link java.util.SequencedCollection}. */
public record Stops(java.util.SequencedCollection<String> names) {
}
