package de.ct.manager.schedule.winch;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WinchRopePositionRepository extends JpaRepository<WinchRopePosition, String> {

    List<WinchRopePosition> findAllByOrderByPositionAsc();
}
