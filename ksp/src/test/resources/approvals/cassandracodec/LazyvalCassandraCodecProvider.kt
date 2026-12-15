package test.boundary.persistence.cassandra

import com.datastax.oss.driver.api.core.type.codec.TypeCodec
import com.datastax.oss.quarkus.runtime.api.config.CassandraCodecProvider
import jakarta.`annotation`.Generated
import kotlin.Array
import kotlin.jvm.JvmStatic

/**
 * Hands [LazyvalCassandraCodecs.all] to the Cassandra-Quarkus extension, which registers the codecs with its session.
 */
@Generated("com.qualityminds.lazyval.ksp.internal.codegen.cassandra.CassandraCodecGenerator")
public object LazyvalCassandraCodecProvider {
  @JvmStatic
  @CassandraCodecProvider
  public fun codecs(): Array<TypeCodec<*>> = LazyvalCassandraCodecs.all()
}
