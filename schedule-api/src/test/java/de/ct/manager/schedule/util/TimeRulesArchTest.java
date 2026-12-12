package de.ct.manager.schedule.util;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Calendar;
import java.util.Date;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.properties.HasName;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import de.ct.manager.schedule.alarm.AlarmService;
import de.ct.manager.schedule.security.JwtUtils;

/**
 * Nothing depends on the time zone of the server: points in time are {@code Instant}, calendar days {@code LocalDate},
 * and which day it is says {@link ClubClock}.
 */
@AnalyzeClasses(packages = "de.ct.manager.schedule", importOptions = ImportOption.DoNotIncludeTests.class)
class TimeRulesArchTest {

    /** The library for the tokens wants {@code Date}, only points in time there. */
    @ArchTest
    static final ArchRule NO_LEGACY_DATES = noClasses().that().doNotHaveFullyQualifiedName(JwtUtils.class.getName())
        .should().dependOnClassesThat().areAssignableTo(Date.class)
        .orShould().dependOnClassesThat().areAssignableTo(Calendar.class)
        .orShould().dependOnClassesThat().areAssignableTo(SimpleDateFormat.class);

    @ArchTest
    static final ArchRule NO_ZONE_OF_THE_SERVER = noClasses().should().callMethod(ZoneId.class, "systemDefault");

    /** The alarm list keeps its time stamps as UTC without zone, see {@code Alarm#timestamp}. */
    @ArchTest
    static final ArchRule TODAY_ONLY_FROM_THE_CLUB_CLOCK = noClasses().that().doNotHaveFullyQualifiedName(ClubClock.class.getName())
        .and().doNotHaveFullyQualifiedName(AlarmService.class.getName())
        .should().accessTargetWhere(now());

    private static DescribedPredicate<JavaAccess<?>> now() {
        return DescribedPredicate.describe("now() of a local date or time", access -> ((HasName) access.getTarget()).getName().equals("now")
            && (access.getTargetOwner().isEquivalentTo(LocalDate.class) || access.getTargetOwner().isEquivalentTo(LocalDateTime.class)
                || access.getTargetOwner().isEquivalentTo(LocalTime.class) || access.getTargetOwner().isEquivalentTo(ZonedDateTime.class)));
    }
}
