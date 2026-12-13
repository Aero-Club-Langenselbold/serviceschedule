package de.ct.manager.schedule.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/** Memberships of the current club only (Hibernate {@code @TenantId}). */
public interface TenantMembershipRepository extends JpaRepository<TenantMembership, String> {

    /** Also one that ended. */
    @EntityGraph(attributePaths = { "user", "roles", "permissions" })
    Optional<TenantMembership> findByUser_Id(String userId);

    /** Also the ones that ended. */
    @EntityGraph(attributePaths = { "user", "roles", "permissions" })
    List<TenantMembership> findAllByUser_IdIn(Collection<String> userIds);

    @EntityGraph(attributePaths = { "user", "roles", "permissions" })
    List<TenantMembership> findAllByDeletedAtIsNull();
}
