package com.qualityminds.lazyval.otherjar;

import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.mongodb.core.convert.MongoCustomConversions;
import org.springframework.data.redis.core.convert.RedisCustomConversions;

/**
 * The Spring Data configuration of the other jar, as the generator emits it today for a module using MongoDB and
 * Redis: the same class name, the same bean names and the same conditions, reduced to the converters of {@link Sku}.
 */
@Configuration
public class LazyvalSpringDataConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public MongoCustomConversions mongoCustomConversions() {
        List<Converter<?, ?>> converters = List.of(
                new SkuReadConverter(),
                new SkuWriteConverter()
        );
        return new MongoCustomConversions(converters);
    }

    /** Generated for Redis; the generated body only matters once a {@code RedisMappingContext} exists. */
    @Bean
    public static BeanPostProcessor lazyvalRedisSimpleTypes(ObjectProvider<RedisCustomConversions> conversions) {
        return new BeanPostProcessor() {
        };
    }

    @ReadingConverter
    private static final class SkuReadConverter implements Converter<String, Sku> {
        @Override
        public Sku convert(String source) {
            return new Sku(source);
        }
    }

    @WritingConverter
    private static final class SkuWriteConverter implements Converter<Sku, String> {
        @Override
        public String convert(Sku source) {
            return source.value();
        }
    }
}
