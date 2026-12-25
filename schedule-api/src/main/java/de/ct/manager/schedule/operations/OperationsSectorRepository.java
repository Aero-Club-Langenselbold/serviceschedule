package de.ct.manager.schedule.operations;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsSectorRepository extends JpaRepository<OperationsSector, String> {

    List<OperationsSector> findAllByOrderByPositionAsc();
}
