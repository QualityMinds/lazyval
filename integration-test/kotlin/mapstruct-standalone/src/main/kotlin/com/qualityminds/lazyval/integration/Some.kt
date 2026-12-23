package com.qualityminds.lazyval.integration

import com.qualityminds.lazyval.integration.shared.EMail
import com.qualityminds.lazyval.integration.shared.Quantity

internal data class Some(val email: EMail, val quantity: Quantity, val date: FutureDate)
