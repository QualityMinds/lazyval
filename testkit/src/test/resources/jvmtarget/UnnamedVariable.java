package jvmtarget;

/** Uses an unnamed variable, which Java 22 added: on an older target {@code _} is no identifier at all. */
public class UnnamedVariable {
    int count(Iterable<String> names) {
        int count = 0;
        for (String _ : names) {
            count++;
        }
        return count;
    }
}
