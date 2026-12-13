package com.qualityminds.lazyval.integration.modulith

import org.springframework.boot.test.context.SpringBootTest
import spock.lang.Specification

@SpringBootTest
class ModulithSpec extends Specification {


    void "application boots"(){
        expect:
        true
    }

}