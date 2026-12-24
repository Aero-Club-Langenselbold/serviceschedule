package de.ct.manager.schedule.maintenance;

import java.util.HashMap;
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

import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectClassificationInput;
import de.ct.manager.schedule.maintenance.MaintenanceDtos.DefectClassificationResponse;
import de.ct.manager.schedule.user.UserDetailsImpl;
import lombok.extern.slf4j.Slf4j;

/**
 * The classifications of defects of the club. Every member reads them, maintenance administrators replace the whole list
 * (enforced by {@link MaintenanceDefectClassificationController}).
 */
@Service
@Slf4j
public class DefectClassificationService {

    private final MaintenanceDefectClassificationRepository repository;

    public DefectClassificationService(MaintenanceDefectClassificationRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<DefectClassificationResponse> list() {
        Map<String, Long> counts = new HashMap<>();
        repository.countDefects().forEach(row -> counts.put(row.getClassificationId(), row.getTotal()));
        return repository.findAllByOrderByPositionAscNameAsc().stream()
                .map(classification -> toResponse(classification, counts.getOrDefault(classification.getId(), 0L))).toList();
    }

    /**
     * Replaces the list in the given order: rows with id are kept (renamed, other priority), rows without are new, missing
     * ones are deleted and their defects keep no classification. A blank, too long or (ignoring case) repeated name or an id
     * that is not one of the club {@code 400}.
     */
    @Transactional
    public List<DefectClassificationResponse> replace(List<DefectClassificationInput> inputs, UserDetailsImpl currentUser) {
        Map<String, MaintenanceDefectClassification> existing = repository.findAll().stream()
                .collect(Collectors.toMap(MaintenanceDefectClassification::getId, Function.identity()));
        Set<String> names = new HashSet<>();
        Set<String> kept = new HashSet<>();
        for (DefectClassificationInput input : inputs) {
            String name = input.name() == null ? "" : input.name().strip();
            if (name.isEmpty() || name.length() > 100) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid name");
            }
            if (!names.add(name.toLowerCase(Locale.ROOT))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate name");
            }
            if (input.id() != null && (!existing.containsKey(input.id()) || !kept.add(input.id()))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown classification");
            }
        }
        // deleted first and the others renamed via a free name, so the unique names never get in the way
        existing.values().stream().filter(classification -> !kept.contains(classification.getId())).forEach(classification -> {
            repository.unlinkDefects(classification);
            repository.delete(classification);
        });
        repository.flush();
        existing.values().stream().filter(classification -> kept.contains(classification.getId())).forEach(classification -> {
            classification.setName("\u0000" + classification.getId());
            repository.save(classification);
        });
        repository.flush();
        int position = 0;
        for (DefectClassificationInput input : inputs) {
            MaintenanceDefectClassification classification = input.id() == null ? new MaintenanceDefectClassification() : existing.get(input.id());
            classification.setName(input.name().strip());
            classification.setPriority(input.priority());
            classification.setPosition(position++);
            repository.save(classification);
        }
        repository.flush();
        log.info("User {} saved {} defect classifications", currentUser.getUsername(), inputs.size());
        return list();
    }

    /** The classification of a request ({@code null} = none); one that is not of the club {@code 400}. */
    @Transactional(readOnly = true)
    public MaintenanceDefectClassification find(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        return repository.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown classification"));
    }

    private static DefectClassificationResponse toResponse(MaintenanceDefectClassification classification, long defectCount) {
        return new DefectClassificationResponse(classification.getId(), classification.getName(), classification.getPriority(), defectCount);
    }
}
