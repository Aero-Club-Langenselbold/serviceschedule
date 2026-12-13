package de.ct.manager.schedule.tenant;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.assertj.core.api.Assertions;
import org.hibernate.annotations.TenantId;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

import jakarta.persistence.Entity;

/** Every entity belongs to a club, so Hibernate keeps the clubs apart, unless it is listed here as global on purpose. */
class TenantEntitiesUnitTest {

    private static final List<String> GLOBAL = List.of(
        // accounts and their access; an invitation only notes the club
        "User", "Role", "AdminInvitation",
        // public holidays, each club chooses its state
        "Country", "State", "Holiday",
        // the bug list is shared by all clubs, its notifications are shown in each
        "Request", "RequestComment", "UserNotification");

    @Test
    void testEveryOtherEntityBelongsToAClub() {
        JavaClasses classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("de.ct.manager.schedule");
        Set<String> withoutClub = classes.stream()
                .filter(type -> type.isAnnotatedWith(Entity.class))
                .filter(type -> type.getAllFields().stream().noneMatch(field -> field.isAnnotatedWith(TenantId.class)))
                .map(JavaClass::getSimpleName)
                .collect(Collectors.toCollection(TreeSet::new));

        Assertions.assertThat(withoutClub).containsExactlyInAnyOrderElementsOf(GLOBAL);
    }
}
