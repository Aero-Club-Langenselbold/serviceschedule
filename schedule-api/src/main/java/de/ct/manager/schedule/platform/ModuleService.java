package de.ct.manager.schedule.platform;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.ModulesChanged;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.TenantMembershipRepository;
import de.ct.manager.schedule.user.UserPermission;
import lombok.extern.slf4j.Slf4j;

/**
 * Switches the modules of the current club. Switching off deletes no data: with the module back everything is there again,
 * except the rights, which the administrators of the club grant anew.
 * <p>
 * Super administrators switch the modules of any club: {@code PlatformClubService} enters it first.
 */
@Slf4j
@Service
public class ModuleService {

    private final Tenants tenants;
    private final CurrentTenant currentTenant;
    private final TenantMembershipRepository membershipRepository;
    private final ApplicationEventPublisher events;

    public ModuleService(Tenants tenants, CurrentTenant currentTenant, TenantMembershipRepository membershipRepository, ApplicationEventPublisher events) {
        this.tenants = tenants;
        this.currentTenant = currentTenant;
        this.membershipRepository = membershipRepository;
        this.events = events;
    }

    /** A right a member lost, because the last module it administers was switched off. */
    public record RevokedRight(String userId, UserPermission permission) {
    }

    /** What {@link #setModules} would take away, without changing anything. */
    @Transactional(readOnly = true)
    public List<RevokedRight> rightsLostWith(Set<ClubModule> wanted) {
        List<RevokedRight> lost = new ArrayList<>();
        for (TenantMembership membership : membershipRepository.findAll()) {
            lostBy(membership, wanted).forEach(permission -> lost.add(new RevokedRight(membership.getUser().getId(), permission)));
        }
        return lost;
    }

    private static List<UserPermission> lostBy(TenantMembership membership, Set<ClubModule> wanted) {
        return membership.getPermissions().stream().filter(permission -> !permission.isGrantable(wanted)).sorted().toList();
    }

    /** Sets the modules the club uses and takes away the rights that administer none of them any more. */
    @Transactional
    public List<RevokedRight> setModules(Set<ClubModule> wanted) {
        String tenantId = currentTenant.id();
        Set<ClubModule> before = tenants.modules(tenantId);
        Set<ClubModule> on = without(wanted, before);
        Set<ClubModule> off = without(before, wanted);
        if (on.isEmpty() && off.isEmpty()) {
            return List.of();
        }
        tenants.setModules(tenantId, wanted);

        List<RevokedRight> revoked = new ArrayList<>();
        for (TenantMembership membership : membershipRepository.findAll()) {
            List<UserPermission> lost = lostBy(membership, wanted);
            if (!lost.isEmpty()) {
                lost.forEach(membership.getPermissions()::remove);
                membershipRepository.save(membership);
                lost.forEach(permission -> revoked.add(new RevokedRight(membership.getUser().getId(), permission)));
            }
        }
        events.publishEvent(new ModulesChanged(on, off));
        log.info("Modules of the club {}: on {}, off {}, revoked {}", tenantId, on, off, revoked);
        return revoked;
    }

    private static Set<ClubModule> without(Set<ClubModule> modules, Set<ClubModule> others) {
        Set<ClubModule> result = EnumSet.noneOf(ClubModule.class);
        result.addAll(modules);
        result.removeAll(others);
        return result;
    }
}
