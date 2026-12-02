package de.ct.manager.schedule.achievement;

/**
 * How rare an achievement is, by the share of users (not deleted) holding it. The thresholds are inclusive at the
 * lower end: more than 50 % is common, 20–50 % uncommon, 5–20 % rare, below 5 % ultra rare. The points rank the users
 * on the leaderboard, so they follow the current rarity.
 */
public enum Rarity {
    COMMON(10),
    UNCOMMON(20),
    RARE(50),
    ULTRA_RARE(100);

    private final int points;

    Rarity(int points) {
        this.points = points;
    }

    public int getPoints() {
        return points;
    }

    /** @param percent share of the users holding the achievement, 0–100 */
    public static Rarity of(double percent) {
        if (percent > 50) {
            return COMMON;
        }
        if (percent >= 20) {
            return UNCOMMON;
        }
        if (percent >= 5) {
            return RARE;
        }
        return ULTRA_RARE;
    }

    /** Share of {@code holders} among {@code users} in percent; 0 without users. */
    public static double percent(long holders, long users) {
        return users <= 0 ? 0 : holders * 100.0 / users;
    }
}
