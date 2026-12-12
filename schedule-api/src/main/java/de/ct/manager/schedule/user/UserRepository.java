package de.ct.manager.schedule.user;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserRepository extends JpaRepository<User, String> {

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

    /** Users holding the role, not deleted. */
    @Query("SELECT DISTINCT u FROM User u JOIN u.roles r WHERE r.name = :role AND u.deletedAt IS NULL")
    List<User> findAllWithRole(UserRole role);

    /** Users that were not deleted (deleted ones stay as anonymised rows, see {@link User#getDeletedAt()}). */
    List<User> findAllByDeletedAtIsNull();

    Page<User> findAllByDeletedAtIsNull(Pageable pageable);

    Optional<User> findByIdAndDeletedAtIsNull(String id);

    long countByDeletedAtIsNull();

    @Query("SELECT u.id FROM User u WHERE u.deletedAt IS NULL")
    List<String> findAllIdsByDeletedAtIsNull();

    /** Users granted the right explicitly; administrators hold every right through the hierarchy and are not included. */
    @Query("SELECT u FROM User u WHERE :permission MEMBER OF u.permissions")
    List<User> findAllWithPermission(UserPermission permission);

    boolean existsByUsername(String username);

    @Query("SELECT u FROM User u WHERE u.deletedAt IS NULL AND ("
            + "LOWER(u.username) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "u.username IN (SELECT p.email FROM Participant p WHERE "
            + "LOWER(p.firstname) LIKE LOWER(CONCAT('%', :search, '%')) OR "
            + "LOWER(p.lastname) LIKE LOWER(CONCAT('%', :search, '%'))))")
    Page<User> findAll(Pageable pageable, String search);

}
