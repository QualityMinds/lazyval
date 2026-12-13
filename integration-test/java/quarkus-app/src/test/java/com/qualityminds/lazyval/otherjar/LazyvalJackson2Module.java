package com.qualityminds.lazyval.otherjar;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.Version;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.StdSerializer;
import java.io.IOException;

/**
 * The Jackson 2 module of the other jar: named the way the generator names every Jackson 2 module today, reduced to
 * the serializer of {@link Sku}.
 */
public class LazyvalJackson2Module extends SimpleModule {

    public LazyvalJackson2Module() {
        super("LazyvalJackson2Module", Version.unknownVersion());
        addSerializer(Sku.class, new StdSerializer<>(Sku.class) {
            @Override
            public void serialize(Sku value, JsonGenerator gen, SerializerProvider provider) throws IOException {
                gen.writeString(value.value());
            }
        });
    }
}
