@ApplicationModule
@LazyvalConfiguration(externalTypes = {EMail.class, Isbn.class, Quantity.class})
package com.qualityminds.lazyval.integration.modulith.order;

import com.qualityminds.lazyval.LazyvalConfiguration;
import com.qualityminds.lazyval.integration.shared.EMail;
import com.qualityminds.lazyval.integration.shared.Isbn;
import com.qualityminds.lazyval.integration.shared.Quantity;
import org.springframework.modulith.ApplicationModule;