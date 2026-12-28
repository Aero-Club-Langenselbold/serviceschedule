package de.ct.manager.schedule.event;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.event.EventDtos.EventTypeInput;
import de.ct.manager.schedule.event.EventDtos.EventTypeRef;
import de.ct.manager.schedule.maintenance.BoardScope;
import de.ct.manager.schedule.maintenance.MaintenanceTemplateRepository;

/** The types of activities of the club ("Fliegerlager", "Fest" …), kept by the event administrators. */
@Service
public class EventTypeService {

    private final ClubEventTypeRepository types;
    private final MaintenanceTemplateRepository templates;

    EventTypeService(ClubEventTypeRepository types, MaintenanceTemplateRepository templates) {
        this.types = types;
        this.templates = templates;
    }

    @Transactional(readOnly = true)
    public List<EventTypeRef> list() {
        return types.findAllByOrderByPositionAscNameAsc().stream().map(type -> new EventTypeRef(type.getId(), type.getName())).toList();
    }

    /** {@code null} or blank: none; an unknown one, also of another club, {@code 400}. */
    ClubEventType resolve(String id) {
        return id == null || id.isBlank() ? null : types.findById(id).orElseThrow(() -> badRequest("Unknown type"));
    }

    /**
     * Replaces the list in the given order: types with id are kept, the ones without are new, missing ones are deleted (their
     * activities are without type then, templates only made for them fit every type). A blank, too long or repeated name (ignoring case) or an unknown id is {@code 400}.
     */
    @Transactional
    public List<EventTypeRef> replace(List<EventTypeInput> inputs) {
        Map<String, ClubEventType> existing = types.findAll().stream().collect(Collectors.toMap(ClubEventType::getId, Function.identity()));
        Set<String> names = new HashSet<>();
        Set<String> kept = new HashSet<>();
        for (EventTypeInput input : inputs) {
            String name = input.name() == null ? "" : input.name().strip();
            if (name.isEmpty() || name.length() > ClubEventType.NAME_LENGTH || !names.add(name.toLowerCase(Locale.ROOT))) {
                throw badRequest("Invalid or repeated name");
            }
            if (input.id() != null && (!existing.containsKey(input.id()) || !kept.add(input.id()))) {
                throw badRequest("Unknown type");
            }
        }
        // deleted first and the others renamed via a free name, so the unique names never get in the way
        existing.values().stream().filter(type -> !kept.contains(type.getId())).forEach(type -> {
            templates.findAllByScopeOrderByLevelAscTitleAscIdAsc(BoardScope.EVENT).forEach(template -> template.getEventTypes().removeIf(other -> other.getId().equals(type.getId())));
            types.unlinkEvents(type);
            types.delete(type);
        });
        existing.values().stream().filter(type -> kept.contains(type.getId())).forEach(type -> type.setName(type.getId()));
        types.flush();
        int position = 0;
        for (EventTypeInput input : inputs) {
            ClubEventType type = input.id() == null ? new ClubEventType() : existing.get(input.id());
            type.setName(input.name().strip());
            type.setPosition(position++);
            types.save(type);
        }
        types.flush();
        return list();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
