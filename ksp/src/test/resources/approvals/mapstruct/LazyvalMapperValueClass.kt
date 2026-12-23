package test

import jakarta.`annotation`.Generated
import kotlin.Int
import kotlin.jvm.JvmStatic
import scenarios.edge.ValueClassFactoryPreferred

@Generated("com.qualityminds.lazyval.ksp.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  public companion object {
    @JvmStatic
    public fun mapValueClassFactoryPreferredToInt(type: ValueClassFactoryPreferred): Int = type.score.points

    @JvmStatic
    public fun mapIntToValueClassFactoryPreferred(`value`: Int): ValueClassFactoryPreferred = ValueClassFactoryPreferred(scenarios.edge.Score.of(value))
  }
}
