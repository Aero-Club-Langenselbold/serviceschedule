package de.ct.manager.schedule.event;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClubEventMotionFileRepository extends JpaRepository<ClubEventMotionFile, String> {

    Optional<ClubEventMotionFile> findByMotionId(String motionId);
}
