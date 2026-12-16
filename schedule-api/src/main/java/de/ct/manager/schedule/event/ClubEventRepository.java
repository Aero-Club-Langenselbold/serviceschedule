package de.ct.manager.schedule.event;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClubEventRepository extends JpaRepository<ClubEvent, String> {

    List<ClubEvent> findAllByOrderByStartsAtAscNameAsc();
}
