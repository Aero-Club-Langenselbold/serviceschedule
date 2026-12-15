package de.ct.manager.schedule.plan;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.achievement.AchievementService;
import de.ct.manager.schedule.achievement.Achievements;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.participant.DateParticipantAvailability;
import de.ct.manager.schedule.service.Service;
import de.ct.manager.schedule.service.ServiceDate;
import de.ct.manager.schedule.settings.SettingConstants;
import de.ct.manager.schedule.settings.SettingsService;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;



@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/plan")
@RequiresModule(ClubModule.SCHEDULE)
public class PlanController {

    private final PlanService planService;
    private final SettingsService settingsService;
    private final AchievementService achievements;
    private final PlanDayCommentService dayComments;

    private final PlanPdfHeader pdfHeader;

    /** Body of {@code PUT /plan/{planId}/day-comments/{date}}: blank removes the comment. */
    public record DayCommentRequest(String comment) {
    }

    public PlanController(PlanService planService, SettingsService settingsService, AchievementService achievements, PlanDayCommentService dayComments, PlanPdfHeader pdfHeader) {
        this.planService = planService;
        this.pdfHeader = pdfHeader;
        this.settingsService = settingsService;
        this.achievements = achievements;
        this.dayComments = dayComments;
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<Plan>> listPlans() {
        return ResponseEntity.ok(planService.listPlans());
    }

    @GetMapping("/fetch/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Plan> getPlan(@PathVariable String id) {
        return ResponseEntity.ok(planService.getPlan(id));
    }

    @PostMapping("/save")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Plan> createOrUpdatePlan(@RequestBody Plan plan) {
        return ResponseEntity.ok(planService.createOrUpdatePlan(plan));
    }

    @PostMapping("/generate/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Plan> generatePlan(@PathVariable String id) {
        return ResponseEntity.ok(planService.generatePlan(id));
    }

    /** For good: there is no way to open a closed plan again. */
    @PostMapping("/close/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Plan> closePlan(@PathVariable String id) {
        return ResponseEntity.ok(planService.closePlan(id));
    }

    @GetMapping("/unfilled/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<UnfilledServiceDate>> getUnfilledServiceDates(@PathVariable String id) {
        return ResponseEntity.ok(planService.getUnfilledServiceDates(id));
    }

    @PostMapping("/updatePlanEntry/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<PlanEntry>> updatePlanEntry(@PathVariable String id, @RequestBody List<PlanEntry> planEntry) {
        return ResponseEntity.ok(planService.updatePlanEntry(id, planEntry));
    }

    @GetMapping("/download/pdf/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<byte[]> downloadPlanAsPdf(@PathVariable String id) {
        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=plan_" + id + ".pdf")
            .contentType(MediaType.APPLICATION_PDF)
            .body(planService.generatePlanPDF(id, dayComments.byDate(id), pdfHeader));
    }

    @GetMapping("/{planId}/day-comments")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<PlanDayCommentService.DayComment>> listDayComments(@PathVariable String planId) {
        return ResponseEntity.ok(dayComments.list(planId));
    }

    @PutMapping("/{planId}/day-comments/{date}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<PlanDayCommentService.DayComment>> setDayComment(@PathVariable String planId, @PathVariable LocalDate date,
            @RequestBody DayCommentRequest request) {
        return ResponseEntity.ok(dayComments.set(planId, date, request.comment()));
    }

    @GetMapping("/download/csv/{planId}/{serviceId}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<byte[]> downloadPlanAsCsv(@PathVariable String planId, @PathVariable String serviceId) {
        return ResponseEntity.ok()
            .header("Content-Disposition", "attachment; filename=plan_" + planId + "_" + serviceId + ".csv")
            .contentType(MediaType.TEXT_PLAIN)
            .body(planService.generatePlanCSV(planId, serviceId));
    }

    @DeleteMapping("/delete/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Void> deletePlan(@PathVariable String id) {
        planService.deletePlan(id);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/serviceDates/save/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<ServiceDate>> createOrUpdateServiceDate(@PathVariable String id, @RequestBody List<ServiceDate> serviceDates) {
        return ResponseEntity.ok(planService.addServiceDates(id, serviceDates));
    }

    @DeleteMapping("/serviceDates/delete/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Void> deleteServiceDate(@PathVariable String id) {
        planService.deleteServiceDate(id);
        return ResponseEntity.ok().build();
    }

    /** Members only answer for themselves ({@code 403} otherwise). */
    @PostMapping("/participantAvailability/save/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE') or "
            + "(hasAuthority('ROLE_USER') and @planService.areOwnAvailabilities(authentication.name, #participantAvailability))")
    public ResponseEntity<String> createOrUpdateParticipantAvailability(@PathVariable String id, @RequestBody List<DateParticipantAvailability> participantAvailability,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        String minValue = settingsService.getCommonSettingValue(SettingConstants.MIN_PARTICIPATION_COUNT);

        try {
            int minParticipationCount = Integer.parseInt(minValue);
            if (minParticipationCount > 0 && participantAvailability.size() < minParticipationCount && SecurityContextHolder.getContext().getAuthentication().getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_USER"))) {
                return ResponseEntity.badRequest().body("{\"message\": \"availabilities.invalid\", \"value\": \"" + minParticipationCount + "\"}");
            }
        } catch (NumberFormatException e) {
            return ResponseEntity.internalServerError().body("invalid setting value");
        }

        planService.addDateParticipantAvailability(id, participantAvailability);
        // own availabilities only: administrators entering them for somebody else earn nothing
        if (currentUser != null && participantAvailability.stream().map(DateParticipantAvailability::getParticipant)
                .anyMatch(participant -> participant != null && currentUser.getUsername().equalsIgnoreCase(participant.getEmail()))) {
            achievements.award(currentUser, Achievements.AVAILABILITIES_SAVED);
        }
        return ResponseEntity.ok().build();
    }

    @GetMapping("/participantAvailability/fetch/{planId}/{userId}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<DateParticipantAvailability>> getParticipantAvailability(@PathVariable String planId, @PathVariable String userId) {
        return ResponseEntity.ok(planService.getDateParticipantAvailability(planId, userId));
    }

    /** The availability matrix of a plan for schedule administrators: only members with at least one service. */
    @GetMapping("/availabilities/{planId}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<AvailabilityMatrix> getAvailabilityMatrix(@PathVariable String planId) {
        return ResponseEntity.ok(planService.getAvailabilityMatrix(planId));
    }

    @GetMapping("/participantAvailability/fetch/{planId}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<DateParticipantAvailability>> getAllParticipantAvailability(@PathVariable String planId) {
        return ResponseEntity.ok(planService.getDateParticipantAvailability(planId));
    }

    @GetMapping("/participantAvailability/fetch/{planId}/{serviceId}/{date}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<DateParticipantAvailability>> getAllParticipantAvailability(@PathVariable String planId, @PathVariable String serviceId, @PathVariable String date) {
        return ResponseEntity.ok(planService.getDateParticipantAvailability(planId, date, serviceId));
    }

    @GetMapping("/availableServices/{planId}/{date}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<Service>> getAvailableServices(@PathVariable String planId, @PathVariable String date) {
        return ResponseEntity.ok(planService.getAvailableServices(planId, date));
    }

}
