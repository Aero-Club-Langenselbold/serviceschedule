package de.ct.manager.schedule.operations;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsSettingRepository extends JpaRepository<OperationsSetting, String> {

    /** The settings of the current club, created when a club has none (e.g. the test schema). */
    default OperationsSetting current() {
        return findAll().stream().findFirst().orElseGet(() -> save(new OperationsSetting()));
    }
}
