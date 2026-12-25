package de.ct.manager.schedule.operations;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsDocumentRepository extends JpaRepository<OperationsDocument, String> {

    @EntityGraph(attributePaths = "uploadedBy")
    List<OperationsDocument> findAllByOrderByPositionAsc();
}
