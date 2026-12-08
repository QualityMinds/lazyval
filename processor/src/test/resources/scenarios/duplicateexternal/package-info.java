// declares the external-types twice which produces a warning
@LazyvalConfiguration(externalTypes = {Points.class, Points.class})
package scenarios.duplicateexternal;

import com.qualityminds.lazyval.LazyvalConfiguration;
import scenarios.shared.Points;
