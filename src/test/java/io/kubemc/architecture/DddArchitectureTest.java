package io.kubemc.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import org.junit.jupiter.api.Tag;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import io.fabric8.kubernetes.client.CustomResource;

@Tag("architecture")
@AnalyzeClasses(packages = "io.kubemc", importOptions = ImportOption.DoNotIncludeTests.class)
class DddArchitectureTest {

    @ArchTest
    static final ArchRule domain_must_not_depend_on_application = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..application..");

    @ArchTest
    static final ArchRule domain_must_not_depend_on_kube_frameworks = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "io.fabric8..", "io.javaoperatorsdk..");

    @ArchTest
    static final ArchRule crds_live_only_in_api_v1alpha1 = classes()
            .that().areAssignableTo(CustomResource.class)
            .and().areNotAssignableFrom(CustomResource.class)
            .should().resideInAPackage("..api.v1alpha1..");

    @ArchTest
    static final ArchRule bounded_contexts_are_isolated = slices()
            .matching("io.kubemc.(*)..")
            .should().notDependOnEachOther();

    @ArchTest
    static final ArchRule reconcilers_live_in_application = classes()
            .that().haveSimpleNameEndingWith("Reconciler")
            .should().resideInAPackage("..application..");

    @ArchTest
    static final ArchRule no_cycles_between_bounded_contexts = slices()
            .matching("io.kubemc.(*)..")
            .should().beFreeOfCycles();
}
