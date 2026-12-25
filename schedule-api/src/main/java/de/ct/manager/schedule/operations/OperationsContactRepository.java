package de.ct.manager.schedule.operations;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsContactRepository extends JpaRepository<OperationsContact, String> {

    List<OperationsContact> findAllByOrderByPositionAsc();
}
