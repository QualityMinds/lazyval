package test;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkus.jackson.ObjectMapperCustomizer;
import jakarta.inject.Singleton;
import javax.annotation.processing.Generated;

/**
 * Registers {@link LazyvalJackson2Module} with the {@code ObjectMapper} of Quarkus.
 */
@Generated("com.qualityminds.lazyval.processor.internal.codegen.jackson.Jackson2Generator")
@Singleton
public class LazyvalJackson2ModuleCustomizer implements ObjectMapperCustomizer {
  @Override
  public void customize(ObjectMapper objectMapper) {
    objectMapper.registerModule(new LazyvalJackson2Module());
  }
}
