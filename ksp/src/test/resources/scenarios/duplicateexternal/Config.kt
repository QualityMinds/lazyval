package scenarios.duplicateexternal

import com.qualityminds.lazyval.LazyvalConfiguration
import scenarios.shared.Points

@LazyvalConfiguration(externalTypes = [Points::class, Points::class])
object Config
