package app.subul;

import static com.tngtech.archunit.base.DescribedPredicate.describe;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * The onion, checked on every build. Dependencies point inward only:
 * <pre>
 *   web, infrastructure  (adapters: HTTP in; database, YouTube, tokens out)
 *        -> application  (use cases + the ports they need)
 *             -> domain  (records and rules, plain Java)
 * </pre>
 * A rule that fails here names the class and the dependency; fix the code, not the rule (doc 25 says how).
 */
@AnalyzeClasses(packages = "app.subul", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    private static final String DOMAIN = "app.subul.domain..";
    private static final String APPLICATION = "app.subul.application..";
    private static final String INFRASTRUCTURE = "app.subul.infrastructure..";
    private static final String WEB = "app.subul.web..";

    @ArchTest
    static final ArchRule domainIsPlainJava = classes().that().resideInAPackage(DOMAIN)
            .should().onlyDependOnClassesThat().resideInAnyPackage(DOMAIN, "java..")
            .because("the domain is the center: no Spring, no database, no HTTP, no outer ring");

    @ArchTest
    static final ArchRule applicationDependsOnlyOnTheDomain = classes().that().resideInAPackage(APPLICATION)
            .should().onlyDependOnClassesThat().resideInAnyPackage(APPLICATION, DOMAIN, "java..",
                    // Spring may only mark beans, transactions and settings here:
                    "org.springframework.stereotype..",
                    "org.springframework.transaction.annotation..",
                    "org.springframework.boot.context.properties..")
            .because("use cases talk to the outside only through their own ports");

    @ArchTest
    static final ArchRule infrastructureDoesNotKnowTheWeb = noClasses().that().resideInAPackage(INFRASTRUCTURE)
            .should().dependOnClassesThat().resideInAPackage(WEB)
            .because("adapters never depend on each other");

    @ArchTest
    static final ArchRule webDoesNotKnowTheInfrastructure = noClasses().that().resideInAPackage(WEB)
            .should().dependOnClassesThat().resideInAPackage(INFRASTRUCTURE)
            .because("adapters never depend on each other");

    @ArchTest
    static final ArchRule webCallsUseCasesNotPorts = noClasses().that().resideInAPackage(WEB)
            .should().dependOnClassesThat(describe("are ports (interfaces in application)",
                    (JavaClass c) -> c.isInterface() && c.getPackageName().startsWith("app.subul.application")))
            .because("controllers go through a use case, never straight to a repository or client");

    @ArchTest
    static final ArchRule onlyInfrastructureTouchesTheDatabase = noClasses().that()
            .resideInAnyPackage(DOMAIN, APPLICATION, WEB)
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework.jdbc..", "org.springframework.dao..", "java.sql..", "javax.sql..")
            .because("SQL and its errors live in infrastructure.persistence (refused writes leave it as DomainException)");

    @ArchTest
    static final ArchRule useCaseAreasHaveNoCycles = slices().matching("app.subul.application.(*)..")
            .should().beFreeOfCycles()
            .because("catalog, submission and account may use each other in one direction only");

    @ArchTest
    static final ArchRule domainAreasHaveNoCycles = slices().matching("app.subul.domain.(*)..")
            .should().beFreeOfCycles();
}
