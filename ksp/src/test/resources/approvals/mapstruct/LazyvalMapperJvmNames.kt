package test

import jakarta.`annotation`.Generated
import kotlin.String
import kotlin.jvm.JvmStatic
import scenarios.edge.FactoryOnNamedCompanion
import scenarios.edge.FactoryWithRenamedJvmName
import scenarios.edge.FactoryWithoutJvmStatic
import scenarios.edge.InternalFactoryOnCompanion
import scenarios.edge.InternalFactoryWithJvmName
import scenarios.edge.PropertyWithRenamedJvmName

@Generated("com.qualityminds.lazyval.ksp.internal.codegen.MapstructGenerator")
public interface LazyvalMapper {
  public companion object {
    @JvmStatic
    public fun mapFactoryOnNamedCompanionToString(type: FactoryOnNamedCompanion?): String? = type?.value

    @JvmStatic
    public fun mapStringToFactoryOnNamedCompanion(`value`: String?): FactoryOnNamedCompanion? = value?.let { FactoryOnNamedCompanion.of(it) }

    @JvmStatic
    public fun mapFactoryWithRenamedJvmNameToString(type: FactoryWithRenamedJvmName?): String? = type?.value

    @JvmStatic
    public fun mapStringToFactoryWithRenamedJvmName(`value`: String?): FactoryWithRenamedJvmName? = value?.let { FactoryWithRenamedJvmName.of(it) }

    @JvmStatic
    public fun mapFactoryWithoutJvmStaticToString(type: FactoryWithoutJvmStatic?): String? = type?.value

    @JvmStatic
    public fun mapStringToFactoryWithoutJvmStatic(`value`: String?): FactoryWithoutJvmStatic? = value?.let { FactoryWithoutJvmStatic.of(it) }

    @JvmStatic
    public fun mapInternalFactoryOnCompanionToString(type: InternalFactoryOnCompanion?): String? = type?.value

    @JvmStatic
    public fun mapStringToInternalFactoryOnCompanion(`value`: String?): InternalFactoryOnCompanion? = value?.let { InternalFactoryOnCompanion.of(it) }

    @JvmStatic
    public fun mapInternalFactoryWithJvmNameToString(type: InternalFactoryWithJvmName?): String? = type?.value

    @JvmStatic
    public fun mapStringToInternalFactoryWithJvmName(`value`: String?): InternalFactoryWithJvmName? = value?.let { InternalFactoryWithJvmName.of(it) }

    @JvmStatic
    public fun mapPropertyWithRenamedJvmNameToString(type: PropertyWithRenamedJvmName?): String? = type?.value

    @JvmStatic
    public fun mapStringToPropertyWithRenamedJvmName(`value`: String?): PropertyWithRenamedJvmName? = value?.let { PropertyWithRenamedJvmName(it) }
  }
}
