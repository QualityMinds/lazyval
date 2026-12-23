package com.qualityminds.lazyval.ksp.internal

import com.qualityminds.lazyval.ksp.spi.JavaAccessShim
import com.qualityminds.lazyval.naming.DotName
import com.qualityminds.lazyval.naming.Payload
import spock.lang.Specification
import spock.lang.Title
import spock.lang.Unroll

/**
 * Unit tests for the expressions generated code uses to read a payload and rebuild it.
 *
 * The KSP integration tests still own the wiring — which member is the accessor, what its bytecode
 * name is, whether a payload is a value class — and they check these expressions only as they appear
 * in a compiled file. Here they are checked as what they are: string assembly over a plan of names,
 * so every branch and every nesting order can be enumerated without a compiler.
 *
 * A plan built by Lazyval never has an unwrapping chain without a shim, or the other way round; both
 * mean "value class payload". The two are set separately here so each branch can be reached alone.
 */
@Title("KSP payload access paths")
class AccessPlanSpec extends Specification {

    // ---- Kotlin: reading the payload ----------------------------------------------------

    void "a property payload is read as a property, an accessor payload as a call"() {
        expect:
        plan(kotlinAccessor: accessor).kotlinRead("order").asSource() == expected

        where:
        accessor  || expected
        "money"   || "order.money"
        "money()" || "order.money()"
    }

    @Unroll
    void "an unwrapping chain of #steps.size() level(s) is read outermost-first"() {
        expect:
        plan(kotlinAccessor: "value", unwrapping: steps).kotlinRead("order").asSource() == expected

        where:
        steps                                        || expected
        []                                           || "order.value"
        [property("amount")]                         || "order.value.amount"
        [property("amount"), conversion("toLong")]   || "order.value.amount.toLong()"
        [property("outer"), property("inner"),
         conversion("toLong")]                       || "order.value.outer.inner.toLong()"
    }

    void "a null-safe read of a payload carried as declared is a plain safe call"() {
        expect:
        plan(kotlinAccessor: "money").kotlinReadOrNull("order").asSource() == "order?.money"
    }

    void "a null-safe read of an unwrapped payload moves the chain inside a let"() {
        expect: 'a safe call would only guard the first hop and dereference the rest'
        plan(kotlinAccessor: "money", unwrapping: [property("amount")])
                .kotlinReadOrNull("order").asSource() == "order?.let { it.money.amount }"
    }

    // ---- Kotlin: rebuilding the domain-primitive ----------------------------------------

    void "rebuilding calls the factory where there is one, the constructor otherwise"() {
        expect:
        plan(kotlinFactory: factory).kotlinCreate("value").asSource() == expected

        where:
        factory || expected
        null    || "com.acme.Order(value)"
        "of"    || "com.acme.Order.of(value)"
    }

    void "a rebuild is spelled qualified, so raw statement text carries its own resolution"() {
        given: 'KotlinPoet imports only what it is handed as %T; interpolated text hands it nothing'
        def nested = DotName.of("com.acme.order", "Ids", "ProductId")

        expect: 'a nested spelling would compile only where the file names the type for some other reason'
        plan(name: nested).kotlinCreate("value").asSource() ==
                "com.acme.order.Ids.ProductId(value)"

        and: 'through the factory, and through the let the nullable form wraps it in'
        plan(name: nested, kotlinFactory: "of").kotlinCreateOrNull("dbValue").asSource() ==
                "dbValue?.let { com.acme.order.Ids.ProductId.of(it) }"

        and: 'the unwrapping chain already spelled its wrappers this way, so one expression agrees with itself'
        plan(name: nested, unwrapping: [property("amount", "com.acme.Amount")])
                .kotlinCreate("raw").asSource() ==
                "com.acme.order.Ids.ProductId(com.acme.Amount(raw))"
    }

    void "a package named after a Kotlin keyword is escaped in Kotlin, but not in Java"() {
        given:
        def inbound = plan(name: DotName.of("com.acme.adapter.in", "Order"))

        expect:
        inbound.kotlinCreate("value").asSource() == "com.acme.adapter.`in`.Order(value)"
        inbound.javaCreate("value").asSource() == "new com.acme.adapter.in.Order(value)"

        and: 'KotlinPoet escapes the types it is handed itself'
        inbound.kotlinCreate("value").asFormat('%T').types*.canonicalName() == ["com.acme.adapter.in.Order"]
    }

    void "reading peels the chain outermost-first and rebuilding assembles it innermost-first"() {
        given:
        def chain = plan(
                kotlinAccessor: "value",
                unwrapping: [property("outer", "com.acme.Outer"), conversion("toLong", "toULong")])

        expect:
        chain.kotlinRead("order").asSource() == "order.value.outer.toLong()"

        and: 'the same two steps, in the mirrored order'
        chain.kotlinCreate("raw").asSource() == "com.acme.Order(com.acme.Outer(raw.toULong()))"
    }

    void "a rebuild is nullable exactly where the factory it calls answers null"() {
        expect: 'createOrNull aside, a generator typing the result of create has to know'
        plan(kotlinFactory: "ofNullable", returnsNullable: true).kotlinCreateIsNullable
        !plan(kotlinFactory: "of").kotlinCreateIsNullable

        and: 'a constructor cannot yield null, which is why one taking the payload as nullable is refused'
        !plan().kotlinCreateIsNullable
    }

    void "a null-safe rebuild is a let in either case, unwrapped or not"() {
        expect: 'Kotlin has no safe-call form for handing a nullable to a constructor'
        plan(unwrapping: steps).kotlinCreateOrNull("dbValue").asSource() == expected

        where:
        steps                                     || expected
        []                                        || "dbValue?.let { com.acme.Order(it) }"
        [property("amount", "com.acme.Amount")]   || "dbValue?.let { com.acme.Order(com.acme.Amount(it)) }"
    }

    // ---- Java ---------------------------------------------------------------------------

    void "Java reads through the bytecode accessor name"() {
        expect: '@JvmName and internal both move it away from the Kotlin declaration'
        plan(javaAccessorName: "getMoney\$lazyval").javaRead("order").asSource() ==
                "order.getMoney\$lazyval()"
    }

    void "Java reads through the shim when Kotlin left it no name to call"() {
        expect:
        plan(shim: shim()).javaRead("order").asSource() == "com.acme.OrderJvmAccess.read(order)"
    }

    void "Java rebuilds through #route"() {
        expect:
        plan(javaFactoryPath: factoryPath, shim: accessShim).javaCreate("value").asSource() == expected

        where:
        route             | factoryPath     | accessShim || expected
        "the constructor" | null            | null       || "new com.acme.Order(value)"
        "a JvmStatic factory" | "of"        | null       || "com.acme.Order.of(value)"
        "a companion factory" | "Companion.of" | null    || "com.acme.Order.Companion.of(value)"
        "the shim"        | null            | shim()     || "com.acme.OrderJvmAccess.create(value)"
    }

    void "Java rebuilds a boxed primitive payload unboxed through #route, so it binds to what Lazyval matched"() {
        expect: 'passed boxed, the value would bind to an overload for the boxed type, such as of(Int?)'
        plan(javaFactoryPath: factoryPath, shim: accessShim, javaPrimitive: Payload.Kind.INT)
                .javaCreateFromBoxed("boxed").asSource() == expected

        where:
        route                 | factoryPath | accessShim || expected
        "the constructor"     | null        | null       || "new com.acme.Order((int) boxed)"
        "a JvmStatic factory" | "of"        | null       || "com.acme.Order.of((int) boxed)"
        "the shim"            | null        | shim()     || "com.acme.OrderJvmAccess.create((int) boxed)"
    }

    void "Java rebuilds a boxed reference payload exactly as javaCreate does, so a caller need not branch"() {
        expect:
        plan(javaFactoryPath: "of").javaCreateFromBoxed("value").asSource() ==
                plan(javaFactoryPath: "of").javaCreate("value").asSource()
    }

    // ---- separating the type names from the text ----------------------------------------

    void "the types an expression names come back separately, in the order they appear"() {
        when: 'a generator that manages its own imports asks for a slot instead'
        def formatted = plan(shim: shim()).javaCreate("value").asFormat('$T')

        then:
        formatted.format == '$T.create(value)'
        formatted.types*.canonicalName() == ["com.acme.OrderJvmAccess"]
    }

    void "a slot stands where the type does, so the constructor keyword stays in front of it"() {
        expect:
        plan().javaCreate("value").asFormat('$T').format == 'new $T(value)'
    }

    void "no type is named when Java can read the payload directly"() {
        when:
        def formatted = plan().javaRead("order").asFormat('$T')

        then:
        formatted.format == "order.getValue()"
        formatted.types.isEmpty()
    }

    void "a Kotlin expression names its type too, so KotlinPoet can import it"() {
        when: 'asSource() spells it out in full; %T lets KotlinPoet shorten it and add the import'
        def formatted = plan(name: DotName.of("com.acme.order", "Ids", "ProductId"))
                .kotlinCreate("value").asFormat('%T')

        then:
        formatted.format == '%T(value)'
        formatted.types*.canonicalName() == ["com.acme.order.Ids.ProductId"]
    }

    void "splicing an expression into another keeps the inner one's type separable"() {
        when: 'the rebuild sits inside a let, and the type sits inside the rebuild'
        def formatted = plan().kotlinCreateOrNull("dbValue").asFormat('%T')

        then:
        formatted.format == 'dbValue?.let { %T(it) }'
        formatted.types*.canonicalName() == ["com.acme.Order"]
    }

    void "toString is the source spelling, so an expression drops into a template"() {
        expect:
        "return ${plan().kotlinRead("order")}" == "return order.value"
    }

    // ---- helpers ------------------------------------------------------------------------

    /**
     * A factory is named by whichever of its two spellings a test cares about; the other one defaults to the
     * same name, as it is for a {@code @JvmStatic} factory.
     */
    private static AccessPlan plan(Map opts = [:]) {
        def factory = (opts.kotlinFactory ?: opts.javaFactoryPath) as String
        def creator = factory == null
                ? Creator.Constructor.INSTANCE
                : new Creator.Factory((opts.kotlinFactory ?: factory) as String,
                (opts.javaFactoryPath ?: factory) as String, (opts.returnsNullable ?: false) as boolean)
        new AccessPlan(
                (opts.name ?: DotName.of("com.acme", "Order")) as DotName,
                (opts.kotlinAccessor ?: "value") as String,
                creator,
                (opts.javaAccessorName ?: "getValue") as String,
                (opts.unwrapping ?: []) as List<UnwrapStep>,
                opts.shim as JavaAccessShim,
                opts.javaPrimitive as Payload.Kind)
    }

    private static UnwrapStep property(String name, String builder = "com.acme.Wrapper") {
        new UnwrapStep.Property(name, builder)
    }

    private static UnwrapStep conversion(String toUnderlying, String toWrapper = "toUWhatever") {
        new UnwrapStep.Conversion(toUnderlying, toWrapper)
    }

    private static JavaAccessShim shim() {
        new JavaAccessShim(DotName.of("com.acme", "OrderJvmAccess"), "read", "create")
    }
}
