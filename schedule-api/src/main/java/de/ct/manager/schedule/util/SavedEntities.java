package de.ct.manager.schedule.util;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** For the endpoints that save an entity as it is sent, with the id chosen by the client. */
public final class SavedEntities {

    private SavedEntities() {
    }

    /**
     * Makes sure that an id of another club behaves like an unknown one, instead of ending in a conflict with the row there:
     * an entity with a version was loaded before, so it has to exist ({@code 404}); a new one gets an id of its own unless
     * it names an existing one.
     */
    public static <T extends AbstractPersistentEntity> void checkId(T entity, JpaRepository<? super T, String> repository, String name) {
        if (entity.getId() != null && !entity.getId().isEmpty() && repository.existsById(entity.getId())) {
            return;
        }
        if (entity.getVersion() != null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, name + " not found");
        }
        entity.setId(UUID.randomUUID().toString());
    }
}
