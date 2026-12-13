/**
 * Stand-ins for what Lazyval generates into another jar of the same application, e.g. the build module of a
 * second domain in a modulith (AI evaluation finding P5, GitHub issue "Evaluation: processor", label evaluation).
 * <p>
 * Each stand-in is shaped like today's generated code and reduced to one domain-primitive, {@link Sku}. The package
 * sits outside {@code com.qualityminds.lazyval.integration}, so the Spring Boot ITs never component-scan it, and
 * nothing here is listed in {@code META-INF/services}: only the evaluation specs combine it with this module's
 * generated code.
 */
package com.qualityminds.lazyval.otherjar;
