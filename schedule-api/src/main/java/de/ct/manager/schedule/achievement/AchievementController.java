package de.ct.manager.schedule.achievement;

import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.achievement.AchievementDtos.AchievementItem;
import de.ct.manager.schedule.achievement.AchievementDtos.AchievementOverview;
import de.ct.manager.schedule.achievement.AchievementDtos.AdminAchievement;
import de.ct.manager.schedule.achievement.AchievementDtos.Leaderboard;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.user.UserDetailsImpl;

/** Trophies of the signed in user (also kiosk sessions) and, for administrators, granting and revoking by hand. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/achievements")
@RequiresModule(ClubModule.ACHIEVEMENTS)
@PreAuthorize("isAuthenticated()")
public class AchievementController {

    private final AchievementService achievementService;

    public AchievementController(AchievementService achievementService) {
        this.achievementService = achievementService;
    }

    // Names and descriptions come in the language of the Accept-Language header (the UI sends its own), else English.

    @GetMapping
    public ResponseEntity<AchievementOverview> getOverview(@AuthenticationPrincipal UserDetailsImpl currentUser,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.ok(achievementService.getOverview(currentUser, acceptLanguage));
    }

    @GetMapping("/unseen")
    public ResponseEntity<List<AchievementItem>> getUnseen(@AuthenticationPrincipal UserDetailsImpl currentUser,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.ok(achievementService.getUnseen(currentUser, acceptLanguage));
    }

    @PutMapping("/{key}/seen")
    public ResponseEntity<Void> markSeen(@PathVariable String key, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        achievementService.markSeen(key, currentUser);
        return ResponseEntity.noContent().build();
    }

    /** The privacy policy is a page of another site, so the UI reports the click on its link (footer). */
    @PostMapping("/privacy-policy")
    public ResponseEntity<Void> privacyPolicyOpened(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        achievementService.award(currentUser, Achievements.PRIVACY_POLICY_OPENED);
        return ResponseEntity.noContent().build();
    }

    /** The browser calculates the wind triangle, so the UI reports the first one with values the member entered. */
    @PostMapping("/wind-triangle")
    @RequiresModule(ClubModule.FLIGHT_PREPARATION)
    public ResponseEntity<Void> windTriangleCalculated(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        achievementService.award(currentUser, Achievements.WIND_TRIANGLE_CALCULATED);
        return ResponseEntity.noContent().build();
    }

    /** The map is drawn by the browser, so the UI reports the first one that was shown with data. */
    @PostMapping("/thermal-forecast")
    @RequiresModule(ClubModule.FLIGHT_PREPARATION)
    public ResponseEntity<Void> thermalForecastViewed(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        achievementService.award(currentUser, Achievements.THERMAL_FORECAST_VIEWED);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/leaderboard")
    public ResponseEntity<Leaderboard> getLeaderboard(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(achievementService.getLeaderboard(currentUser));
    }

    @GetMapping("/users/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminAchievement>> getUserAchievements(@PathVariable String userId,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.ok(achievementService.getUserAchievements(userId, acceptLanguage));
    }

    @PutMapping("/users/{userId}/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminAchievement>> grant(@PathVariable String userId, @PathVariable String key,
            @AuthenticationPrincipal UserDetailsImpl currentUser,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.ok(achievementService.grant(userId, key, currentUser, acceptLanguage));
    }

    @DeleteMapping("/users/{userId}/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminAchievement>> revoke(@PathVariable String userId, @PathVariable String key,
            @RequestHeader(value = HttpHeaders.ACCEPT_LANGUAGE, required = false) String acceptLanguage) {
        return ResponseEntity.ok(achievementService.revoke(userId, key, acceptLanguage));
    }
}
