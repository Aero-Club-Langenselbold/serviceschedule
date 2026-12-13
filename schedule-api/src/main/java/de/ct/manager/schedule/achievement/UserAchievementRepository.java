package de.ct.manager.schedule.achievement;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import de.ct.manager.schedule.user.User;

public interface UserAchievementRepository extends JpaRepository<UserAchievement, String> {

    interface KeyCount {
        String getKey();

        long getCount();
    }

    /** Held by a member of the current club. */
    String BY_MEMBERS = "a.user.id IN (SELECT m.user.id FROM TenantMembership m WHERE m.deletedAt IS NULL)";

    interface UserKey {
        String getUserId();

        String getKey();
    }

    boolean existsByUserIdAndAchievementKey(String userId, String achievementKey);

    Optional<UserAchievement> findByUserAndAchievementKey(User user, String achievementKey);

    List<UserAchievement> findAllByUser(User user);

    List<UserAchievement> findAllByUserAndSeenAtIsNullOrderByUnlockedAtAscIdAsc(User user);

    /** How many members hold each achievement. */
    @Query("SELECT a.achievementKey AS key, COUNT(a) AS count FROM UserAchievement a WHERE " + BY_MEMBERS + " GROUP BY a.achievementKey")
    List<KeyCount> countHolders();

    /** Every achievement of every member, for the leaderboard. */
    @Query("SELECT a.user.id AS userId, a.achievementKey AS key FROM UserAchievement a WHERE " + BY_MEMBERS + "")
    List<UserKey> findAllOfActiveUsers();

    @Modifying
    @Query("DELETE FROM UserAchievement a WHERE a.user = :user")
    void deleteAllOfUser(User user);
}
