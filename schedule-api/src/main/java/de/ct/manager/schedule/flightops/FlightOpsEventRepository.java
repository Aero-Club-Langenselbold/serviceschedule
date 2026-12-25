package de.ct.manager.schedule.flightops;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FlightOpsEventRepository extends JpaRepository<FlightOpsEvent, String> {

    @EntityGraph(attributePaths = { "refersTo" })
    List<FlightOpsEvent> findByDayOrderBySeqAsc(FlightOpsDay day);
}
