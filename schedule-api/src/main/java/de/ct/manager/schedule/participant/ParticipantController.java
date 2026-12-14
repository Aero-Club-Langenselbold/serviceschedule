package de.ct.manager.schedule.participant;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import de.ct.manager.schedule.plugins.vf.VFMemberImportRequest;
import de.ct.manager.schedule.plugins.vf.VFMemberImportService;
import de.ct.manager.schedule.settings.ServiceRangeDefaults;
import jakarta.validation.Valid;
import java.security.Principal;


@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/participant")
/** Members (participants): schedule administrators and member administrators ("Mitglieder-Admin"). */
public class ParticipantController {

    private final ParticipantService participantService;
    private final VFMemberImportService vfMemberImportService;

    public ParticipantController(ParticipantService participantService, VFMemberImportService vfMemberImportService) {
        this.participantService = participantService;
        this.vfMemberImportService = vfMemberImportService;
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<List<Participant>> listParticipants() {
        return ResponseEntity.ok(participantService.listParticipants());
    }

    @GetMapping("/page")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<Page<Participant>> listParticipants(@SortDefault.SortDefaults({
                @SortDefault(sort = "lastname", direction = org.springframework.data.domain.Sort.Direction.ASC),
                @SortDefault(sort = "firstname", direction = org.springframework.data.domain.Sort.Direction.ASC)
            }) @PageableDefault(size = 20) final Pageable pageable, @RequestParam(required = false) String search,
            @RequestParam(required = false) List<String> hideStatus, @RequestParam(defaultValue = "false") boolean hideNoStatus) {
        return ResponseEntity.ok(participantService.listParticipants(pageable, search, hideStatus, hideNoStatus));
    }

    @GetMapping("/fetch/{id}")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<Participant> getParticipant(@PathVariable String id) {
        return ResponseEntity.ok(participantService.getParticipant(id));
    }

    /** Members only ask for themselves; anything else is {@code 403}, whether there is such a member or not. */
    @GetMapping("/fetchByMail/{email:.+}")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE') or (hasAuthority('ROLE_USER') and #email.equalsIgnoreCase(authentication.name))")
    public ResponseEntity<Participant> getParticipantByEmail(@PathVariable String email) {
        return ResponseEntity.ok(participantService.getParticipantByEmail(email));
    }

    /** The range a newly given service gets (schedule settings), for the member forms. */
    @GetMapping("/service-range/defaults")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<ServiceRangeDefaults> getServiceRangeDefaults() {
        return ResponseEntity.ok(participantService.serviceRangeDefaults());
    }

    @PutMapping("/service-range")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<ServiceRangeResult> setServiceRange(@Valid @RequestBody ServiceRangeRequest request) {
        return ResponseEntity.ok(participantService.setServiceRange(request));
    }

    @PostMapping("/save")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<Participant> createOrUpdateParticipant(@RequestBody Participant participant) {
        return ResponseEntity.ok(participantService.createOrUpdateParticipant(participant));
    }

    @DeleteMapping("/delete/{id}")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<Void> deleteParticipant(@PathVariable String id) {
        participantService.deleteParticipant(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/import")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<ParticipantDiff> importParticipants(@RequestBody MultipartFile file) {
        try {
            return ResponseEntity.ok(participantService.importParticipants(file));
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    /**
     * Reads the Vereinsflieger member list and compares it with the participants, like the CSV import. Without
     * credentials (no body or no username) the Vereinsflieger session of the caller's sign in is used. {@code 409}
     * without Vereinsflieger API key, {@code 428} no usable session (send credentials), {@code 400} sign in failed,
     * {@code 403} the account may not read the member list, {@code 502} Vereinsflieger not reachable.
     */
    @PostMapping("/import/vereinsflieger")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<ParticipantDiff> importFromVereinsflieger(@RequestBody(required = false) VFMemberImportRequest request, Principal principal) {
        return ResponseEntity.ok(vfMemberImportService.importMembers(request, principal.getName()));
    }

    /** Takes over the new and changed participants of an import result in one go ("Alle übernehmen"). */
    @PostMapping("/import/accept")
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<ImportAcceptResult> acceptImport(@Valid @RequestBody ImportAcceptRequest request) {
        return ResponseEntity.ok(participantService.acceptImport(request.participants(), request.userEmails() == null ? List.of() : request.userEmails()));
    }
}
