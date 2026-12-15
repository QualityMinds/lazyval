package com.qualityminds.lazyval.ksp.internal.codegen

import com.google.devtools.ksp.getVisibility
import com.google.devtools.ksp.symbol.KSDeclaration
import com.google.devtools.ksp.symbol.Visibility
import com.qualityminds.lazyval.ksp.spi.ValidatedKspGeneratorElement
import com.squareup.kotlinpoet.FunSpec
import com.squareup.kotlinpoet.KModifier
import com.squareup.kotlinpoet.PropertySpec
import com.squareup.kotlinpoet.TypeSpec

// Generated declarations exposing a domain-primitive are internal for an internal one, as a public declaration
// can't expose an internal type. Internal declarations are public in the bytecode, so frameworks finding them
// by reflection or through a ServiceLoader file still do.

/**
 * Makes an accessor `internal` when the domain-primitive, or a class enclosing it, is: a public function can't
 * expose an internal type.
 */
internal fun FunSpec.Builder.visibleAs(element: ValidatedKspGeneratorElement): FunSpec.Builder = apply {
    if (isInternal(element)) addModifiers(KModifier.INTERNAL)
}

/**
 * Makes a property `internal` when the domain-primitive, or a class enclosing it, is: a public property can't expose
 * an internal type.
 */
internal fun PropertySpec.Builder.visibleAs(element: ValidatedKspGeneratorElement): PropertySpec.Builder = apply {
    if (isInternal(element)) addModifiers(KModifier.INTERNAL)
}

/**
 * Makes a class `internal` when the domain-primitive, or a class enclosing it, is: a public class can't expose an
 * internal type in its supertypes or its members.
 */
internal fun TypeSpec.Builder.visibleAs(element: ValidatedKspGeneratorElement): TypeSpec.Builder = apply {
    if (isInternal(element)) addModifiers(KModifier.INTERNAL)
}

private fun isInternal(element: ValidatedKspGeneratorElement): Boolean =
    generateSequence<KSDeclaration>(element.element) { it.parentDeclaration }
        .any { it.getVisibility() == Visibility.INTERNAL }
