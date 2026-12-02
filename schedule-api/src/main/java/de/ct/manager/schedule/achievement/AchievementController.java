package de.ct.manager.schedule.achievement;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import de.ct.manager.schedule.achievement.AchievementDtos.AchievementItem;
import de.ct.manager.schedule.achievement.AchievementDtos.AchievementOverview;
import de.ct.manager.schedule.achievement.AchievementDtos.AdminAchievement;
import de.ct.manager.schedule.achievement.AchievementDtos.Leaderboard;
import de.ct.manager.schedule.user.UserDetailsImpl;

/** Trophies of the signed in user (also kiosk sessions) and, for administrators, granting and revoking by hand. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/achievements")
@PreAuthorize("isAuthenticated()")
public class AchievementController {

    private final AchievementService achievementService;

    public AchievementController(AchievementService achievementService) {
        this.achievementService = achievementService;
    }

    @GetMapping
    public ResponseEntity<AchievementOverview> getOverview(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(achievementService.getOverview(currentUser));
    }

    @GetMapping("/unseen")
    public ResponseEntity<List<AchievementItem>> getUnseen(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(achievementService.getUnseen(currentUser));
    }

    @PutMapping("/{key}/seen")
    public ResponseEntity<Void> markSeen(@PathVariable String key, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        achievementService.markSeen(key, currentUser);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/leaderboard")
    public ResponseEntity<Leaderboard> getLeaderboard(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(achievementService.getLeaderboard(currentUser));
    }

    @GetMapping("/users/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminAchievement>> getUserAchievements(@PathVariable String userId) {
        return ResponseEntity.ok(achievementService.getUserAchievements(userId));
    }

    @PutMapping("/users/{userId}/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminAchievement>> grant(@PathVariable String userId, @PathVariable String key,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(achievementService.grant(userId, key, currentUser));
    }

    @DeleteMapping("/users/{userId}/{key}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AdminAchievement>> revoke(@PathVariable String userId, @PathVariable String key) {
        return ResponseEntity.ok(achievementService.revoke(userId, key));
    }
}
