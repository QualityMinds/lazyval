package test

import io.quarkus.jsonb.JsonbConfigCustomizer
import jakarta.`annotation`.Generated
import jakarta.inject.Singleton
import jakarta.json.bind.JsonbConfig

/**
 * Applies [LazyvalJsonbAdapters.adapters] to the `JsonbConfig` of Quarkus.
 */
@Generated("com.qualityminds.lazyval.ksp.internal.codegen.JsonbGenerator")
@Singleton
public class LazyvalJsonbConfigCustomizer : JsonbConfigCustomizer {
  override fun customize(jsonbConfig: JsonbConfig) {
    jsonbConfig.withAdapters(*LazyvalJsonbAdapters.adapters())
  }
}
