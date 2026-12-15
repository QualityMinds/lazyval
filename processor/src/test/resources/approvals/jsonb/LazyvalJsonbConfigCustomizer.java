package test;

import io.quarkus.jsonb.JsonbConfigCustomizer;
import jakarta.inject.Singleton;
import jakarta.json.bind.JsonbConfig;
import javax.annotation.processing.Generated;

/**
 * Applies {@link LazyvalJsonbAdapters#adapters()} to the {@code JsonbConfig} of Quarkus.
 */
@Generated("com.qualityminds.lazyval.processor.internal.codegen.JsonbGenerator")
@Singleton
public class LazyvalJsonbConfigCustomizer implements JsonbConfigCustomizer {
  @Override
  public void customize(JsonbConfig jsonbConfig) {
    jsonbConfig.withAdapters(LazyvalJsonbAdapters.adapters());
  }
}
