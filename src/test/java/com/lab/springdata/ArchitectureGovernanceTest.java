package com.lab.springdata;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RestController;

@AnalyzeClasses(packages = "com.lab.springdata", importOptions = ImportOption.DoNotIncludeTests.class)
public class ArchitectureGovernanceTest {

    @ArchTest
    static final ArchRule semFieldInjection =
        noFields().should().beAnnotatedWith(Autowired.class)
            .because("Utilize injeção via construtor com campos final — testabilidade e imutabilidade garantidas.");

    @ArchTest
    static final ArchRule apiNaoDeveExporEntidades =
        noClasses()
            .that().resideInAPackage("..infrastructure.api..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure.persistence.entity..")
            .because("Controllers devem retornar apenas DTOs (record), nunca @Entity.");

    @ArchTest
    static final ArchRule applicationEDomainNaoDependemDeApi =
        noClasses()
            .that().resideInAnyPackage("..application..", "..domain..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure.api..")
            .because("Application e domain são camadas internas; dependências de UI criam acoplamento que impede reutilização.");

    @ArchTest
    static final ArchRule servicosDevemEstarNaApplicationLayer =
        classes()
            .that().haveSimpleNameEndingWith("Service")
            .should().resideInAPackage("..application..")
            .andShould().beAnnotatedWith(Service.class)
            .because("Services encapsulam casos de uso; devem residir na camada application e ser reconhecidos pelo Spring com @Service.");

    @ArchTest
    static final ArchRule controladoresDevemEstarNaApiLayer =
        classes()
            .that().haveSimpleNameEndingWith("Controller")
            .should().resideInAPackage("..infrastructure.api..")
            .andShould().beAnnotatedWith(RestController.class)
            .because("Controllers são adaptadores HTTP; devem residir em infrastructure.api e ser reconhecidos pelo Spring com @RestController.");

    @ArchTest
    static final ArchRule repositoriosDevemSerInterfaces =
        classes()
            .that().haveSimpleNameEndingWith("Repository")
            .should().beInterfaces()
            .because("Repositories são contratos Spring Data; implementações são geradas em tempo de execução — classes concretas indicam design incorreto.");

    @ArchTest
    static final ArchRule applicationNaoRetornaEntidades =
        methods()
            .that().areDeclaredInClassesThat().resideInAPackage("..application..")
            .and().arePublic()
            .should(new ArchCondition<JavaMethod>("não retornar tipos anotados com @Entity") {
                @Override
                public void check(JavaMethod method, ConditionEvents events) {
                    boolean returnsEntity = method.getRawReturnType().isAnnotatedWith(Entity.class);
                    if (returnsEntity) {
                        String msg = String.format("Método %s retorna @Entity %s — mapeie para DTO antes de expor.", method.getFullName(), method.getRawReturnType().getName());
                        events.add(SimpleConditionEvent.violated(method, msg));
                    }
                }
            })
            .because("Application layer não deve vazar @Entity — use DTOs/records como contrato de saída.");
}
