package test

import jakarta.`annotation`.Generated
import kotlin.Int
import kotlin.String
import kotlin.jvm.JvmStatic
import scenarios.edge.KeywordFactory
import scenarios.edge.KeywordProperty
import scenarios.edge.`in`.KeywordValueClassPayload

@Generated("com.qualityminds.lazyval.ksp.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  public companion object {
    @JvmStatic
    public fun mapKeywordFactoryToString(type: KeywordFactory?): String? = type?.value

    @JvmStatic
    public fun mapStringToKeywordFactory(`value`: String?): KeywordFactory? = value?.let { KeywordFactory.`in`(it) }

    @JvmStatic
    public fun mapKeywordPropertyToString(type: KeywordProperty?): String? = type?.`when`

    @JvmStatic
    public fun mapStringToKeywordProperty(`value`: String?): KeywordProperty? = value?.let { KeywordProperty(it) }

    @JvmStatic
    public fun mapKeywordValueClassPayloadToInt(type: KeywordValueClassPayload): Int = type.`object`.`val`

    @JvmStatic
    public fun mapIntToKeywordValueClassPayload(`value`: Int): KeywordValueClassPayload = KeywordValueClassPayload(scenarios.edge.`in`.Level.`is`(value))
  }
}
