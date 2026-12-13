package com.qualityminds.lazyval.integration.modulith.order

import com.qualityminds.lazyval.LazyvalConfiguration
import com.qualityminds.lazyval.integration.shared.EMail
import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.integration.shared.Quantity
import org.springframework.modulith.ApplicationModule
import org.springframework.modulith.PackageInfo

/** Kotlin has no `package-info`, so this class carries the module's metadata. */
@PackageInfo
@ApplicationModule(allowedDependencies = [])
@LazyvalConfiguration(externalTypes = [EMail::class, Isbn::class, Quantity::class])
object ModuleMetadata
