package com.ridealert;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

class ArchitectureTest {

    private final JavaClasses classes = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.ridealert");

    @Test
    void noFieldInjectionAllowed() {
        noFields()
                .should().beAnnotatedWith(Autowired.class)
                .because("Use constructor injection for immutability and testability.")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void controllersMustNotDependDirectlyOnRepositories() {
        noClasses()
                .that().areAnnotatedWith(RestController.class)
                .should().dependOnClassesThat().areAssignableTo(Repository.class)
                .because("Controllers must delegate to application services.")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void domainLayerMustNotDependOnWebOrWebSocket() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat().resideInAnyPackage(
                        "org.springframework.web..",
                        "org.springframework.messaging..",
                        "..api.."
                )
                .because("Domain logic must remain decoupled from transport layers.")
                .allowEmptyShould(true)
                .check(classes);
    }

    @Test
    void restControllersMustResideInApiPackages() {
        classes()
                .that().areAnnotatedWith(RestController.class)
                .should().resideInAPackage("..api..")
                .allowEmptyShould(true)
                .check(classes);
    }
}
