package de.ct.manager.schedule.achievement;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import de.ct.manager.schedule.achievement.AchievementDtos.AchievementItem;
import de.ct.manager.schedule.achievement.AchievementDtos.AchievementOverview;
import de.ct.manager.schedule.achievement.AchievementDtos.AdminAchievement;
import de.ct.manager.schedule.achievement.AchievementDtos.Leaderboard;
import de.ct.manager.schedule.achievement.AchievementDtos.LeaderboardRow;
import de.ct.manager.schedule.maintenance.MaintenanceAccess;
import de.ct.manager.schedule.maintenance.MaintenanceAccess.Names;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import lombok.extern.slf4j.Slf4j;

/**
 * Achievements ("Trophäen"): other modules call {@link #award} when a user earned one; every user unlocks every
 * achievement once. Rarity is the share of users (not deleted) holding an achievement.
 */
@Slf4j
@Service
public class AchievementService {

    private final UserAchievementRepository achievementRepository;
    private final UserRepository userRepository;
    private final AchievementCatalog catalog;
    private final AchievementTexts texts;
    private final MaintenanceAccess access;
    private final TransactionTemplate newTransaction;
    private final ModuleAccess modules;

    public AchievementService(UserAchievementRepository achievementRepository, UserRepository userRepository, AchievementCatalog catalog,
            AchievementTexts texts, MaintenanceAccess access, PlatformTransactionManager transactionManager,
            ModuleAccess modules) {
        this.achievementRepository = achievementRepository;
        this.userRepository = userRepository;
        this.catalog = catalog;
        this.texts = texts;
        this.access = access;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.modules = modules;
    }

    // --- awarding (called by the other modules)

    /** {@link #award(User, String)} for the signed in user (also kiosk sessions). */
    public void award(UserDetailsImpl currentUser, String key) {
        if (currentUser != null) {
            userRepository.findByUsername(currentUser.getUsername()).ifPresent(user -> award(user, key));
        }
    }

    /**
     * Unlocks the achievement for the user unless they hold it already. Inside a transaction it is stored after the
     * commit in a transaction of its own, so an action that fails earns nothing and a failing award never breaks the
     * action. Does nothing for deleted users, for super administrators working as the club and in clubs without trophies.
     *
     * @throws IllegalArgumentException for a key that is not in the catalog (a programming error)
     */
    public void award(User user, String key) {
        requireKnown(key);
        if (user == null || user.isDeleted() || !modules.isActive(ClubModule.ACHIEVEMENTS) || userRepository.findMember(user.getId()).isEmpty()) {
            return;
        }
        String userId = user.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    unlockQuietly(userId, key);
                }
            });
        } else {
            unlockQuietly(userId, key);
        }
    }

    /** Whether the user holds the achievement; lets callers skip expensive checks for achievements already unlocked. */
    @Transactional(readOnly = true)
    public boolean has(User user, String key) {
        return user != null && achievementRepository.existsByUserIdAndAchievementKey(user.getId(), key);
    }

    private void unlockQuietly(String userId, String key) {
        try {
            newTransaction.executeWithoutResult(status -> unlock(userId, key, null));
        } catch (DataIntegrityViolationException e) {
            // unlocked at the same moment by a parallel request: the user holds it, which is all that counts
            log.debug("Achievement {} of user {} was unlocked concurrently", key, userId);
        } catch (RuntimeException e) {
            log.warn("Could not award achievement {} to user {}", key, userId, e);
        }
    }

    /** Stores the achievement if the user does not hold it yet; true if it was new. */
    private boolean unlock(String userId, String key, User grantedBy) {
        if (achievementRepository.existsByUserIdAndAchievementKey(userId, key)) {
            return false;
        }
        User user = userRepository.findMember(userId).orElse(null);
        if (user == null) {
            return false;
        }
        UserAchievement achievement = new UserAchievement();
        achievement.setUser(user);
        achievement.setAchievementKey(key);
        achievement.setUnlockedAt(Instant.now());
        achievement.setGrantedBy(grantedBy);
        achievementRepository.saveAndFlush(achievement);
        return true;
    }

    // --- the signed in user

    /**
     * The trophies of the signed in user.
     *
     * @param acceptLanguage {@code Accept-Language} header of the request, picks the language of the texts
     */
    @Transactional(readOnly = true)
    public AchievementOverview getOverview(UserDetailsImpl currentUser, String acceptLanguage) {
        User user = access.currentUser(currentUser);
        String language = texts.language(acceptLanguage);
        Stats stats = stats();
        Map<String, UserAchievement> own = ownAchievements(user);
        List<AchievementItem> items = new ArrayList<>();
        List<AchievementDefinition> definitions = available();
        for (int position = 0; position < definitions.size(); position++) {
            items.add(toItem(position, definitions.get(position), own.get(definitions.get(position).key()), stats, language));
        }
        int unlocked = (int) items.stream().filter(AchievementItem::unlocked).count();
        int points = items.stream().filter(AchievementItem::unlocked).mapToInt(AchievementItem::points).sum();
        return new AchievementOverview(stats.userCount(), items.size(), unlocked, points, items);
    }

    /** Achievements unlocked since the user last saw the toast, oldest first. */
    @Transactional(readOnly = true)
    public List<AchievementItem> getUnseen(UserDetailsImpl currentUser, String acceptLanguage) {
        User user = access.currentUser(currentUser);
        List<String> keys = available().stream().map(AchievementDefinition::key).toList();
        List<UserAchievement> unseen = achievementRepository.findAllByUserAndSeenAtIsNullOrderByUnlockedAtAscIdAsc(user).stream()
                .filter(achievement -> keys.contains(achievement.getAchievementKey())).toList();
        if (unseen.isEmpty()) {
            return List.of();
        }
        Stats stats = stats();
        String language = texts.language(acceptLanguage);
        return unseen.stream().map(achievement -> {
            AchievementDefinition definition = catalog.find(achievement.getAchievementKey()).orElseThrow();
            return toItem(keys.indexOf(definition.key()), definition, achievement, stats, language);
        }).toList();
    }

    /** The toast was shown; it does not come again (also not on other devices). */
    @Transactional
    public void markSeen(String key, UserDetailsImpl currentUser) {
        UserAchievement achievement = achievementRepository.findByUserAndAchievementKey(access.currentUser(currentUser), key)
                .orElseThrow(() -> MaintenanceAccess.notFound("Achievement"));
        if (achievement.getSeenAt() == null) {
            achievement.setSeenAt(Instant.now());
        }
    }

    /**
     * Every user that is not deleted, ranked by the points of their achievements (equal points share a rank). No names:
     * the user only learns their own place.
     */
    @Transactional(readOnly = true)
    public Leaderboard getLeaderboard(UserDetailsImpl currentUser) {
        User user = access.currentUser(currentUser);
        Stats stats = stats();
        Set<String> available = available().stream().map(AchievementDefinition::key).collect(Collectors.toSet());
        Map<String, List<String>> keysByUser = achievementRepository.findAllOfActiveUsers().stream()
                .filter(row -> available.contains(row.getKey()))
                .collect(Collectors.groupingBy(UserAchievementRepository.UserKey::getUserId,
                        Collectors.mapping(UserAchievementRepository.UserKey::getKey, Collectors.toList())));

        record Score(String userId, int points, int achievements) {
        }
        List<Score> scores = userRepository.findMemberIds().stream().map(userId -> {
            List<String> keys = keysByUser.getOrDefault(userId, List.of());
            return new Score(userId, keys.stream().mapToInt(key -> stats.rarity(key).getPoints()).sum(), keys.size());
        }).sorted(Comparator.comparingInt(Score::points).reversed()
                .thenComparing(Comparator.comparingInt(Score::achievements).reversed())
                // within equal scores the own line comes first, the order of the others does not tell anything
                .thenComparing(score -> !score.userId().equals(user.getId()))
                .thenComparing(Score::userId))
                .toList();

        List<LeaderboardRow> rows = new ArrayList<>();
        Integer ownRank = null;
        for (int index = 0; index < scores.size(); index++) {
            Score score = scores.get(index);
            int rank = index > 0 && scores.get(index - 1).points() == score.points() ? rows.get(index - 1).rank() : index + 1;
            boolean me = score.userId().equals(user.getId());
            if (me) {
                ownRank = rank;
            }
            rows.add(new LeaderboardRow(rank, score.points(), score.achievements(), me));
        }
        return new Leaderboard(stats.userCount(), ownRank, rows);
    }

    // --- administrators

    /** All achievements of the catalog with the state of the user, for granting and revoking by hand. */
    @Transactional(readOnly = true)
    public List<AdminAchievement> getUserAchievements(String userId, String acceptLanguage) {
        User user = findUser(userId);
        String language = texts.language(acceptLanguage);
        Stats stats = stats();
        Map<String, UserAchievement> own = ownAchievements(user);
        Names names = access.names(own.values().stream().map(UserAchievement::getGrantedBy).filter(Objects::nonNull).toList());
        return available().stream().map(definition -> {
            UserAchievement achievement = own.get(definition.key());
            double percent = stats.percent(definition.key());
            AchievementText text = texts.of(definition.key(), language);
            return new AdminAchievement(definition.key(), definition.category(), definition.icon(), text.name(), text.description(),
                    round(percent), Rarity.of(percent), achievement != null, achievement == null ? null : achievement.getUnlockedAt(),
                    achievement == null ? null : names.of(achievement.getGrantedBy()));
        }).toList();
    }

    /** Grants the achievement by hand (e.g. something done before the trophy existed); the user gets the toast. */
    @Transactional
    public List<AdminAchievement> grant(String userId, String key, UserDetailsImpl currentUser, String acceptLanguage) {
        requireCatalogKey(key);
        User user = findUser(userId);
        unlock(user.getId(), key, access.currentUser(currentUser));
        return getUserAchievements(userId, acceptLanguage);
    }

    /** Takes back an achievement granted by mistake. */
    @Transactional
    public List<AdminAchievement> revoke(String userId, String key, String acceptLanguage) {
        requireCatalogKey(key);
        User user = findUser(userId);
        achievementRepository.findByUserAndAchievementKey(user, key).ifPresent(achievementRepository::delete);
        achievementRepository.flush();
        return getUserAchievements(userId, acceptLanguage);
    }

    // --- helpers

    private Map<String, UserAchievement> ownAchievements(User user) {
        return achievementRepository.findAllByUser(user).stream()
                .filter(achievement -> catalog.contains(achievement.getAchievementKey()))
                .collect(Collectors.toMap(UserAchievement::getAchievementKey, Function.identity()));
    }

    private AchievementItem toItem(int position, AchievementDefinition definition, UserAchievement achievement, Stats stats, String language) {
        double percent = stats.percent(definition.key());
        Rarity rarity = Rarity.of(percent);
        if (achievement == null) {
            return new AchievementItem(position, null, definition.category(), false, null, null, null, null, round(percent), rarity,
                    rarity.getPoints());
        }
        AchievementText text = texts.of(definition.key(), language);
        return new AchievementItem(position, definition.key(), definition.category(), true, achievement.getUnlockedAt(), definition.icon(),
                text.name(), text.description(), round(percent), rarity, rarity.getPoints());
    }

    private Stats stats() {
        Map<String, Long> holders = new HashMap<>();
        achievementRepository.countHolders().forEach(row -> holders.put(row.getKey(), row.getCount()));
        return new Stats(userRepository.countMembers(), holders);
    }

    private record Stats(long userCount, Map<String, Long> holders) {

        double percent(String key) {
            return Rarity.percent(holders.getOrDefault(key, 0L), userCount);
        }

        Rarity rarity(String key) {
            return Rarity.of(percent(key));
        }
    }

    static double round(double percent) {
        return Math.round(percent * 10) / 10.0;
    }

    private User findUser(String userId) {
        return userRepository.findMember(userId).orElseThrow(() -> MaintenanceAccess.notFound("User"));
    }

    private void requireKnown(String key) {
        if (!catalog.contains(key)) {
            throw new IllegalArgumentException("Unknown achievement " + key);
        }
    }

    /** The achievements of the modules the club uses, in the order of the overview. */
    private List<AchievementDefinition> available() {
        Set<ClubModule> active = modules.active();
        return catalog.all().stream().filter(definition -> definition.isAvailable(active)).toList();
    }

    private void requireCatalogKey(String key) {
        if (available().stream().noneMatch(definition -> definition.key().equals(key))) {
            throw MaintenanceAccess.notFound("Achievement");
        }
    }

}
