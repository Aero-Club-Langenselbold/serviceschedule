package de.ct.manager.schedule.winch;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.participant.Participant;

public interface WinchTrainingRepository extends JpaRepository<WinchTraining, String> {

    @EntityGraph(attributePaths = { "instructor", "student" })
    List<WinchTraining> findAllByDayOrderByCreatedAt(WinchDay day);

    @EntityGraph(attributePaths = { "day", "student" })
    List<WinchTraining> findAllByStudent(Participant student);

    /** Every training with day, instructor and student, for the overview. */
    @EntityGraph(attributePaths = { "day", "instructor", "student" })
    @Query("SELECT t FROM WinchTraining t")
    List<WinchTraining> findAllForOverview();

    boolean existsByDay(WinchDay day);

    boolean existsByDayAndInstructorAndStudent(WinchDay day, Participant instructor, Participant student);
}
