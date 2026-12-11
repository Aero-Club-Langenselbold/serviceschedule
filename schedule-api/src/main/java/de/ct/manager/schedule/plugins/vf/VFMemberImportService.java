package de.ct.manager.schedule.plugins.vf;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.authentication.LoginRequest;
import de.ct.manager.schedule.participant.MemberStatusService;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantDiff;
import de.ct.manager.schedule.participant.ParticipantDiff.AttributeKind;
import de.ct.manager.schedule.participant.ParticipantDiff.AttributeMapping;
import de.ct.manager.schedule.participant.ParticipantDiff.SkipReason;
import de.ct.manager.schedule.participant.ParticipantDiff.SkippedMember;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.participant.ParticipantService;
import de.ct.manager.schedule.settings.ServiceRangeDefaults;
import de.ct.manager.schedule.service.ServiceRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * Participant import from the Vereinsflieger member list: the counterpart of the CSV import
 * ({@link ParticipantService#importParticipants}), with the same result and the same defaults. Nothing is saved.
 * <p>
 * Every member is imported with their Vereinsflieger status ({@link Participant#getMemberStatus()}), whatever it is.
 * <p>
 * Services: only members whose status adds them to the plans ({@link MemberStatusService.Rules#addsToSchedule}, set by
 * the schedule administrators) get services: every service whose name equals (ignoring case) one of their Vereinsflieger
 * functions (roles and sectors are not used) (e.g. the function "Windenfahrer" → service "Windenfahrer"), plus every
 * service added at import. Other members get none, so they are not on the plans. The result lists every function found
 * and the service it maps to, so the administrator sees which names to align.
 * <p>
 * Skipped: members without e-mail (the key of a participant), without date of birth (required), who left the club
 * (exit date before today) and further members sharing an e-mail with an earlier one.
 */
@Service
@Slf4j
public class VFMemberImportService {

    private final VFConnector connector;
    private final VFApiKeyStore apiKeyStore;
    private final ParticipantService participantService;
    private final ParticipantRepository participantRepository;
    private final ServiceRepository serviceRepository;
    private final MemberStatusService memberStatusService;
    private final ZoneId zone;

    public VFMemberImportService(VFConnector connector, VFApiKeyStore apiKeyStore, ParticipantService participantService,
            ParticipantRepository participantRepository, ServiceRepository serviceRepository, MemberStatusService memberStatusService,
            @Value("${schedule.calendar.timezone:Europe/Berlin}") String timezone) {
        this.connector = connector;
        this.apiKeyStore = apiKeyStore;
        this.participantService = participantService;
        this.participantRepository = participantRepository;
        this.serviceRepository = serviceRepository;
        this.memberStatusService = memberStatusService;
        this.zone = ZoneId.of(timezone);
    }

    /**
     * Reads the member list with the given Vereinsflieger credentials, or without credentials with the Vereinsflieger
     * session of the app sign in of {@code username}, and compares it with the participants. {@code 409} without API
     * key, {@code 428} without credentials and no usable session (enter them), {@code 400} credentials without password
     * or the sign in fails, {@code 403} if the account may not read the member
     * list, {@code 502} if Vereinsflieger cannot be reached.
     */
    public ParticipantDiff importMembers(VFMemberImportRequest request, String username) {
        if (!apiKeyStore.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No Vereinsflieger API key set");
        }
        boolean withCredentials = request != null && request.hasCredentials();
        if (withCredentials && (request.password() == null || request.password().isEmpty())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The password is required");
        }
        List<VFMember> members;
        try {
            members = withCredentials
                    ? connector.listMembers(new LoginRequest(request.username().trim(), request.password(), request.authSecret(), null))
                    : connector.listMembers(username);
        } catch (VFSessionExpiredException e) {
            throw new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED, "The Vereinsflieger credentials are required");
        } catch (BadCredentialsException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The sign in at Vereinsflieger failed");
        } catch (VFAccessDeniedException e) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The Vereinsflieger account may not read the member list");
        } catch (ResponseStatusException e) {
            throw e;
        } catch (RuntimeException e) {
            log.error("Vereinsflieger member list could not be read: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Vereinsflieger cannot be reached");
        }
        log.info("Vereinsflieger member import by {}: {} members read", username, members.size());
        return toDiff(members);
    }

    ParticipantDiff toDiff(List<VFMember> members) {
        ParticipantDiff diff = new ParticipantDiff();
        List<de.ct.manager.schedule.service.Service> services = serviceRepository.findAll();
        Map<String, de.ct.manager.schedule.service.Service> servicesByName = new LinkedHashMap<>();
        services.forEach(service -> servicesByName.putIfAbsent(normalize(service.getServicename()), service));
        LocalDate today = LocalDate.now(zone);
        MemberStatusService.Rules rules = memberStatusService.rules();

        Map<String, int[]> counts = new LinkedHashMap<>();
        Map<String, AttributeMapping> mappingTemplate = new LinkedHashMap<>();
        Set<String> seenEmails = new HashSet<>();
        List<Participant> imported = new ArrayList<>();

        for (VFMember member : members) {
            String email = member.email() == null ? null : member.email().trim();
            if (email != null && email.isEmpty()) {
                email = null;
            }
            SkipReason reason = null;
            if (member.memberEnd() != null && member.memberEnd().isBefore(today)) {
                reason = SkipReason.LEFT;
            } else if (email == null) {
                reason = SkipReason.NO_EMAIL;
            } else if (seenEmails.contains(email.toLowerCase(Locale.ROOT))) {
                reason = SkipReason.DUPLICATE_EMAIL;
            } else if (member.birthday() == null) {
                reason = SkipReason.NO_BIRTHDAY;
            }

            if (reason == null) {
                seenEmails.add(email.toLowerCase(Locale.ROOT));
                imported.add(toParticipant(member, email, rules, services, servicesByName, counts, mappingTemplate));
            } else {
                // members who left can still be taken over one by one
                boolean takeable = reason == SkipReason.LEFT && email != null && member.birthday() != null;
                diff.getSkippedMembers().add(new SkippedMember(member.displayName(), email, reason, member.memberStatus(),
                        takeable ? toParticipant(member, email, rules, services, servicesByName, null, null) : null));
            }
        }

        // a skipped member sharing the e-mail of an imported one cannot become a participant of its own
        diff.setSkippedMembers(new ArrayList<>(diff.getSkippedMembers().stream()
                .map(skipped -> skipped.participant() != null && seenEmails.contains(skipped.email().toLowerCase(Locale.ROOT))
                        ? new SkippedMember(skipped.name(), skipped.email(), skipped.reason(), skipped.status(), null)
                        : skipped)
                .toList()));

        mappingTemplate.forEach((key, mapping) -> diff.getAttributeMappings()
                .add(new AttributeMapping(mapping.kind(), mapping.value(), counts.get(key)[0], mapping.service())));
        return participantService.compare(diff, imported);
    }

    /**
     * The participant a member becomes, with the defaults of the import. {@code counts}/{@code mappings} collect the
     * attribute mapping of imported members ({@code null} for skipped ones). Services only if the status adds the member
     * to the plans.
     */
    private Participant toParticipant(VFMember member, String email, MemberStatusService.Rules rules, List<de.ct.manager.schedule.service.Service> services,
            Map<String, de.ct.manager.schedule.service.Service> servicesByName, Map<String, int[]> counts, Map<String, AttributeMapping> mappings) {
        Set<de.ct.manager.schedule.service.Service> memberServices = new java.util.LinkedHashSet<>();
        collect(AttributeKind.FUNCTION, member.functions(), servicesByName, memberServices, counts, mappings);
        services.stream().filter(de.ct.manager.schedule.service.Service::isAddAtImport).forEach(memberServices::add);
        String status = member.memberStatus() == null || member.memberStatus().isBlank() ? null : member.memberStatus().trim();
        if (!rules.addsToSchedule(status)) {
            memberServices.clear();
        }

        Participant participant = new Participant();
        participant.setFirstname(member.firstname() == null ? "" : member.firstname());
        participant.setLastname(member.lastname() == null ? "" : member.lastname());
        // keep the spelling of an existing participant, the import page matches rows by e-mail
        participant.setEmail(participantRepository.findFirstByEmailIgnoreCase(email).map(Participant::getEmail).orElse(email));
        participant.setDateOfBirth(Date.from(member.birthday().atStartOfDay(ZoneId.systemDefault()).toInstant()));
        participant.setMemberSince(member.memberBegin());
        participant.setMemberStatus(status);
        participant.setRegistrationKey(UUID.randomUUID().toString());
        ServiceRangeDefaults range = participantService.serviceRangeDefaults();
        services.stream().filter(memberServices::contains)
            .forEach(service -> participant.addService(service, range.minAssignments(), range.maxAssignments()));
        return participant;
    }

    private static void collect(AttributeKind kind, List<String> values, Map<String, de.ct.manager.schedule.service.Service> servicesByName,
            Set<de.ct.manager.schedule.service.Service> memberServices, Map<String, int[]> counts, Map<String, AttributeMapping> mappings) {
        for (String value : values) {
            de.ct.manager.schedule.service.Service service = servicesByName.get(normalize(value));
            if (service != null) {
                memberServices.add(service);
            }
            if (counts == null) {
                continue;
            }
            String key = kind + ":" + normalize(value);
            counts.computeIfAbsent(key, k -> new int[1])[0]++;
            mappings.putIfAbsent(key, new AttributeMapping(kind, value, 0, service == null ? null : service.getServicename()));
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
