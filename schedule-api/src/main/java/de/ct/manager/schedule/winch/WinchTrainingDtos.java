package de.ct.manager.schedule.winch;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/** Winch training: students at the side of instructors in the winch book, the roles and the overview. */
public final class WinchTrainingDtos {

    private WinchTrainingDtos() {
    }

    /** People of the training are members: id = participant id. */
    public record TrainingResponse(String id, Person instructor, Person student, int launches, boolean editable) {
    }

    /**
     * The training of a day. addable: the caller can enter a student (today the instructors for themselves, winch book
     * administrators for every instructor, also on earlier days); instructors: whom the caller can enter for (only
     * themselves unless administrator); students: the winch students to choose from.
     */
    public record TrainingSection(List<TrainingResponse> trainings, boolean addable, List<Person> instructors, List<Person> students) {
    }

    /** instructorId: only for winch book administrators entering for somebody else, else the caller is the instructor. */
    public record TrainingRequest(@NotBlank String studentId, String instructorId, @Positive @Max(WinchTraining.MAX_LAUNCHES) int launches) {
    }

    public record TrainingLaunchesRequest(@Positive @Max(WinchTraining.MAX_LAUNCHES) int launches) {
    }

    public record RolesRequest(boolean instructor, boolean student) {
    }

    public static final int MAX_TOTAL_LAUNCHES = 99_999;
    public static final int MAX_TOTAL_DAYS = 9_999;

    /** The totals of a student as they should be now (taken over from an earlier system, 0/0 = reset). */
    public record TotalsRequest(@NotNull @PositiveOrZero @Max(MAX_TOTAL_LAUNCHES) Integer launches,
            @NotNull @PositiveOrZero @Max(MAX_TOTAL_DAYS) Integer days) {
    }

    public record StudentEntry(String id, LocalDate date, String instructorName, int launches) {
    }

    /**
     * A winch student: launches and days in total (set totals included), newest entries first. recordedLaunches/-Days:
     * what the winch book holds; totalsSetAt/-By: when and by whom the totals were set last (null: never).
     */
    public record StudentSummary(Person member, long launches, long days, LocalDate lastDate, Instant since, List<StudentEntry> entries,
            long recordedLaunches, long recordedDays, Instant totalsSetAt, Person totalsSetBy) {
    }

    /** A winch instructor; winchDriver false: the service of the winch drivers is missing, so the role has no effect. */
    public record InstructorSummary(Person member, boolean winchDriver, long launches, long days, Instant since) {
    }

    /** Every member, to grant roles. */
    public record MemberOption(String id, String name, boolean winchDriver, boolean instructor, boolean student) {
    }

    /** winchDriverService: the service winch instructors need, as chosen in the settings of the winch book; null if none. */
    public record TrainingOverview(List<StudentSummary> students, List<InstructorSummary> instructors, List<MemberOption> members,
            WinchDtos.ServiceRef winchDriverService) {
    }
}
