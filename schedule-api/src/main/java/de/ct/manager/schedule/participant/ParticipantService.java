package de.ct.manager.schedule.participant;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.plan.PlanEntryRepository;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.settings.ServiceRangeDefaults;
import de.ct.manager.schedule.settings.SettingsService;
import de.ct.manager.schedule.user.MemberAccounts;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.util.SavedEntities;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ParticipantService {
    private final ParticipantRepository participantRepository;
    private final ServiceRepository serviceRepository;
    private final PlanEntryRepository planEntryRepository;
    private final UserRepository userRepository;
    private final MembershipService memberships;
    private final MemberStatusService memberStatusService;
    private final SettingsService settingsService;
    private final MemberAccounts memberAccounts;

    public ParticipantService(ParticipantRepository participantRepository, ServiceRepository serviceRepository,
            PlanEntryRepository planEntryRepository, UserRepository userRepository, MembershipService memberships,
            MemberStatusService memberStatusService, SettingsService settingsService, MemberAccounts memberAccounts) {
        this.memberAccounts = memberAccounts;
        this.settingsService = settingsService;
        this.participantRepository = participantRepository;
        this.serviceRepository = serviceRepository;
        this.planEntryRepository = planEntryRepository;
        this.userRepository = userRepository;
        this.memberships = memberships;
        this.memberStatusService = memberStatusService;
    }

    /** Every member (also those without services), with their default answer. */
    public List<Participant> listParticipants() {
        return memberStatusService.withDefaultAvailability(
                participantRepository.findAll(Sort.by("lastname").ascending().and(Sort.by("firstname").ascending())));
    }

    public Page<Participant> listParticipants(Pageable pageable, String search) {
        return listParticipants(pageable, search, List.of(), false);
    }

    /**
     * The member list, optionally without the members of some statuses (compared ignoring case and spaces like
     * everywhere else, see {@link MemberStatus#key}) and without the members that have no status.
     */
    public Page<Participant> listParticipants(Pageable pageable, String search, Collection<String> hiddenStatuses, boolean hideNoStatus) {
        // the spellings stored for these statuses, so the database compares plain values
        List<String> stored = memberStatusService.storedSpellings(hiddenStatuses);
        String term = search == null || search.isBlank() ? "" : search.trim();
        Page<Participant> page = participantRepository.findMembers(pageable, term, !stored.isEmpty(),
                stored.isEmpty() ? List.of("") : stored, hideNoStatus);
        memberStatusService.withDefaultAvailability(page.getContent());
        return page;
    }

    public Participant getParticipant(String id) {
        return memberStatusService.withDefaultAvailability(participantRepository.findById(id).orElseThrow(ParticipantService::notFound));
    }

    public Participant getParticipantByEmail(String email) {
        return memberStatusService.withDefaultAvailability(participantRepository.findByEmail(email).orElse(null));
    }

    /**
     * Creates or updates a member. A member left without services leaves the plans: their override of the default
     * answer is dropped, so a service added later starts with the default of their status. One transaction, and the
     * request is checked before the old services are removed: an outdated version ({@code 409}), an invalid range or
     * an unknown service ({@code 400}) change nothing.
     */
    @Transactional
    public Participant createOrUpdateParticipant(Participant participant) {
        // before anything is changed: the services of the member are replaced below
        validateServices(participant);
        if (participant.getMemberStatus() != null) {
            String status = participant.getMemberStatus().trim();
            participant.setMemberStatus(status.isEmpty() ? null : status);
        }
        participant.setMobileNumber(trimmed(participant.getMobileNumber()));
        participant.setPhoneNumber(trimmed(participant.getPhoneNumber()));
        SavedEntities.checkId(participant, participantRepository, "Participant");
        // clear old participant services list
        Participant oldParticipant = participantRepository.findById(participant.getId()).orElse(null);
        // saved by somebody else since loading: refuse before the services are removed
        if (oldParticipant != null && !java.util.Objects.equals(oldParticipant.getVersion(), participant.getVersion())) {
            throw new org.springframework.orm.ObjectOptimisticLockingFailureException(Participant.class, participant.getId());
        }
        if (oldParticipant != null) {
            participant.setAvailabilities(oldParticipant.getAvailabilities());
            participant.setPlanEntries(oldParticipant.getPlanEntries());
        }
        if (oldParticipant != null && oldParticipant.getParticipantServices() != null) {
            oldParticipant.getParticipantServices().clear();
            // removed before the new ones are added (same ids)
            participantRepository.saveAndFlush(oldParticipant);
        }
        if (participant.getParticipantServices() != null) {
            participant.setParticipantServices(participant.getParticipantServices().stream().map(ps -> {
                if (ps.getService().getId() != null) {
                    de.ct.manager.schedule.service.Service service = serviceRepository.findById(ps.getService().getId())
                        .orElseThrow(() -> new IllegalArgumentException("Service not found with id: " + ps.getService().getId()));
                    ps.setParticipant(participant);
                    ps.setService(service);
                }
                return ps;
            }).toList());
        }
        if (participant.getRegistrationKey() == null || participant.getRegistrationKey().isEmpty()) {
            participant.setRegistrationKey(UUID.randomUUID().toString());
        }
        if (!participant.isOnSchedule()) {
            participant.setAvailabilityOverride(null);
        }
        return memberStatusService.withDefaultAvailability(participantRepository.save(participant));
    }

    /** Blank is no number; too long {@code 400}. */
    private static String trimmed(String number) {
        if (number == null || number.isBlank()) {
            return null;
        }
        if (number.trim().length() > Participant.PHONE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The phone number is too long");
        }
        return number.trim();
    }

    /** Ranges valid and every service known ({@code 400} otherwise). */
    private void validateServices(Participant participant) {
        if (participant.getParticipantServices() != null) {
            for (ParticipantServiceEntity ps : participant.getParticipantServices()) {
                if (!ps.isValidRange()) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Invalid range of services: 0 <= minimum <= maximum <= " + ParticipantServiceEntity.LIMIT);
                }
                if (ps.getService() == null || ps.getService().getId() == null || !serviceRepository.existsById(ps.getService().getId())) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service");
                }
            }
        }
    }

    /** The range a newly given service gets (schedule settings, see {@link SettingsService#serviceRangeDefaults}). */
    public ServiceRangeDefaults serviceRangeDefaults() {
        return settingsService.serviceRangeDefaults();
    }

    /**
     * Gives every member with the service the same range of services per plan (member list, "Spanne für alle setzen").
     * Unknown service or an invalid range {@code 400}.
     */
    @Transactional
    public ServiceRangeResult setServiceRange(ServiceRangeRequest request) {
        de.ct.manager.schedule.service.Service service = serviceRepository.findById(request.serviceId())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service " + request.serviceId()));
        ParticipantServiceEntity range = new ParticipantServiceEntity();
        range.setMinAssignments(request.minAssignments());
        range.setMaxAssignments(request.maxAssignments());
        if (!range.isValidRange()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Invalid range of services: 0 <= minimum <= maximum <= " + ParticipantServiceEntity.LIMIT);
        }
        int updated = participantRepository.updateServiceRange(service.getId(), request.minAssignments(), request.maxAssignments());
        log.info("Range {}-{} set for {} members with the service {}", request.minAssignments(), request.maxAssignments(), updated, service.getServicename());
        return new ServiceRangeResult(updated);
    }

    /**
     * Removes a participant. Their plan entries stay with the name of the participant (requests belong to the account); the
     * linked user keeps the name as well, so records of the user show it after the user is deleted. Availabilities and service
     * assignments go with the participant.
     */
    @Transactional
    public void deleteParticipant(String id) {
        Participant participant = participantRepository.findById(id).orElseThrow(ParticipantService::notFound);
        String name = participant.getFullname();
        int entries = planEntryRepository.detachParticipant(participant, name);
        userRepository.findByUsername(participant.getEmail()).ifPresent(user -> memberships.rememberName(user, name));
        participantRepository.delete(participant);
        log.info("Deleted participant {}, kept {} plan entries with their name", participant.getEmail(), entries);
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Participant not found");
    }

    /**
     * Reads a member list exported from Vereinsflieger as CSV ({@code MitgliedsNr;Name;Geburtsdatum;Mailadresse;
     * Mitgliedsstatus;Funktionen}). Every member is imported; only members whose status adds them to the plans (see
     * {@link MemberStatusService}) get services: the listed functions with a service of the same name and the services
     * added at import. Nothing is saved.
     */
    public ParticipantDiff importParticipants(MultipartFile file) {
        ParticipantDiff participantDiff = new ParticipantDiff();
        List<Participant> imported = new ArrayList<>();
        List<de.ct.manager.schedule.service.Service> allServices = serviceRepository.findAll();
        MemberStatusService.Rules rules = memberStatusService.rules();
        ServiceRangeDefaults range = settingsService.serviceRangeDefaults();
        try (var reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.ISO_8859_1))) {
            reader.lines().skip(1).forEach(line -> {
                String[] columns = line.replace("\"", "").split(";");
                if (columns.length < 5) {
                    throw new IllegalArgumentException("Invalid CSV format");
                }
                String[] nameParts = columns[1].split(", ");
                String lastName = nameParts[0];
                String firstName = nameParts.length > 1 ? nameParts[1] : "";
                LocalDate dateOfBirth = LocalDate.parse(columns[2], DateTimeFormatter.ofPattern("dd.MM.yyyy"));
                String email = columns[3];
                String status = columns[4].trim().isEmpty() ? null : columns[4].trim();

                List<String> functions = columns.length > 5 ? List.of(columns[5].split(", ")) : List.of();
                List<de.ct.manager.schedule.service.Service> serviceList = !rules.addsToSchedule(status) ? List.of()
                    : allServices.stream()
                        .filter(service -> functions.contains(service.getServicename()) || service.isAddAtImport())
                        .toList();

                Participant participant = new Participant();
                participant.setFirstname(firstName);
                participant.setLastname(lastName);
                participant.setDateOfBirth(dateOfBirth);
                participant.setEmail(email);
                participant.setMemberStatus(status);
                participant.setRegistrationKey(UUID.randomUUID().toString());
                serviceList.forEach(service -> participant.addService(service, range.minAssignments(), range.maxAssignments()));

                imported.add(participant);
            });
        } catch (IOException e) {
            throw new RuntimeException("Failed to read CSV file", e);
        }

        return compare(participantDiff, imported);
    }

    /**
     * Sorts imported participants into new, changed and unchanged ones (by e-mail) and lists the existing participants
     * missing in the import. Every changed one gets a {@link ParticipantDiff.ParticipantChange} with the stored member
     * and the changed fields, so changes made in the member list show up as well. Nothing is saved.
     */
    public ParticipantDiff compare(ParticipantDiff participantDiff, List<Participant> imported) {
        Map<String, Participant> existingByEmail = new HashMap<>();
        List<Participant> existing = memberStatusService.withDefaultAvailability(participantRepository.findAll());
        existing.forEach(participant -> existingByEmail.put(participant.getEmail(), participant));
        Set<String> importedEmails = new HashSet<>();
        for (Participant participant : imported) {
            importedEmails.add(participant.getEmail());
            Participant existingParticipant = existingByEmail.get(participant.getEmail());
            if (existingParticipant == null) {
                participantDiff.getNewParticipants().add(participant);
                continue;
            }
            List<String> fields = existingParticipant.changedFields(participant);
            if (fields.isEmpty()) {
                participantDiff.getUnchangedParticipants().add(participant);
            } else {
                participantDiff.getUpdatedParticipants().add(participant);
                participantDiff.getChanges().add(new ParticipantDiff.ParticipantChange(participant.getEmail(), existingParticipant, fields));
            }
        }

        existing.stream()
            .filter(participant -> !importedEmails.contains(participant.getEmail()))
            .forEach(participantDiff.getMissingParticipants()::add);
        participantDiff.setUsersMissing(memberAccounts.missing(participantDiff.getUnchangedParticipants()));

        return participantDiff;
    }

    /**
     * Takes over new and changed participants of an import (one row or all at once): existing participants (same
     * e-mail) keep id, override of the default answer, availabilities and the range of services they keep; their services are replaced by the ones of the import. New services get the default range of the schedule
     * settings (2–5 per plan unless changed). A phone number, member status or entry date the import does not know ({@code null}) stays. Members left without
     * services lose their override (see {@link #createOrUpdateParticipant}). Unknown service ids are {@code 400}.
     * Every one also becomes a user, and so do the existing participants of {@code userEmails} (unknown ones {@code 400}).
     */
    @Transactional
    public ImportAcceptResult acceptImport(List<ImportedParticipant> imported, List<String> userEmails) {
        List<Participant> members = new ArrayList<>(userEmails.stream().map(email -> participantRepository.findByEmail(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown participant"))).toList());
        int created = 0;
        int updated = 0;
        ServiceRangeDefaults range = settingsService.serviceRangeDefaults();
        for (ImportedParticipant entry : imported) {
            List<de.ct.manager.schedule.service.Service> services = (entry.serviceIds() == null ? List.<String>of() : entry.serviceIds()).stream()
                .distinct()
                .map(id -> serviceRepository.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown service " + id)))
                .toList();
            Participant participant = participantRepository.findByEmail(entry.email().trim()).orElse(null);
            if (participant == null) {
                participant = new Participant();
                participant.setEmail(entry.email().trim());
                participant.setRegistrationKey(UUID.randomUUID().toString());
                for (de.ct.manager.schedule.service.Service service : services) {
                    participant.addService(service, range.minAssignments(), range.maxAssignments());
                }
                created++;
            } else {
                // keep the assignments (and their range) of services that stay, new ones get the default range
                participant.getParticipantServices().removeIf(ps -> !services.contains(ps.getService()));
                for (de.ct.manager.schedule.service.Service service : services) {
                    if (!participant.getServices().contains(service)) {
                        participant.addService(service, range.minAssignments(), range.maxAssignments());
                    }
                }
                updated++;
            }
            participant.setFirstname(entry.firstname().trim());
            participant.setLastname(entry.lastname().trim());
            participant.setDateOfBirth(entry.dateOfBirth());
            if (trimmed(entry.mobileNumber()) != null) {
                participant.setMobileNumber(trimmed(entry.mobileNumber()));
            }
            if (trimmed(entry.phoneNumber()) != null) {
                participant.setPhoneNumber(trimmed(entry.phoneNumber()));
            }
            if (entry.memberSince() != null) {
                participant.setMemberSince(entry.memberSince());
            }
            if (entry.memberStatus() != null && !entry.memberStatus().isBlank()) {
                participant.setMemberStatus(entry.memberStatus().trim());
            }
            if (!participant.isOnSchedule()) {
                participant.setAvailabilityOverride(null);
            }
            members.add(participantRepository.save(participant));
        }
        int usersCreated = memberAccounts.addMissing(members);
        log.info("Import taken over: {} participants created, {} updated, {} users created", created, updated, usersCreated);
        return new ImportAcceptResult(created, updated, usersCreated);
    }
}
