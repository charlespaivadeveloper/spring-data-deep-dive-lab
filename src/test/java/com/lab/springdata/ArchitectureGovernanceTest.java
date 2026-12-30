package com.lab.springdata;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.beans.factory.annotation.Autowired;

@AnalyzeClasses(packages = "com.lab.springdata", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureGovernanceTest {

    @ArchTest
    static final ArchRule semFieldInjection =
        noFields().should().beAnnotatedWith(Autowired.class)
            .because("SOLID: utilize injeção via construtor com campos final.");

    @ArchTest
    static final ArchRule apiNaoDeveExporEntidades =
        noClasses()
            .that().resideInAPackage("..infrastructure.api..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure.persistence.entity..")
            .because("Controllers devem retornar apenas DTOs (record), nunca @Entity.");
}
