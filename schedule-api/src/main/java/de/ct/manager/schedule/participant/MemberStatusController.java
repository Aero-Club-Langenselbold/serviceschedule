package de.ct.manager.schedule.participant;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Member statuses and what they mean for the service plans. Schedule administrators maintain them (settings tab
 * "Dienstplan-Administration"); member administrators read them for the member list.
 */
@RestController
@RequestMapping("/settings/member-statuses")
public class MemberStatusController {

    private final MemberStatusService memberStatusService;

    public MemberStatusController(MemberStatusService memberStatusService) {
        this.memberStatusService = memberStatusService;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('PERMISSION_SCHEDULE_MANAGE', 'PERMISSION_MEMBER_MANAGE')")
    public ResponseEntity<List<MemberStatusResponse>> list() {
        return ResponseEntity.ok(memberStatusService.list());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<MemberStatusResponse>> save(@Valid @RequestBody MemberStatusSettingsRequest request) {
        return ResponseEntity.ok(memberStatusService.save(request.statuses()));
    }
}
