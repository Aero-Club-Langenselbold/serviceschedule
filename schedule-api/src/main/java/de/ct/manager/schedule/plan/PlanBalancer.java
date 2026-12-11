package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantServiceEntity;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;

/**
 * Evens out the services of a generated plan afterwards, per kind of service, without touching the greedy assignment
 * itself. It changes who holds an entry, never the dates or the number of people of a date. The goals, in this order
 * (an operation is only made when it makes them better in this order, so balancing ends):
 * <ol>
 * <li>every member reaches the minimum of each of their kinds of services (sum of what is missing),</li>
 * <li>within each kind of service everybody has as many services as possible (sum of the squared counts; with
 * different ranges everybody gets the same number as far as the own maximum allows),</li>
 * <li>members who did fewer services per plan before ({@link PlanHistory}) get the services left over when they do not
 * divide evenly,</li>
 * <li>services of one member are far apart: every two services of a member closer than {@link #MIN_DAYS_BETWEEN}
 * days cost the days missing. The spacing comes last: for an even distribution a member may get services on
 * successive days.</li>
 * </ol>
 * Operations: an entry moves to another member, an entry is handed on through a chain of members (A gives one to B, B
 * gives another one of the same kind to C …, so A has one less and C one more) and two members swap an entry each.
 * Every operation keeps the rules of the generation: the member has the service and gets it automatically (range other
 * than 0/0) or asked for it on that date, answered "available" for the day (or asked for this service on it), keeps
 * the maximum of the kind (also with requests; only on request = no limit), has no other service that day, the people
 * of the date keep the minimum age rule; an entry somebody asked for stays with them. The order is fixed (members by
 * e-mail, entries by day and service), so a plan is balanced the same way every time.
 */
final class PlanBalancer {

    /** Spacing of services of a member the generation aims for (8 days, {@code ParticipantAssignment}). */
    static final long MIN_DAYS_BETWEEN = 8;

    /** Longest chain of members an entry is handed on through. */
    private static final int MAX_CHAIN = 8;

    private static final double EPSILON = 1e-9;

    private final List<Participant> participants;
    private final List<Service> services;
    private final Map<String, Set<LocalDate>> availableDays = new HashMap<>();
    private final Set<String> requestedDays = new HashSet<>();
    private final Set<String> requests = new HashSet<>();
    private final Map<String, List<PlanEntry>> byParticipant = new HashMap<>();
    private final Map<String, List<PlanEntry>> byDate = new HashMap<>();
    private final Map<String, Integer> counts = new HashMap<>();
    private final PlanHistory history;

    /** One entry handed to a member. */
    record Step(PlanEntry entry, Participant to) {
    }

    /** An operation: its steps are made one after another. */
    record Move(List<Step> steps) {
    }

    /** The goals in their order; smaller is better. */
    private record Score(long missing, long squares, double history, long spacing) {

        Score minus(Score other) {
            return new Score(missing - other.missing, squares - other.squares, history - other.history, spacing - other.spacing);
        }

        /** Lexicographic comparison of two differences. */
        int compare(Score other) {
            if (missing != other.missing) {
                return Long.compare(missing, other.missing);
            }
            if (squares != other.squares) {
                return Long.compare(squares, other.squares);
            }
            if (Math.abs(history - other.history) > EPSILON) {
                return Double.compare(history, other.history);
            }
            return Long.compare(spacing, other.spacing);
        }

        boolean evensOut() {
            return missing < 0 || (missing == 0 && squares < 0);
        }

        boolean favoursHistory() {
            return missing == 0 && squares == 0 && history < -EPSILON;
        }

        boolean spreads() {
            return missing == 0 && squares == 0 && Math.abs(history) <= EPSILON && spacing < 0;
        }
    }

    private PlanBalancer(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities, PlanHistory history) {
        this.history = history;
        List<PlanEntry> sorted = entries.stream()
            .filter(entry -> entry.getParticipant() != null)
            .sorted(Comparator.comparing((PlanEntry entry) -> entry.getStartTime())
                .thenComparing(entry -> entry.getService().getServicename())
                .thenComparing(entry -> order(entry.getParticipant())))
            .toList();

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
        sorted.forEach(entry -> known.putIfAbsent(entry.getParticipant().getId(), entry.getParticipant()));
        this.participants = known.values().stream().sorted(Comparator.comparing(PlanBalancer::order)).toList();

        Map<String, Service> kinds = new LinkedHashMap<>();
        serviceDates.forEach(sd -> kinds.putIfAbsent(sd.getService().getId(), sd.getService()));
        sorted.forEach(entry -> kinds.putIfAbsent(entry.getService().getId(), entry.getService()));
        this.services = kinds.values().stream()
            .sorted(Comparator.comparing((Service service) -> service.getServicename() == null ? "" : service.getServicename())
                .thenComparing(Service::getId))
            .toList();

        participants.forEach(p -> byParticipant.put(p.getId(), new ArrayList<>()));
        for (PlanEntry entry : sorted) {
            byParticipant.get(entry.getParticipant().getId()).add(entry);
            byDate.computeIfAbsent(key(entry.getDate(), entry.getService()), k -> new ArrayList<>()).add(entry);
            counts.merge(countKey(entry.getParticipant(), entry.getService()), 1, Integer::sum);
        }
    }

    /**
     * Balances the entries in place (their participant changes) and returns the number of operations. Call it before
     * the entries go into a hash based set: the hash code of a {@link PlanEntry} includes its participant.
     */
    static int balance(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities) {
        return balance(entries, serviceDates, availabilities, PlanHistory.NONE);
    }

    static int balance(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities,
            PlanHistory history) {
        PlanBalancer balancer = new PlanBalancer(entries, serviceDates, availabilities, history);
        int moves = 0;
        for (Optional<Move> move = balancer.nextMove(); move.isPresent(); move = balancer.nextMove()) {
            balancer.apply(move.get());
            moves++;
        }
        return moves;
    }

    /** The next operation balancing would make, if any. */
    static Optional<Move> nextMove(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities) {
        return nextMove(entries, serviceDates, availabilities, PlanHistory.NONE);
    }

    static Optional<Move> nextMove(List<PlanEntry> entries, List<ServiceDate> serviceDates, List<DateParticipantAvailability> availabilities,
            PlanHistory history) {
        return new PlanBalancer(entries, serviceDates, availabilities, history).nextMove();
    }

    private Optional<Move> nextMove() {
        for (Service service : services) {
            Optional<Move> move = evenOut(service);
            if (move.isPresent()) {
                return move;
            }
        }
        for (Service service : services) {
            Optional<Move> move = bestShift(service, Score::favoursHistory);
            if (move.isPresent()) {
                return move;
            }
        }
        for (Service service : services) {
            Optional<Move> move = bestShift(service, Score::spreads).or(() -> bestSwap(service));
            if (move.isPresent()) {
                return move;
            }
        }
        return Optional.empty();
    }

    /** Evens out one kind of service: the best single move of the member with the most services, else a chain. */
    private Optional<Move> evenOut(Service service) {
        Optional<Move> shift = bestShift(service, Score::evensOut);
        if (shift.isPresent()) {
            return shift;
        }
        for (Participant donor : donors(service)) {
            Optional<Move> chain = chain(donor, service);
            if (chain.isPresent()) {
                return chain;
            }
        }
        return Optional.empty();
    }

    /** Members holding services of the kind, most first. */
    private List<Participant> donors(Service service) {
        return participants.stream()
            .filter(p -> count(p, service) > 0)
            .sorted(Comparator.comparingInt((Participant p) -> -count(p, service)))
            .toList();
    }

    /**
     * The best move of a single entry of the kind that improves the goals as {@code wanted} says: donors with the most
     * services first, the first donor with such a move gives the one that helps most (ties: earliest entry, then
     * member order).
     */
    private Optional<Move> bestShift(Service service, java.util.function.Predicate<Score> wanted) {
        for (Participant donor : donors(service)) {
            Move best = null;
            Score bestDelta = null;
            for (PlanEntry entry : movable(donor, service)) {
                for (Participant recipient : participants) {
                    if (recipient == donor || !mayReceive(recipient, entry)) {
                        continue;
                    }
                    Move move = new Move(List.of(new Step(entry, recipient)));
                    Score delta = evaluate(move);
                    if (delta != null && wanted.test(delta) && (bestDelta == null || delta.compare(bestDelta) < 0)) {
                        best = move;
                        bestDelta = delta;
                    }
                }
            }
            if (best != null) {
                return Optional.of(best);
            }
        }
        return Optional.empty();
    }

    /**
     * Hands an entry of the donor on through other members (breadth first, so the shortest chain) to a member who
     * should get one more of the kind; only when that evens the kind out.
     */
    private Optional<Move> chain(Participant donor, Service service) {
        Map<String, Step> reachedBy = new HashMap<>();
        Map<String, Integer> depth = new HashMap<>();
        Set<String> visited = new LinkedHashSet<>();
        Deque<Participant> queue = new ArrayDeque<>();
        visited.add(donor.getId());
        depth.put(donor.getId(), 0);
        queue.add(donor);
        while (!queue.isEmpty()) {
            Participant holder = queue.poll();
            if (depth.get(holder.getId()) >= MAX_CHAIN) {
                continue;
            }
            for (PlanEntry entry : movable(holder, service)) {
                for (Participant next : participants) {
                    if (visited.contains(next.getId()) || !mayReceive(next, entry) || !mayTakeIgnoringMaximum(next, entry)) {
                        continue;
                    }
                    visited.add(next.getId());
                    reachedBy.put(next.getId(), new Step(entry, next));
                    depth.put(next.getId(), depth.get(holder.getId()) + 1);
                    queue.add(next);
                    if (depth.get(next.getId()) < 2) {
                        continue; // a direct move is no chain (bestShift tried it)
                    }
                    List<Step> steps = new ArrayList<>();
                    for (Step step = reachedBy.get(next.getId()); step != null; step = reachedBy.get(step.entry().getParticipant().getId())) {
                        steps.add(0, step);
                    }
                    Move move = new Move(steps);
                    Score delta = evaluate(move);
                    if (delta != null && delta.evensOut()) {
                        return Optional.of(move);
                    }
                }
            }
        }
        return Optional.empty();
    }

    /** Two members of the kind swap an entry each, when that spreads their services better. */
    private Optional<Move> bestSwap(Service service) {
        for (Participant first : participants) {
            if (spacing(first) == 0) {
                continue;
            }
            Move best = null;
            Score bestDelta = null;
            for (PlanEntry own : movable(first, service)) {
                for (Participant second : participants) {
                    if (second == first) {
                        continue;
                    }
                    for (PlanEntry other : movable(second, service)) {
                        if (other.getDate().equals(own.getDate()) || !mayReceive(second, own) || !mayReceive(first, other)) {
                            continue;
                        }
                        Move move = new Move(List.of(new Step(own, second), new Step(other, first)));
                        Score delta = evaluate(move);
                        if (delta != null && delta.spreads() && (bestDelta == null || delta.compare(bestDelta) < 0)) {
                            best = move;
                            bestDelta = delta;
                        }
                    }
                }
            }
            if (best != null) {
                return Optional.of(best);
            }
        }
        return Optional.empty();
    }

    /** The entries of the kind the member holds and may give away (not asked for by them), earliest first. */
    private List<PlanEntry> movable(Participant participant, Service service) {
        return byParticipant.get(participant.getId()).stream()
            .filter(entry -> entry.getService().getId().equals(service.getId()))
            .filter(entry -> !requests.contains(participant.getId() + "|" + key(entry.getDate(), entry.getService())))
            .toList();
    }

    /** Quick check before trying a move: the member has the service and is available for it that day. */
    private boolean mayReceive(Participant participant, PlanEntry entry) {
        LocalDate day = entry.getDate();
        Service service = entry.getService();
        boolean requested = requests.contains(participant.getId() + "|" + key(day, service));
        Optional<ParticipantServiceEntity> setting = participant.serviceSetting(service);
        if (setting.isEmpty() || !(setting.get().isAutoAssign() || requested)) {
            return false;
        }
        // whoever asked for a service on a day is available for that one only
        return requested || (!requestedDays.contains(participant.getId() + "|" + day)
            && availableDays.getOrDefault(participant.getId(), Set.of()).contains(day));
    }

    /** Whether the member could take the entry now, apart from the maximum (a link in a chain gives one away again). */
    private boolean mayTakeIgnoringMaximum(Participant participant, PlanEntry entry) {
        Participant holder = entry.getParticipant();
        move(entry, participant);
        boolean valid = holdsValidly(entry, false);
        move(entry, holder);
        return valid;
    }

    /**
     * Makes the move on trial and returns how it changes the goals, {@code null} if it breaks a rule; the entries stay
     * as they were.
     */
    private Score evaluate(Move move) {
        Set<Participant> touched = new LinkedHashSet<>();
        for (Step step : move.steps()) {
            touched.add(step.entry().getParticipant());
            touched.add(step.to());
        }
        Score before = score(touched);
        List<Participant> holders = new ArrayList<>();
        for (Step step : move.steps()) {
            holders.add(step.entry().getParticipant());
            move(step.entry(), step.to());
        }
        boolean valid = move.steps().stream().allMatch(step -> holdsValidly(step.entry(), true));
        Score after = valid ? score(touched) : null;
        for (int i = move.steps().size() - 1; i >= 0; i--) {
            move(move.steps().get(i).entry(), holders.get(i));
        }
        return after == null ? null : after.minus(before);
    }

    private void apply(Move move) {
        move.steps().forEach(step -> move(step.entry(), step.to()));
    }

    private void move(PlanEntry entry, Participant to) {
        Participant from = entry.getParticipant();
        byParticipant.get(from.getId()).remove(entry);
        counts.merge(countKey(from, entry.getService()), -1, Integer::sum);
        entry.setParticipant(to);
        List<PlanEntry> own = byParticipant.get(to.getId());
        own.add(entry);
        own.sort(Comparator.comparing(PlanEntry::getStartTime).thenComparing(e -> e.getService().getServicename()));
        counts.merge(countKey(to, entry.getService()), 1, Integer::sum);
    }

    /** Whether the holder of the entry keeps every rule with it, in the current state. */
    private boolean holdsValidly(PlanEntry entry, boolean withMaximum) {
        Participant holder = entry.getParticipant();
        Service service = entry.getService();
        LocalDate day = entry.getDate();
        if (!mayReceive(holder, entry)) {
            return false;
        }
        boolean requested = requests.contains(holder.getId() + "|" + key(day, service));
        ParticipantServiceEntity setting = holder.serviceSetting(service).orElseThrow();
        if (withMaximum && setting.isAutoAssign() && setting.getMaxAssignments() != null && count(holder, service) > setting.getMaxAssignments()) {
            return false;
        }
        if (!setting.isAutoAssign() && !requested) {
            return false;
        }
        // nobody serves twice a day
        long sameDay = byParticipant.get(holder.getId()).stream().filter(other -> other.getDate().equals(day)).count();
        if (sameDay > 1) {
            return false;
        }
        List<Participant> people = byDate.getOrDefault(key(day, service), List.of()).stream()
            .map(PlanEntry::getParticipant)
            .toList();
        return keepsMinimumAge(people, service, day);
    }

    /** At most one below the minimum age of the service, and then together with somebody of it. */
    static boolean keepsMinimumAge(Collection<Participant> people, Service service, LocalDate day) {
        int minimumAge = service.getMinimumAge() != null ? service.getMinimumAge() : Service.DEFAULT_MINIMUM_AGE;
        long younger = people.stream().filter(p -> p.getAgeAtDate(day) < minimumAge).count();
        return younger == 0 || (younger == 1 && people.size() - younger >= 1);
    }

    private Score score(Collection<Participant> members) {
        long missing = 0;
        long squares = 0;
        double past = 0;
        long spacing = 0;
        for (Participant member : members) {
            for (ParticipantServiceEntity setting : member.getParticipantServices()) {
                int count = count(member, setting.getService());
                missing += Math.max(0, setting.getMinAssignments() - count);
                squares += (long) count * count;
            }
            past += byParticipant.get(member.getId()).size() * history.average(member.getId());
            spacing += spacing(member);
        }
        return new Score(missing, squares, past, spacing);
    }

    /** Days missing to {@link #MIN_DAYS_BETWEEN} between every two services of the member. */
    private long spacing(Participant participant) {
        List<PlanEntry> own = byParticipant.get(participant.getId());
        long penalty = 0;
        for (int i = 0; i < own.size(); i++) {
            for (int j = i + 1; j < own.size(); j++) {
                long days = Math.abs(ChronoUnit.DAYS.between(own.get(i).getDate(), own.get(j).getDate()));
                if (days >= MIN_DAYS_BETWEEN) {
                    break;
                }
                penalty += MIN_DAYS_BETWEEN - days;
            }
        }
        return penalty;
    }

    private int count(Participant participant, Service service) {
        return counts.getOrDefault(countKey(participant, service), 0);
    }

    private static String countKey(Participant participant, Service service) {
        return participant.getId() + "|" + service.getId();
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
