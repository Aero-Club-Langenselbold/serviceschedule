package de.ct.manager.schedule.event;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ClubEventSettingRepository extends JpaRepository<ClubEventSetting, String> {

    /** The settings of the current club; none before they are saved for the first time. */
    default Optional<ClubEventSetting> findCurrent() {
        return findAll().stream().findFirst();
    }
}
