package de.ct.manager.schedule.operations;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsDirectionRepository extends JpaRepository<OperationsDirection, String> {

    List<OperationsDirection> findAllByOrderByPositionAsc();
}
