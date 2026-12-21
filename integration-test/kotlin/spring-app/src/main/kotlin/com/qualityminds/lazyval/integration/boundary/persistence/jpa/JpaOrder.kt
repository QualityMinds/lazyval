package com.qualityminds.lazyval.integration.boundary.persistence.jpa

import com.qualityminds.lazyval.integration.domain.OrderDate
import com.qualityminds.lazyval.integration.shared.CouponCode
import com.qualityminds.lazyval.integration.shared.EMail
import com.qualityminds.lazyval.integration.shared.Isbn
import com.qualityminds.lazyval.integration.shared.Quantity
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.*

@Table(name = "orders")
@Entity
internal class JpaOrder constructor(
    @Id var id: UUID,
    var isbn: Isbn,
    var quantity: Quantity,
    var email: EMail,
    var currency: Currency,
    var orderDate: OrderDate,
    var couponCode: CouponCode? = null
){
}