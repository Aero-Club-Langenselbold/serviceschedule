package de.ct.manager.schedule.logbook;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LogbookPhotoRepository extends JpaRepository<LogbookPhoto, String> {

    @EntityGraph(attributePaths = { "uploadedBy" })
    List<LogbookPhoto> findAllByEntryInOrderByUploadedAtAsc(Collection<LogbookEntry> entries);
}
