package fr.dentaflow.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Conventions de code de l'ADR-0008, vérifiées sur tout le code de production. */
@AnalyzeClasses(packages = "fr.dentaflow", importOptions = ImportOption.DoNotIncludeTests.class)
class ReglesArchitectureTest {

    @ArchTest
    static final ArchRule pasDInjectionParChamp = noFields()
            .should()
            .beAnnotatedWith(Autowired.class)
            .because("l'injection se fait par constructeur, pour des dépendances explicites et testables");

    @ArchTest
    static final ArchRule heureLueParLHorlogeInjectee = noClasses()
            .should()
            .callMethod(Instant.class, "now")
            .orShould()
            .callMethod(LocalDate.class, "now")
            .orShould()
            .callMethod(LocalDateTime.class, "now")
            .orShould()
            .callMethod(OffsetDateTime.class, "now")
            .orShould()
            .callMethod(ZonedDateTime.class, "now")
            .orShould()
            .callMethod(System.class, "currentTimeMillis")
            .because("l'heure est lue par la Clock injectée, pour des tests déterministes");

    @ArchTest
    static final ArchRule pasDAnciennesApisDeDate = noClasses()
            .should()
            .dependOnClassesThat()
            .belongToAnyOf(Date.class, Calendar.class)
            .because("les dates utilisent java.time");

    @ArchTest
    static final ArchRule controleursDansLaCoucheWeb =
            classes().that().areAnnotatedWith(RestController.class).should().resideInAPackage("..web..");

    @ArchTest
    static final ArchRule controleursSousLePrefixeDeLApi =
            classes().that().areAnnotatedWith(RestController.class).should(etreExposeSous("/api/v1/"));

    @ArchTest
    static final ArchRule domaineIndependantDuWebEtDeLInfrastructure = noClasses()
            .that()
            .resideInAPackage("..domaine..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..web..", "..infrastructure..", "org.springframework.web..")
            .allowEmptyShould(true);

    private static ArchCondition<JavaClass> etreExposeSous(String prefixe) {
        return new ArchCondition<>("être exposé sous " + prefixe) {
            @Override
            public void check(JavaClass classe, ConditionEvents evenements) {
                boolean conforme = classe.tryGetAnnotationOfType(RequestMapping.class)
                        .map(mapping -> mapping.value().length > 0
                                && Arrays.stream(mapping.value())
                                        .allMatch(chemin -> (chemin + "/").startsWith(prefixe)))
                        .orElse(false);
                evenements.add(new SimpleConditionEvent(
                        classe, conforme, classe.getName() + " doit déclarer un @RequestMapping sous " + prefixe));
            }
        };
    }
}
