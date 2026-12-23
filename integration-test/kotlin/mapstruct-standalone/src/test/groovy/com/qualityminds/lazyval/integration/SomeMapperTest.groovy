package com.qualityminds.lazyval.integration

import com.qualityminds.lazyval.integration.shared.EMail
import com.qualityminds.lazyval.integration.shared.Quantity
import org.mapstruct.factory.Mappers
import spock.lang.Specification

import java.lang.classfile.ClassFile
import java.lang.classfile.instruction.InvokeInstruction
import java.time.LocalDate

class SomeMapperTest extends Specification {


    void "Mapper using Inheritance maps Domain -> DTO via LazyvalMapper"(){
        given:
        def mapper = Mappers.getMapper(SomeExtendingMapper)
        def some = new Some(new EMail("a@b.de"), Quantity.of(1), new FutureDate(LocalDate.now().plusDays(10)))

        when:
        def dto = mapper.toDto(some)

        then:
        dto.email == some.email.value
        dto.quantity == 1
        dto.date == some.date.date

        and: 'Bytecode shows that LazyvalMapper is really called'
        lazyvalMapperCalls(mapper, "toDto") == ["mapEMailToString", "mapQuantityToInt", "mapFutureDateToLocalDate"] as Set
    }

    void "Mapper using Inheritance maps DTO -> Domain via LazyvalMapper"(){
        given:
        def mapper = Mappers.getMapper(SomeExtendingMapper)
        def dto = new SomeDto(email: "a@b.de", quantity: 1, date: LocalDate.now().plusDays(10))

        when:
        def some = mapper.toDomain(dto)

        then:
        some.email == new EMail("a@b.de")
        some.quantity == Quantity.of(1)
        some.date == new FutureDate(LocalDate.now().plusDays(10))

        and: 'Bytecode shows that LazyvalMapper is really called'
        lazyvalMapperCalls(mapper, "toDomain") == ["mapStringToEMail", "mapIntToQuantity", "mapLocalDateToFutureDate"] as Set
    }

    void "Mapper with 'uses' maps Domain -> DTO via LazyvalMapper"(){
        given:
        def mapper = Mappers.getMapper(SomeUsingMapper)
        def some = new Some(new EMail("a@b.de"), Quantity.of(1), new FutureDate(LocalDate.now().plusDays(10)))

        when:
        def dto = mapper.toDto(some)

        then:
        dto.email == some.email.value
        dto.quantity == 1
        dto.date == some.date.date

        and: 'Bytecode shows that LazyvalMapper is really called'
        lazyvalMapperCalls(mapper, "toDto") == ["mapEMailToString", "mapQuantityToInt", "mapFutureDateToLocalDate"] as Set
    }

    void "Mapper with 'uses' maps DTO -> Domain via LazyvalMapper"(){
        given:
        def mapper = Mappers.getMapper(SomeUsingMapper)
        def dto = new SomeDto(email: "a@b.de", quantity: 1, date: LocalDate.now().plusDays(10))

        when:
        def some = mapper.toDomain(dto)

        then:
        some.email == new EMail("a@b.de")
        some.quantity == Quantity.of(1)
        some.date == new FutureDate(LocalDate.now().plusDays(10))

        and: 'Bytecode shows that LazyvalMapper is really called'
        lazyvalMapperCalls(mapper, "toDomain") == ["mapStringToEMail", "mapIntToQuantity", "mapLocalDateToFutureDate"] as Set
    }

    /**
     * Names of the LazyvalMapper methods invoked by the given method of the MapStruct implementation.
     * Read from the bytecode, because the mapped values alone do not tell which method converted them.
     */
    private static Set<String> lazyvalMapperCalls(Object mapper, String methodName) {
        def implementation = mapper.getClass()
        def bytecode = implementation.getResourceAsStream("${implementation.simpleName}.class").withCloseable { it.readAllBytes() }

        ClassFile.of().parse(bytecode).methods()
                .findAll { it.methodName().stringValue() == methodName }
                .collectMany { it.code().orElseThrow().elementList() }
                .findAll { it instanceof InvokeInstruction && it.owner().asInternalName() == LazyvalMapper.name.replace('.', '/') }
                .collect { it.name().stringValue() } as Set<String>
    }
}
