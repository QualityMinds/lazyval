package com.qualityminds.lazyval.integration.modulith.inventory

import com.qualityminds.lazyval.LazyvalConfiguration
import com.qualityminds.lazyval.integration.shared.Isbn
import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** Kotlin has no `package-info`, so this class carries the module's metadata. */
@PackageInfo
@ApplicationModule(allowedDependencies = ["order"])
@LazyvalConfiguration(externalTypes = [Isbn::class])
object ModuleMetadata
