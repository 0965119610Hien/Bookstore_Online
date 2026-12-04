package com.bookstore.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Chỉ nhắm vào package của module (com.bookstore..), để "..web.." không khớp nhầm
 * org.springframework.web mà infrastructure/application được phép dùng.
 */
@AnalyzeClasses(packages = "com.bookstore", importOptions = ImportOption.DoNotIncludeTests.class)
class LayerRulesTest {

    @ArchTest
    static final ArchRule domain_does_not_depend_on_framework =
            noClasses().that().resideInAPackage("com.bookstore..domain..")
                    .should().dependOnClassesThat().resideInAnyPackage(
                            "org.springframework..", "jakarta.persistence..", "com.fasterxml.jackson..");

    @ArchTest
    static final ArchRule application_does_not_depend_on_infrastructure_or_web =
            noClasses().that().resideInAPackage("com.bookstore..application..")
                    .should().dependOnClassesThat().resideInAnyPackage("com.bookstore..infrastructure..", "com.bookstore..web..");

    @ArchTest
    static final ArchRule web_does_not_depend_on_domain =
            noClasses().that().resideInAPackage("com.bookstore..web..")
                    .should().dependOnClassesThat().resideInAPackage("com.bookstore..domain..");

    @ArchTest
    static final ArchRule infrastructure_does_not_depend_on_web =
            noClasses().that().resideInAPackage("com.bookstore..infrastructure..")
                    .should().dependOnClassesThat().resideInAPackage("com.bookstore..web..");
}
