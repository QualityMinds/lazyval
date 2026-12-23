package com.qualityminds.lazyval.ksp.internal

import com.qualityminds.lazyval.naming.DotName
import spock.lang.Specification
import spock.lang.Title

@Title("Kotlin spelling of declared names")
class KotlinNamesSpec extends Specification {

    void "'#name' is spelled #expected"() {
        expect:
        KotlinNamesKt.toKotlinName(name) == expected

        where:
        name       || expected
        "amount"   || "amount"
        "größe_2"  || "größe_2"
        "_raw"     || "_raw"
        // soft keywords and modifiers are ordinary names
        "value"    || "value"
        "data"     || "data"
        "when"     || "`when`"
        "in"       || "`in`"
        "object"   || "`object`"
        // not a keyword, but not an identifier either
        "my value" || "`my value`"
        "2nd"      || "`2nd`"
        "__"       || "`__`"
    }

    void "every segment of a qualified name is escaped on its own"() {
        expect:
        KotlinNamesKt.toKotlinName(name) == expected

        where:
        name                                          || expected
        DotName.of("com.acme", "Ids", "ProductId")    || "com.acme.Ids.ProductId"
        DotName.of("com.acme.adapter.in", "Order")    || "com.acme.adapter.`in`.Order"
        DotName.of("", "Order")                       || "Order"
    }
}
