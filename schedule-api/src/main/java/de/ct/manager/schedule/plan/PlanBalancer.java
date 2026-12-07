package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;

/**
 * Evens out the number of services of a generated plan afterwards, without touching the greedy assignment itself:
 * an entry moves from a member with at least two services more to another member as long as such a move exists.
 * A move keeps every rule of the generation and never makes a date worse:
 * <ul>
 * <li>the new member has the service and may get it automatically (or asked for this date and service),</li>
 * <li>answered "available" for the day (or asked for this service on it),</li>
 * <li>has not reached the maximum number of services,</li>
 * <li>has no other service closer than {@link #MIN_DAYS_BETWEEN} days (also not on the same day),</li>
 * <li>the people of the date keep the minimum age rule (at most one below it, then with somebody of it),</li>
 * <li>an entry somebody asked for stays with them.</li>
 * </ul>
 * Every move lowers the sum of the squared counts, so balancing ends. The order is fixed (members by e-mail, entries
 * by day and service), so a plan is balanced the same way every time.
 */
final class PlanBalancer {

    /** Same spacing as the threshold of the generation (8 days, {@code ParticipantAssignment}), here kept strictly. */
    static final long MIN_DAYS_BETWEEN = 8;

    private final List<PlanEntry> entries;
    private final List<Participant> participants;
    private final Map<String, Integer> mandatory = new HashMap<>();
    private final Map<String, Set<LocalDate>> availableDays = new HashMap<>();
    private final Set<String> requestedDays = new HashSet<>();
    private final Set<String> requests = new HashSet<>();
    private final Map<String, List<PlanEntry>> byParticipant = new HashMap<>();
    private final Map<String, List<PlanEntry>> byDate = new HashMap<>();

    record Move(PlanEntry entry, Participant to) {
    }

    private PlanBalancer(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities) {
        this.entries = entries.stream()
            .filter(entry -> entry.getParticipant() != null)
            .sorted(Comparator.comparing((PlanEntry entry) -> entry.getStartTime())
                .thenComparing(entry -> entry.getService().getServicename())
                .thenComparing(entry -> order(entry.getParticipant())))
            .toList();

        serviceDates.forEach(sd -> mandatory.put(key(toLocalDate(sd.getDate()), sd.getService()), sd.getMandatoryAssignees()));

        Map<String, Participant> known = new LinkedHashMap<>();
        for (DateParticipantAvailability dpa : availabilities) {
            Participant participant = dpa.getParticipant();
            LocalDate day = toLocalDate(dpa.getDate());
            known.putIfAbsent(participant.getId(), participant);
            if (dpa.getRequestedService() == null) {
                availableDays.computeIfAbsent(participant.getId(), id -> new HashSet<>()).add(day);
            } else {
                requestedDays.add(participant.getId() + "|" + day);
                requests.add(participant.getId() + "|" + key(day, dpa.getRequestedService()));
            }
        }
        this.entries.forEach(entry -> known.putIfAbsent(entry.getParticipant().getId(), entry.getParticipant()));
        this.participants = known.values().stream().sorted(Comparator.comparing(PlanBalancer::order)).toList();

        participants.forEach(p -> byParticipant.put(p.getId(), new ArrayList<>()));
        for (PlanEntry entry : this.entries) {
            byParticipant.get(entry.getParticipant().getId()).add(entry);
            byDate.computeIfAbsent(key(entry.getDate(), entry.getService()), k -> new ArrayList<>()).add(entry);
        }
    }

    /**
     * Balances the entries in place (their participant changes) and returns the number of moves. Call it before the
     * entries go into a hash based set: the hash code of a {@link PlanEntry} includes its participant.
     */
    static int balance(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities) {
        PlanBalancer balancer = new PlanBalancer(entries, serviceDates, availabilities);
        int moves = 0;
        for (Optional<Move> move = balancer.nextMove(); move.isPresent(); move = balancer.nextMove()) {
            balancer.apply(move.get());
            moves++;
        }
        return moves;
    }

    /** The next move: from the member with the most services, the earliest entry, to the member with the fewest. */
    static Optional<Move> nextMove(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities) {
        return new PlanBalancer(entries, serviceDates, availabilities).nextMove();
    }

    private Optional<Move> nextMove() {
        List<Participant> donors = participants.stream()
            .sorted(Comparator.comparingInt((Participant p) -> -count(p)))
            .toList();
        for (Participant donor : donors) {
            if (count(donor) < 2) {
                break;
            }
            for (PlanEntry entry : byParticipant.get(donor.getId())) {
                if (requests.contains(donor.getId() + "|" + key(entry.getDate(), entry.getService()))) {
                    continue; // asked for: stays
                }
                Optional<Participant> recipient = participants.stream()
                    .filter(p -> count(donor) - count(p) >= 2)
                    .filter(p -> mayTake(p, entry))
                    .min(Comparator.comparingInt(this::count)
                        .thenComparing(Comparator.comparingLong((Participant p) -> closestDays(p, entry.getDate())).reversed()));
                if (recipient.isPresent()) {
                    return Optional.of(new Move(entry, recipient.get()));
                }
            }
        }
        return Optional.empty();
    }

    private void apply(Move move) {
        PlanEntry entry = move.entry();
        byParticipant.get(entry.getParticipant().getId()).remove(entry);
        entry.setParticipant(move.to());
        List<PlanEntry> own = byParticipant.get(move.to().getId());
        own.add(entry);
        own.sort(Comparator.comparing(PlanEntry::getStartTime).thenComparing(e -> e.getService().getServicename()));
    }

    private boolean mayTake(Participant participant, PlanEntry entry) {
        LocalDate day = entry.getDate();
        Service service = entry.getService();
        boolean requested = requests.contains(participant.getId() + "|" + key(day, service));

        if (participant.getId().equals(entry.getParticipant().getId())) {
            return false;
        }
        // has the service and gets it automatically, unless asked for (like ParticipantAssignment#canAssignService)
        boolean hasService = participant.getParticipantServices().stream()
            .anyMatch(ps -> ps.getService().getId().equals(service.getId()) && (ps.isAutoAssign() || requested));
        if (!hasService) {
            return false;
        }
        // available that day; whoever asked for a service on a day is available for that one only
        boolean available = requested || (!requestedDays.contains(participant.getId() + "|" + day)
            && availableDays.getOrDefault(participant.getId(), Set.of()).contains(day));
        if (!available) {
            return false;
        }
        if (participant.getMaxAssignments() > 0 && count(participant) >= participant.getMaxAssignments()) {
            return false;
        }
        if (closestDays(participant, day) < MIN_DAYS_BETWEEN) {
            return false;
        }
        List<Participant> people = new ArrayList<>();
        byDate.getOrDefault(key(day, service), List.of()).stream()
            .filter(other -> other != entry)
            .forEach(other -> people.add(other.getParticipant()));
        people.add(participant);
        return keepsMinimumAge(people, service, day);
    }

    /** At most one below the minimum age of the service, and then together with somebody of it. */
    static boolean keepsMinimumAge(Collection<Participant> people, Service service, LocalDate day) {
        int minimumAge = service.getMinimumAge() != null ? service.getMinimumAge() : Service.DEFAULT_MINIMUM_AGE;
        long younger = people.stream().filter(p -> p.getAgeAtDate(day) < minimumAge).count();
        return younger == 0 || (younger == 1 && people.size() - younger >= 1);
    }

    private int count(Participant participant) {
        return byParticipant.get(participant.getId()).size();
    }

    /** Days to the closest service of the participant, {@link Long#MAX_VALUE} without any. */
    private long closestDays(Participant participant, LocalDate day) {
        return byParticipant.get(participant.getId()).stream()
            .mapToLong(entry -> Math.abs(ChronoUnit.DAYS.between(entry.getDate(), day)))
            .min()
            .orElse(Long.MAX_VALUE);
    }

    private static String key(LocalDate day, Service service) {
        return day + "|" + service.getId();
    }

    private static String order(Participant participant) {
        return (participant.getEmail() == null ? "" : participant.getEmail().toLowerCase()) + "|" + participant.getId();
    }

    // java.sql.Date (as loaded from a DATE column) does not support toInstant()
    private static LocalDate toLocalDate(Date date) {
        return date instanceof java.sql.Date sqlDate
            ? sqlDate.toLocalDate()
            : date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
    }
}
