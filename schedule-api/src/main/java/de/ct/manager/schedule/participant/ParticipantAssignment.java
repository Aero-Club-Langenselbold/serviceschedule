package de.ct.manager.schedule.participant;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import org.springframework.data.util.Pair;

import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class ParticipantAssignment {

    private static final long ASSIGNMENT_THRESHOLD = 8L * 24 * 60 * 60 * 1000; // 8 days
    private static final long NO_WAY_THRESHOLD = 3L * 24 * 60 * 60 * 1000; // 3 days

    private Participant participant;
    private List<Pair<Date, Service>> datesRequested = new CopyOnWriteArrayList<>();
    private List<Date> datesAvailable = new CopyOnWriteArrayList<>();
    private List<Date> datesAssigned = new ArrayList<>();
    private List<Date> datesWithinAssignmentThreshold = new ArrayList<>();
    private List<Service> availableServices;
    private int nextServiceIndex = 0;
    /** Services assigned so far per kind of service (by service id); the range of a member applies per kind. */
    private Map<String, Integer> assignedPerService = new HashMap<>();
    /**
     * Services per plan the member did on average in earlier plans (see {@code PlanHistory}); lower = chosen earlier
     * among otherwise equal candidates.
     */
    private double historyAverage;

    public ParticipantAssignment(Participant participant, List<Date> datesAvailable) {
        this(participant, datesAvailable, null);
    }

    public ParticipantAssignment(Participant participant, List<Date> datesAvailable, List<Pair<Date, Service>>  datesRequested) {
        this.participant = participant;
        this.datesAvailable = new CopyOnWriteArrayList<>(datesAvailable);
        if (datesRequested != null) {
            this.datesRequested = new CopyOnWriteArrayList<>(datesRequested);
            this.datesAvailable.removeAll(datesRequested.stream()
                .map(Pair::getFirst)
                .collect(Collectors.toList()));
        }
        this.availableServices = participant.getParticipantServices().stream()
            .map(ParticipantServiceEntity::getService)
            .collect(Collectors.toCollection(CopyOnWriteArrayList::new));
    }

    public boolean assignDate(Date date, Service service) {
        String dateFormat = "yyyy-MM-dd";
        String isoDate = new SimpleDateFormat(dateFormat).format(date);
        boolean isDateAvailable = datesAvailable.stream()
            .map(d -> new SimpleDateFormat(dateFormat).format(d))
            .anyMatch(d -> d.equals(isoDate));
        boolean isDateRequested = datesRequested.stream()
            .map(d -> new SimpleDateFormat(dateFormat).format(d.getFirst()))
            .anyMatch(d -> d.equals(isoDate));
        boolean isDateWithinThreshold = datesWithinAssignmentThreshold.stream()
            .map(d -> new SimpleDateFormat(dateFormat).format(d))
            .anyMatch(d -> d.equals(isoDate));

        if (!isDateAvailable && !isDateRequested && !isDateWithinThreshold) {
            return false;
        }

        datesAssigned.add(date);
        assignedPerService.merge(service.getId(), 1, Integer::sum);
        datesRequested.remove(datesRequested.stream()
            .filter(d -> d.getFirst().equals(date))
            .findFirst()
            .orElse(null));
        datesAvailable.remove(date);
        datesWithinAssignmentThreshold.remove(date);
        moveDatesWithinThreshold(date);
        determineNextService();

        return true;
    }

    /** Services of this kind assigned so far. */
    public int assigned(Service service) {
        return assignedPerService.getOrDefault(service.getId(), 0);
    }

    /** The minimum of services of this kind per plan, 0 without the service. */
    public int minimum(Service service) {
        return participant.serviceSetting(service).map(ParticipantServiceEntity::getMinAssignments).orElse(0);
    }

    /** Whether the member asked for this service on this date. */
    public boolean isRequested(Date date, Service service) {
        return datesRequested.stream().anyMatch(pair -> pair.getFirst().equals(date) && pair.getSecond().equals(service));
    }

    /**
     * Whether the service may still be given to the member at all, whatever the spacing of the dates: the member has
     * it, the maximum of this kind is not reached (also not by requests) and it is assigned automatically or the
     * member asked for it on this date.
     */
    public boolean mayTake(ServiceDate serviceDate) {
        Service service = serviceDate.getService();
        ParticipantServiceEntity setting = participant.serviceSetting(service).orElse(null);
        if (setting == null || setting.isFull(assigned(service))) {
            return false;
        }
        return setting.isAutoAssign() || isRequested(serviceDate.getDate(), service);
    }

    /** Whether the maximum of services of this kind is reached (only on request = never). */
    public boolean isFull(Service service) {
        return participant.serviceSetting(service).map(setting -> setting.isFull(assigned(service))).orElse(false);
    }

    public boolean canAssignService(ServiceDate serviceDate) {
        Service service = serviceDate.getService();
        Date date = serviceDate.getDate();
        // the maximum of this kind of service is never exceeded, also not by requests (only on request = no limit)
        if (isFull(service)) {
            return false;
        }
        if (availableServices.contains(service)) {
            // Find the corresponding ParticipantServiceEntity
            ParticipantServiceEntity participantServiceEntity = participant.getParticipantServices().stream()
                .filter(ps -> ps.getService().equals(service))
                .findFirst()
                .orElse(null);

            // only on request (range 0/0): just the dates the member asked for this service
            if (participantServiceEntity != null) {
                if (datesRequested.stream().anyMatch(pair -> pair.getFirst().equals(date) && pair.getSecond().equals(service))) {
                    return true;
                } else if (!participantServiceEntity.isAutoAssign()){
                    return false;
                }
            }
        }

        if (availableServices.isEmpty()) {
            return false;
        }
        else if (availableServices.contains(service) && datesAssigned.isEmpty()) {
            return true;
        } else if (datesWithinAssignmentThreshold.contains(date)) {
            return false;
        } else {
            return availableServices.get(this.nextServiceIndex).equals(service);
        }
    }

    /**
     * when all dates for a specific service are assigned, that service need to be removed for every participant
     * @param service
     */
    public void removeFromAvailableServices(Service service) {
        if (availableServices.isEmpty()) {
            return;
        }
        if (availableServices.contains(service)) {
            availableServices.remove(service);
            determineNextService();
        }
    }

    private void determineNextService() {
        if (availableServices.isEmpty()) {
            return;
        } else  if (nextServiceIndex + 1 >= availableServices.size()) {
            nextServiceIndex = 0;
        } else {
            nextServiceIndex++;
        }
    }

    private void moveDatesWithinThreshold(Date assignedDate) {
        // avoid participants being assigned to dates that are too close to the assigned date
        List<Date> nextDayThreshold = datesAvailable.stream()
            .filter(date -> Math.abs(date.getTime() - assignedDate.getTime()) < NO_WAY_THRESHOLD)
            .toList();
        datesAvailable.removeAll(nextDayThreshold);
        datesWithinAssignmentThreshold.removeAll(nextDayThreshold);

        List<Date> datesWithinThreshold = datesAvailable.stream()
            .filter(date -> Math.abs(date.getTime() - assignedDate.getTime()) < ASSIGNMENT_THRESHOLD)
            .toList();
        datesWithinAssignmentThreshold.addAll(datesWithinThreshold);
        datesAvailable.removeAll(datesWithinThreshold);
    }

    @Override
    public String toString() {
        return "ParticipantAssignment{" +
            "\r\n\tparticipant=" + participant.getEmail() +
            "\r\n\tdatesAvailable=" + datesAvailable +
            "\r\n\tdatesAssigned=" + datesAssigned +
            "\r\n\tdatesWithinAssignmentThreshold=" + datesWithinAssignmentThreshold +
            "\r\n}";
    }
}
