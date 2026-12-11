package de.ct.manager.schedule.request;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort.Direction;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.SortDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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

/** The bug list, see {@link RequestService} for who may do what. */
@CrossOrigin(origins = "*", maxAge = 3600)
@RestController
@RequestMapping("/request")
public class RequestController {

    private final RequestService requestService;
    private final AchievementService achievements;

    public RequestController(RequestService requestService, AchievementService achievements) {
        this.requestService = requestService;
        this.achievements = achievements;
    }

    @GetMapping("/list")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'ROLE_SUPER_ADMIN', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<List<Request>> listRequests(@AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(requestService.getRequests(currentUser));
    }

    @GetMapping("/page")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'ROLE_SUPER_ADMIN', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Page<Request>> getRequestsByPage(@SortDefault(sort = "createdAt", direction = Direction.DESC) @PageableDefault(size = 20) final Pageable pageable,
            @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(requestService.getRequestsByPage(pageable, currentUser));
    }

    @GetMapping("/fetch/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'ROLE_SUPER_ADMIN', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Request> getRequest(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(requestService.getRequest(id, currentUser));
    }

    @DeleteMapping("/delete/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'ROLE_SUPER_ADMIN', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Void> deleteRequest(@PathVariable String id, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        requestService.deleteRequest(id, currentUser);
        return ResponseEntity.ok().build();
    }

    /** Creates a request, or changes headline, description and type of an existing one; never the status. */
    @PostMapping("/save")
    @PreAuthorize("hasAnyAuthority('ROLE_USER', 'ROLE_SUPER_ADMIN', 'PERMISSION_SCHEDULE_MANAGE')")
    public ResponseEntity<Request> createOrUpdateRequest(@RequestBody Request request, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        // the entity carries a fresh id from its constructor, so a new request is one that does not exist yet
        if (requestService.exists(request.getId())) {
            return ResponseEntity.ok(requestService.updateRequest(request, currentUser));
        }
        Request saved = requestService.createRequest(request, currentUser);
        achievements.award(currentUser, Achievements.REQUEST_REPORTED);
        return ResponseEntity.ok(saved);
    }

    public record StatusRequest(RequestStatus status) {
    }

    /** Only super administrators set the status (also closing or rejecting with a comment, see RequestCommentService). */
    @PutMapping("/{id}/status")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Request> changeStatus(@PathVariable String id, @RequestBody StatusRequest body, @AuthenticationPrincipal UserDetailsImpl currentUser) {
        return ResponseEntity.ok(requestService.changeStatus(id, body.status(), currentUser));
    }
}
