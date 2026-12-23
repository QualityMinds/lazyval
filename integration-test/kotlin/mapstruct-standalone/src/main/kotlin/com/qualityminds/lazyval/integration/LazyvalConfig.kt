package com.qualityminds.lazyval.integration

import com.qualityminds.lazyval.LazyvalConfiguration
import com.qualityminds.lazyval.integration.shared.EMail
import com.qualityminds.lazyval.integration.shared.Quantity

@LazyvalConfiguration(externalTypes = [EMail::class, Quantity::class])
object LazyvalConfig
