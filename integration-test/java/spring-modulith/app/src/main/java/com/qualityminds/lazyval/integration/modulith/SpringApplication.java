package com.qualityminds.lazyval.integration.modulith;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.modulith.Modulith;

@Modulith
@SpringBootApplication
public class SpringApplication {

    public static void main(String[] args) {
        org.springframework.boot.SpringApplication.run(SpringApplication.class, args);
//        ApplicationModules.of(
//                SpringApplication.class,
//                JavaClass.Predicates.resideInAPackage("com.qualityminds.lazyval.integration.modulith"))
//                .verify();
    }
}
