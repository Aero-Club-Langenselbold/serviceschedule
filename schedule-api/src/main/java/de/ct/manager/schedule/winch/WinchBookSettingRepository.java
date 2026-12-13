package de.ct.manager.schedule.winch;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface WinchBookSettingRepository extends JpaRepository<WinchBookSetting, String> {

    /** The settings of the current club; none before they are saved for the first time. */
    default Optional<WinchBookSetting> findCurrent() {
        return findAll().stream().findFirst();
    }
}
