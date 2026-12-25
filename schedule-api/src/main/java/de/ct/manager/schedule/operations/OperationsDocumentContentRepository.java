package de.ct.manager.schedule.operations;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationsDocumentContentRepository extends JpaRepository<OperationsDocumentContent, String> {

    Optional<OperationsDocumentContent> findByDocument(OperationsDocument document);
}
