package de.ct.manager.schedule.adminaccess;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.user.User;

public interface AdminInvitationRepository extends JpaRepository<AdminInvitation, String> {

    Optional<AdminInvitation> findByTokenHash(String tokenHash);

    @Modifying
    @Query("DELETE FROM AdminInvitation i WHERE i.user = :user AND i.usedAt IS NULL")
    void deleteOpenOfUser(User user);

    @Modifying
    @Query("DELETE FROM AdminInvitation i WHERE i.user = :user AND i.createdBy = :createdBy AND i.usedAt IS NULL")
    void deleteOpenOfUserBy(User user, User createdBy);

    @Modifying
    @Query("DELETE FROM AdminInvitation i WHERE i.user = :user")
    void deleteAllOfUser(User user);
}
