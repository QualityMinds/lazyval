package scenarios.edge.`in`

import kotlin.Int
import kotlin.jvm.JvmStatic

/**
 * Java-facing access to KeywordValueClassPayload, whose payload is a Kotlin value class.
 *
 * Kotlin compiles a value class away: the payload accessor's JVM name carries a signature hash and the constructor is private in the bytecode, neither of which Java can name. These two functions are the way in, and they trade in the type the value class wraps, because that is all Java can see of it.
 *
 * `internal`, so it is callable from generated Java in this compilation without becoming part of the module's API.
 */
internal object KeywordValueClassPayloadJvmAccess {
  /**
   * Reads the unwrapped payload, which is all Java can see of Level.
   */
  @JvmStatic
  public fun `object`(instance: KeywordValueClassPayload): Int = instance.`object`.`val`

  /**
   * Rebuilds KeywordValueClassPayload from an unwrapped payload, re-wrapping through Level's own contract.
   */
  @JvmStatic
  public fun of(payload: Int): KeywordValueClassPayload = KeywordValueClassPayload(scenarios.edge.`in`.Level.`is`(payload))
}
