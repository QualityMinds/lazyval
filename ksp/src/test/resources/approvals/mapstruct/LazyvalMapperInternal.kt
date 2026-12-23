package test

import jakarta.`annotation`.Generated
import kotlin.String
import kotlin.jvm.JvmStatic
import scenarios.edge.InternalDomainPrimitive
import scenarios.kotlin.Isbn

@Generated("com.qualityminds.lazyval.ksp.internal.codegen.MapstructGenerator")
internal interface LazyvalMapper {
  public companion object {
    @JvmStatic
    public fun mapInternalDomainPrimitiveToString(type: InternalDomainPrimitive?): String? = type?.value

    @JvmStatic
    public fun mapStringToInternalDomainPrimitive(`value`: String?): InternalDomainPrimitive? = value?.let { InternalDomainPrimitive(it) }

    @JvmStatic
    public fun mapIsbnToString(type: Isbn?): String? = type?.value

    @JvmStatic
    public fun mapStringToIsbn(`value`: String?): Isbn? = value?.let { Isbn.parse(it) }
  }
}
