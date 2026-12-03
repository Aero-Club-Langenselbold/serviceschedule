package de.ct.manager.schedule.achievement;

import java.time.Instant;
import java.util.List;

import de.ct.manager.schedule.maintenance.MaintenanceDtos.Person;

public final class AchievementDtos {

    private AchievementDtos() {
    }

    /**
     * An achievement as its user sees it. Locked ones only show where they belong and how rare they are: key, icon,
     * name, description and date are null, so the condition never reaches the browser.
     *
     * @param position place in the catalog, a stable id for locked achievements
     * @param name     in the language of the request (else English)
     * @param percent  share of the users holding it, rounded to one decimal
     * @param points   what it counts on the leaderboard (by its current rarity)
     */
    public record AchievementItem(int position, String key, AchievementCategory category, boolean unlocked, Instant unlockedAt, String icon,
            String name, String description, double percent, Rarity rarity, int points) {
    }

    /** The trophy overview of the signed in user. */
    public record AchievementOverview(long userCount, int total, int unlocked, int points, List<AchievementItem> items) {
    }

    /** A line of the anonymised leaderboard; only the own line is marked. */
    public record LeaderboardRow(int rank, int points, int achievements, boolean me) {
    }

    /** All users that are not deleted, best first; ownRank is null for a user that is not listed (deleted). */
    public record Leaderboard(long userCount, Integer ownRank, List<LeaderboardRow> rows) {
    }

    /** An achievement of a user as administrators see it: everything, unlocked or not; texts in the language of the request. */
    public record AdminAchievement(String key, AchievementCategory category, String icon, String name, String description,
            double percent, Rarity rarity, boolean unlocked, Instant unlockedAt, Person grantedBy) {
    }
}
