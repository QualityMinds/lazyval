package test;

import scenarios.evaluation.p5.kernel.Sku;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.Version;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

/**
 * What Lazyval generated for the shared kernel with {@code lazyval.generators.basePackage=test} (the Testkit's
 * default), reduced to the serializer of its one domain-primitive. Part of the kernel's jar.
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
