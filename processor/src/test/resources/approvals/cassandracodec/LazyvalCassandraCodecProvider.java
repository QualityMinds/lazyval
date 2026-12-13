package test.boundary.persistence.cassandra;

import com.datastax.oss.driver.api.core.type.codec.TypeCodec;
import com.datastax.oss.quarkus.runtime.api.config.CassandraCodecProvider;
import javax.annotation.processing.Generated;

/**
 * Hands {@link LazyvalCassandraCodecs#all()} to the Cassandra-Quarkus extension, which registers the codecs with its session.
 */
@Generated("com.qualityminds.lazyval.processor.internal.codegen.cassandra.CassandraCodecGenerator")
public final class LazyvalCassandraCodecProvider {
  private LazyvalCassandraCodecProvider() {
  }

  @CassandraCodecProvider
  public static TypeCodec<?>[] codecs() {
    return LazyvalCassandraCodecs.all();
  }
}
