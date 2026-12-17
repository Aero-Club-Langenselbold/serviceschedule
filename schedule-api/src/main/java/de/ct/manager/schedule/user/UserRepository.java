package de.ct.manager.schedule.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, String> {

    /** Without the closing bracket, for further conditions on the membership {@code m}. */
    String MEMBERS_WHERE = "FROM User u WHERE u.deletedAt IS NULL AND u.id IN (SELECT m.user.id FROM TenantMembership m WHERE m.deletedAt IS NULL";
    String MEMBERS = MEMBERS_WHERE + ")";

    Optional<User> findByUsername(String username);

    /** The user of an e-mail address, ignoring case (members are linked to users that way). */
    Optional<User> findFirstByUsernameIgnoreCaseAndDeletedAtIsNull(String username);

    /**
     * Uses up a one-time code: only one of several requests with the same code gets 1 back, later ones and codes older
     * than the last one get 0.
     */
    @Modifying
    @Query("UPDATE User u SET u.totpLastStep = :step WHERE u.id = :id AND (u.totpLastStep IS NULL OR u.totpLastStep < :step)")
    int useTotpStep(String id, long step);

    /** The super administrators of the platform, not deleted. */
    List<User> findAllBySuperAdminIsTrueAndDeletedAtIsNull();

    Optional<User> findByIdAndDeletedAtIsNull(String id);

    // --- members of the current club: accounts with a membership there that did not end

    @Query("SELECT u " + MEMBERS)
    List<User> findAllMembers();

    @Query("SELECT u " + MEMBERS)
    Page<User> findMembers(Pageable pageable);

    @Query("SELECT u " + MEMBERS + " AND u.id = :id")
    Optional<User> findMember(String id);

    @Query("SELECT COUNT(u) > 0 " + MEMBERS + " AND LOWER(u.username) = LOWER(:username)")
    boolean existsMember(String username);

    /** The user the club added under this e-mail address (ignoring case) and who has not signed in yet. */
    @Query("SELECT u " + MEMBERS_WHERE + " AND m.pending = TRUE) AND LOWER(u.username) = LOWER(:username)")
    Optional<User> findPendingMember(String username);

    /** Without the ones the club added and who have not signed in yet. */
    @Query("SELECT u " + MEMBERS_WHERE + " AND m.pending = FALSE)")
    List<User> findSignedInMembers();

    /** Without the ones who never signed in, they are no competitors for trophies. */
    @Query("SELECT u.id " + MEMBERS_WHERE + " AND m.pending = FALSE)")
    List<String> findMemberIds();

    @Query("SELECT COUNT(u) " + MEMBERS_WHERE + " AND m.pending = FALSE)")
    long countMembers();

    /** Members granted the role in the current club. */
    @Query("SELECT u " + MEMBERS_WHERE + " AND :role MEMBER OF m.roles)")
    List<User> findMembersWithRole(UserRole role);

    /** Members granted the right explicitly; administrators hold every right through the hierarchy and are not included. */
    @Query("SELECT u " + MEMBERS_WHERE + " AND :permission MEMBER OF m.permissions)")
    List<User> findMembersWithPermission(UserPermission permission);

    boolean existsByUsername(String username);

    @Query("SELECT u " + MEMBERS + " AND ("
            + "LOWER(u.username) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "u.username IN (SELECT p.email FROM Participant p WHERE "
            + "LOWER(p.firstname) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "LOWER(p.lastname) LIKE LOWER(CONCAT('%', :search, '%'))))")
    Page<User> findMembers(Pageable pageable, String search);

}
