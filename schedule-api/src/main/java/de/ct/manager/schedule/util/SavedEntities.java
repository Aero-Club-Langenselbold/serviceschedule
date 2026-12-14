package de.ct.manager.schedule.util;

import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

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

    /**
     * The same for parts saved along with their record: a new one (without version) gets an id of its own unless it names
     * one of the {@code existing} parts of this record.
     */
    public static void checkPartIds(Collection<? extends AbstractPersistentEntity> parts, Collection<? extends AbstractPersistentEntity> existing) {
        Set<String> known = existing == null ? Set.of() : existing.stream().map(AbstractPersistentEntity::getId).collect(Collectors.toSet());
        parts.stream().filter(part -> part.getVersion() == null && !known.contains(part.getId())).forEach(part -> part.setId(UUID.randomUUID().toString()));
    }
}
