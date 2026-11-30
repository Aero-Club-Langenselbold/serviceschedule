package de.ct.manager.schedule.logbook;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface LogbookPhotoContentRepository extends JpaRepository<LogbookPhotoContent, String> {

    Optional<LogbookPhotoContent> findByPhoto(LogbookPhoto photo);
}
