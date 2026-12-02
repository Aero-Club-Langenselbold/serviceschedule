package de.ct.manager.schedule.settings;

import java.time.LocalDate;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.plan.Plan;
import de.ct.manager.schedule.plan.PlanService;


@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/settings")
public class SettingsController {

    private final SettingsService settingsService;
    private final PlanService planService;

    public SettingsController(SettingsService settingsService, PlanService planService) {
        this.settingsService = settingsService;
        this.planService = planService;
    }

    @GetMapping("/selected-state")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<SelectedState> getSelectedState() {
        return ResponseEntity.ok(settingsService.getSelectedState());
    }

    @GetMapping("/common-settings")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<CommonSettings>> getAllCommonSettings() {
        return ResponseEntity.ok(settingsService.getAllCommonSettings());
    }

    /** A public common setting ({@link SettingConstants#PUBLIC_KEYS}), also without signing in; any other key is 404. */
    @GetMapping("/common-setting/{key}")
    public ResponseEntity<CommonSettings> getCommonSetting(@PathVariable String key) {
        if (!SettingConstants.PUBLIC_KEYS.contains(key)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Unknown setting");
        }
        return ResponseEntity.ok(settingsService.getCommonSetting(key));
    }

    @PostMapping("/common-settings")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<CommonSettings>> saveCommonSettings(@RequestBody List<CommonSettings> commonSettings) {
        return ResponseEntity.ok(settingsService.saveCommonSettings(commonSettings));
    }

    @PostMapping("/selected-state")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<SelectedState> saveSelectedState(@RequestBody SelectedState selectedState) {
        return ResponseEntity.ok(settingsService.saveSelectedState(selectedState));
    }

    /** Settings of the service plans (e.g. the minimum number of available days); schedule administrators. */
    @GetMapping("/schedule")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<CommonSettings>> getScheduleSettings() {
        return ResponseEntity.ok(settingsService.getScheduleSettings());
    }

    @PutMapping("/schedule")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<CommonSettings>> saveScheduleSettings(@RequestBody List<CommonSettings> settings) {
        return ResponseEntity.ok(settingsService.saveScheduleSettings(settings));
    }

    @GetMapping("/countries")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Iterable<Country>> findAllCountries() {
        return ResponseEntity.ok(settingsService.findAllCountries());
    }

    @GetMapping("/states/{countryId}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Iterable<State>> findAllStatesByCountry(@PathVariable String countryId) {
        return ResponseEntity.ok(settingsService.findAllStatesByCountry(countryId));
    }

    @GetMapping("/holidays/{planId}")
    @PreAuthorize("hasAuthority('PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Iterable<LocalDate>> calculateHolidayDates(@PathVariable String planId) {
        Plan plan = planService.getPlan(planId);
        if (plan == null) {
            return ResponseEntity.badRequest().build();
        }
        List<Holiday> holidays = settingsService.getSelectedState().getState().getHolidays();

        return ResponseEntity.ok(settingsService.calculateHolidayDates(holidays, plan.getDateFrom(), plan.getDateUntil()));
    }

}
