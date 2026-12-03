package de.ct.manager.schedule.participant;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.plan.PlanEntryRepository;
import de.ct.manager.schedule.request.RequestRepository;
import de.ct.manager.schedule.service.ServiceRepository;
import de.ct.manager.schedule.user.UserRepository;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;

@Service
@Slf4j
public class ParticipantService {
    private final ParticipantRepository participantRepository;
    private final ServiceRepository serviceRepository;
    private final PlanEntryRepository planEntryRepository;
    private final RequestRepository requestRepository;
    private final UserRepository userRepository;

    public ParticipantService(ParticipantRepository participantRepository, ServiceRepository serviceRepository,
            PlanEntryRepository planEntryRepository, RequestRepository requestRepository, UserRepository userRepository) {
        this.participantRepository = participantRepository;
        this.serviceRepository = serviceRepository;
        this.planEntryRepository = planEntryRepository;
        this.requestRepository = requestRepository;
        this.userRepository = userRepository;
    }

    public List<Participant> listParticipants() {
        return participantRepository.findAll(Sort.by("lastname").ascending().and(Sort.by("firstname").ascending()));
    }

    public Page<Participant> listParticipants(Pageable pageable, String search) {
        if (search != null && !search.isEmpty()) {
            return participantRepository.findAll(pageable, search);
        }
        return participantRepository.findAll(pageable);
    }

    public Participant getParticipant(String id) {
        return participantRepository.findById(id).orElse(null);
    }

    public Participant getParticipantByEmail(String email) {
        return participantRepository.findByEmail(email).orElse(null);
    }

    public Participant createOrUpdateParticipant(Participant participant) {
        if (participant.getId().isEmpty()) {
            participant.setId(UUID.randomUUID().toString());
        }
        // clear old participant services list
        Participant oldParticipant = participantRepository.findById(participant.getId()).orElse(null);
        if (oldParticipant != null) {
            participant.setAvailabilities(oldParticipant.getAvailabilities());
            participant.setPlanEntries(oldParticipant.getPlanEntries());
        }
        if (oldParticipant != null && oldParticipant.getParticipantServices() != null) {
            oldParticipant.getParticipantServices().clear();
            participantRepository.save(oldParticipant);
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
        return participantRepository.save(participant);
    }

    /**
     * Removes a participant. Their plan entries and requests stay with the name of the participant; the linked user
     * keeps the name as well, so records of the user show it after the user is deleted. Availabilities and service
     * assignments go with the participant.
     */
    @Transactional
    public void deleteParticipant(String id) {
        participantRepository.findById(id).ifPresent(participant -> {
            String name = participant.getFullname();
            int entries = planEntryRepository.detachParticipant(participant, name);
            int requests = requestRepository.detachAuthor(participant, name);
            userRepository.findByUsername(participant.getEmail()).ifPresent(user -> {
                user.setDisplayName(name);
                userRepository.save(user);
            });
            participantRepository.delete(participant);
            log.info("Deleted participant {}, kept {} plan entries and {} requests with their name", participant.getEmail(), entries, requests);
        });
    }

    public ParticipantDiff importParticipants(MultipartFile file) {
        ParticipantDiff participantDiff = new ParticipantDiff();
        List<Participant> imported = new ArrayList<>();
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

                List<de.ct.manager.schedule.service.Service> serviceList = new ArrayList<>();
                if (columns.length > 5) {
                    String[] services = columns[5].split(", ");
                    serviceList = serviceRepository.findAll().stream()
                        .filter(service -> List.of(services).contains(service.getServicename()) || service.isAddAtImport())
                        .toList();
                } else {
                    serviceList = serviceRepository.findAll().stream()
                        .filter(service -> service.isAddAtImport())
                        .toList();
                }

                Participant participant = new Participant();
                participant.setFirstname(firstName);
                participant.setLastname(lastName);
                participant.setDateOfBirth(Date.from(dateOfBirth.atStartOfDay(ZoneId.systemDefault()).toInstant()));
                participant.setEmail(email);
                participant.setRegistrationKey(UUID.randomUUID().toString());
                participant.setServices(serviceList);
                participant.setMinAssignments(2);
                participant.setMaxAssignments(5);

                imported.add(participant);
            });
        } catch (IOException e) {
            throw new RuntimeException("Failed to read CSV file", e);
        }

        return compare(participantDiff, imported);
    }

    /**
     * Sorts imported participants into new, changed and unchanged ones (by e-mail) and lists the existing participants
     * missing in the import. Nothing is saved.
     */
    public ParticipantDiff compare(ParticipantDiff participantDiff, List<Participant> imported) {
        List<String> importedEmails = new ArrayList<>();
        for (Participant participant : imported) {
            importedEmails.add(participant.getEmail());
            participantRepository.findByEmail(participant.getEmail()).ifPresentOrElse(existingParticipant -> {
                if (!existingParticipant.equalsForDiff(participant)) {
                    participantDiff.getUpdatedParticipants().add(participant);
                } else {
                    participantDiff.getUnchangedParticipants().add(participant);
                }
            }, () -> participantDiff.getNewParticipants().add(participant));
        }

        participantRepository.findAll().stream()
            .filter(participant -> !importedEmails.contains(participant.getEmail()))
            .forEach(participantDiff.getMissingParticipants()::add);

        return participantDiff;
    }

    /**
     * Takes over the new and changed participants of an import in one go, like accepting each row on the import page:
     * existing participants (same e-mail) keep id, status, limits, availabilities and the auto assign flag of services
     * they keep; new ones get the defaults of the import (2–5 assignments). Unknown service ids are {@code 400}.
     */
    @Transactional
    public ImportAcceptResult acceptImport(List<ImportedParticipant> imported) {
        int created = 0;
        int updated = 0;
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
                participant.setMinAssignments(2);
                participant.setMaxAssignments(5);
                participant.setServices(services);
                created++;
            } else {
                // keep the assignments (and their auto assign flag) of services that stay
                participant.getParticipantServices().removeIf(ps -> !services.contains(ps.getService()));
                for (de.ct.manager.schedule.service.Service service : services) {
                    if (!participant.getServices().contains(service)) {
                        participant.addService(service);
                    }
                }
                updated++;
            }
            participant.setFirstname(entry.firstname().trim());
            participant.setLastname(entry.lastname().trim());
            participant.setDateOfBirth(entry.dateOfBirth());
            if (entry.memberSince() != null) {
                participant.setMemberSince(entry.memberSince());
            }
            participantRepository.save(participant);
        }
        log.info("Import taken over: {} participants created, {} updated", created, updated);
        return new ImportAcceptResult(created, updated);
    }
}
