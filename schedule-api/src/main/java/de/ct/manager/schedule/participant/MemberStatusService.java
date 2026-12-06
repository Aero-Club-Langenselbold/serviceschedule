package de.ct.manager.schedule.participant;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * The member statuses of the club and what they mean for the service plans: which statuses get the services of the
 * import and which default answer ("I can"/"I cannot") members of a status have. A status no one configured adds
 * nothing and defaults to "I cannot".
 */
@Service
public class MemberStatusService {

    private final MemberStatusRepository repository;

    public MemberStatusService(MemberStatusRepository repository) {
        this.repository = repository;
    }

    /**
     * The statuses as members have them stored that equal one of {@code statuses} ignoring case and spaces
     * ({@link MemberStatus#key}), e.g. "aktiv " and "Aktiv" for "AKTIV". Blank values are ignored.
     */
    @Transactional(readOnly = true)
    public List<String> storedSpellings(Collection<String> statuses) {
        Set<String> keys = new HashSet<>();
        if (statuses != null) {
            statuses.stream().map(MemberStatus::key).filter(key -> !key.isEmpty()).forEach(keys::add);
        }
        if (keys.isEmpty()) {
            return List.of();
        }
        return repository.countMembersByStatus().stream()
                .map(row -> (String) row[0])
                .filter(status -> keys.contains(MemberStatus.key(status)))
                .toList();
    }

    /**
     * The configured statuses in their order, then the statuses members have that are not configured (by name), each
     * with the number of members having it.
     */
    @Transactional(readOnly = true)
    public List<MemberStatusResponse> list() {
        Map<String, Long> counts = new HashMap<>();
        Map<String, String> unconfigured = new LinkedHashMap<>();
        repository.countMembersByStatus().forEach(row -> {
            String key = MemberStatus.key((String) row[0]);
            if (!key.isEmpty()) {
                counts.merge(key, (Long) row[1], Long::sum);
                unconfigured.putIfAbsent(key, ((String) row[0]).trim());
            }
        });
        List<MemberStatusResponse> result = new ArrayList<>();
        for (MemberStatus status : repository.findAllByOrderByPositionAscNameAsc()) {
            String key = MemberStatus.key(status.getName());
            unconfigured.remove(key);
            result.add(new MemberStatusResponse(status.getId(), status.getName(), status.isAddToSchedule(), status.isDefaultAvailable(), true,
                    counts.getOrDefault(key, 0L)));
        }
        unconfigured.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER))
                .forEach(entry -> result.add(new MemberStatusResponse(null, entry.getValue(), false, false, false, counts.get(entry.getKey()))));
        return result;
    }

    /**
     * Replaces the configured statuses by the given ones, in this order. Statuses keep their id when the name stays
     * (ignoring case and spaces). Blank, too long or duplicate names (ignoring case and spaces) are {@code 400}.
     */
    @Transactional
    public List<MemberStatusResponse> save(List<MemberStatusRequest> requests) {
        Set<String> keys = new HashSet<>();
        for (MemberStatusRequest request : requests) {
            String name = request.name() == null ? "" : request.name().trim();
            if (name.isEmpty() || name.length() > MemberStatus.NAME_LENGTH) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid status name");
            }
            if (!keys.add(MemberStatus.key(name))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate status " + name);
            }
        }
        Map<String, MemberStatus> existing = new HashMap<>();
        repository.findAll().forEach(status -> existing.put(MemberStatus.key(status.getName()), status));
        List<MemberStatus> removed = existing.values().stream().filter(status -> !keys.contains(MemberStatus.key(status.getName()))).toList();
        repository.deleteAll(removed);
        repository.flush();

        int position = 0;
        for (MemberStatusRequest request : requests) {
            String name = request.name().trim().replaceAll("\\s+", " ");
            MemberStatus status = existing.getOrDefault(MemberStatus.key(name), new MemberStatus());
            status.setName(name);
            status.setAddToSchedule(request.addToSchedule());
            status.setDefaultAvailable(request.defaultAvailable());
            status.setPosition(position++);
            repository.save(status);
        }
        return list();
    }

    /** The current rules, read once: use one instance for a whole import or list. */
    @Transactional(readOnly = true)
    public Rules rules() {
        Map<String, MemberStatus> byKey = new HashMap<>();
        repository.findAll().forEach(status -> byKey.put(MemberStatus.key(status.getName()), status));
        return new Rules(byKey);
    }

    /** Sets the default answer each participant has ({@link Participant#getDefaultAvailability()}) for the response. */
    public <T extends Collection<Participant>> T withDefaultAvailability(T participants) {
        Rules rules = rules();
        participants.forEach(rules::apply);
        return participants;
    }

    public Participant withDefaultAvailability(Participant participant) {
        if (participant != null) {
            rules().apply(participant);
        }
        return participant;
    }

    /** What the statuses mean, as configured when read. */
    public static final class Rules {
        private final Map<String, MemberStatus> byKey;

        public Rules(Map<String, MemberStatus> byKey) {
            this.byKey = byKey;
        }

        /** Members of this status get the services of the import; {@code false} for unknown statuses. */
        public boolean addsToSchedule(String status) {
            MemberStatus configured = byKey.get(MemberStatus.key(status));
            return configured != null && configured.isAddToSchedule();
        }

        /** The default answer of the status; "I cannot" for unknown statuses. */
        public DefaultAvailability statusDefault(String status) {
            MemberStatus configured = byKey.get(MemberStatus.key(status));
            return DefaultAvailability.of(configured != null && configured.isDefaultAvailable());
        }

        /** The default answer of a participant: their override, else the one of their status. */
        public DefaultAvailability defaultAvailability(Participant participant) {
            return participant.getAvailabilityOverride() != null ? participant.getAvailabilityOverride() : statusDefault(participant.getMemberStatus());
        }

        public void apply(Participant participant) {
            participant.setDefaultAvailability(defaultAvailability(participant));
        }
    }
}
