package test

import com.fasterxml.jackson.databind.ObjectMapper
import io.quarkus.jackson.ObjectMapperCustomizer
import jakarta.inject.Singleton

/**
 * Registers [LazyvalJackson2Module] with the `ObjectMapper` of Quarkus.
 */
@Singleton
public class LazyvalJackson2ModuleCustomizer : ObjectMapperCustomizer {
  override fun customize(objectMapper: ObjectMapper) {
    objectMapper.registerModule(LazyvalJackson2Module())
  }
}
