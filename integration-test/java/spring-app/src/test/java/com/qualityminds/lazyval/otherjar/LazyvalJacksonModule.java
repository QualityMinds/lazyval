package com.qualityminds.lazyval.otherjar;

import tools.jackson.core.JsonGenerator;
import tools.jackson.core.Version;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

/**
 * The Jackson 3 module of the other jar: named the way the generator names every module today, reduced to the
 * serializer of {@link Sku}.
 */
public class LazyvalJacksonModule extends SimpleModule {

    public LazyvalJacksonModule() {
        super("LazyvalJacksonModule", Version.unknownVersion());
        addSerializer(Sku.class, new StdSerializer<>(Sku.class) {
            @Override
            public void serialize(Sku value, JsonGenerator gen, SerializationContext provider) {
                gen.writeString(value.value());
            }
        });
    }
}
