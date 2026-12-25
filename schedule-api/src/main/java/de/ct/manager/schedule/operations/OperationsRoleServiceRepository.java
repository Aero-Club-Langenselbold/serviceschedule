package de.ct.manager.schedule.operations;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsRoleServiceRepository extends JpaRepository<OperationsRoleService, String> {

    @EntityGraph(attributePaths = "service")
    List<OperationsRoleService> findAllByRole(OperationsRole role);

    @EntityGraph(attributePaths = "service")
    List<OperationsRoleService> findAllByOrderByRole();
}
