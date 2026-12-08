package jvmtarget

/** kotlinc accepts a JVM record only with -jvm-target 16 or later, so this needs the baseline to reach it. */
@JvmRecord
data class RecordEmail(val value: String)
