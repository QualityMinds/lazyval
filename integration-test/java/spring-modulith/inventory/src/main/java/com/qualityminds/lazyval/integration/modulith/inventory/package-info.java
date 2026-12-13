@ApplicationModule(allowedDependencies = {"order"})
@LazyvalConfiguration(externalTypes = Isbn.class)
package com.qualityminds.lazyval.integration.modulith.inventory;

import com.qualityminds.lazyval.LazyvalConfiguration;
import com.qualityminds.lazyval.integration.shared.Isbn;
import org.springframework.modulith.ApplicationModule;