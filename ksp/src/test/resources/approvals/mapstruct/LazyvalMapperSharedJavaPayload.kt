package test

import jakarta.`annotation`.Generated
import kotlin.Int
import kotlin.jvm.JvmStatic
import scenarios.shared.Points

@Generated("com.qualityminds.lazyval.ksp.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  public companion object {
    @JvmStatic
    public fun mapPointsToInteger(type: Points?): Int? = type?.getValue()

    @JvmStatic
    public fun mapIntegerToPoints(`value`: Int?): Points? = value?.let { Points.of(it) }
  }
}
