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

    interface UserKey {
        String getUserId();

        String getKey();
    }

    boolean existsByUserIdAndAchievementKey(String userId, String achievementKey);

    Optional<UserAchievement> findByUserAndAchievementKey(User user, String achievementKey);

    List<UserAchievement> findAllByUser(User user);

    List<UserAchievement> findAllByUserAndSeenAtIsNullOrderByUnlockedAtAscIdAsc(User user);

    /** How many users (not deleted) hold each achievement. */
    @Query("SELECT a.achievementKey AS key, COUNT(a) AS count FROM UserAchievement a WHERE a.user.deletedAt IS NULL GROUP BY a.achievementKey")
    List<KeyCount> countHolders();

    /** Every achievement of every user that is not deleted, for the leaderboard. */
    @Query("SELECT a.user.id AS userId, a.achievementKey AS key FROM UserAchievement a WHERE a.user.deletedAt IS NULL")
    List<UserKey> findAllOfActiveUsers();

    @Modifying
    @Query("DELETE FROM UserAchievement a WHERE a.user = :user")
    void deleteAllOfUser(User user);
}
