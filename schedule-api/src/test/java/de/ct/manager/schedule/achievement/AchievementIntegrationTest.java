package de.ct.manager.schedule.achievement;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.context.jdbc.SqlMergeMode;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.user.UserService;
import de.ct.manager.schedule.util.AbstractIntegrationTest;

/**
 * Trophies with a catalog of three test achievements: awarding once, hiding locked ones, rarity by the share of users,
 * the toast, the anonymised leaderboard, granting by administrators, kiosk sessions and the language of the texts
 * (GAMMA has no German text, it falls back to English).
 */
@SuppressWarnings("null") // null warnings in assertions are false-positives
@SqlMergeMode(SqlMergeMode.MergeMode.MERGE)
@Sql(statements = {
    "DELETE FROM user_achievement",
    "DELETE FROM tenant_membership_role WHERE membership_id NOT IN ('1234', '5678')",
    "DELETE FROM auth_user WHERE id NOT IN ('1234', '5678')"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class AchievementIntegrationTest extends AbstractIntegrationTest {

    static final String ALPHA = "ALPHA";
    static final String BETA = "BETA";
    static final String GAMMA = "GAMMA";

    private static final String USER_ID = "1234";
    private static final String ADMIN_ID = "5678";
    private static final String ROLE_USER = "ROLE_USER";
    /** Eight more members, so ten users are the base of the shares. */
    private static final List<String> MEMBERS = List.of("9101", "9102", "9103", "9104", "9105", "9106", "9107", "9108");

    @TestConfiguration
    static class TestCatalog {

        @Bean
        @Primary
        AchievementCatalog testAchievementCatalog() {
            return new AchievementCatalog(List.of(
                    new AchievementDefinition(ALPHA, AchievementCategory.GENERAL, "i-lucide-trophy"),
                    new AchievementDefinition(BETA, AchievementCategory.MAINTENANCE, "i-lucide-trophy"),
                    new AchievementDefinition(GAMMA, AchievementCategory.OPERATIONS, "i-lucide-trophy")));
        }

        @Bean
        @Primary
        AchievementTexts testAchievementTexts(AchievementCatalog testAchievementCatalog) {
            return new AchievementTexts(Map.of(
                    "de", Map.of(
                            ALPHA, new AchievementText("Erster!", "Bedingung " + ALPHA),
                            BETA, new AchievementText("Schrauber", "Bedingung " + BETA)),
                    "en", Map.of(
                            ALPHA, new AchievementText("First!", "Condition " + ALPHA),
                            BETA, new AchievementText("Mechanic", "Condition " + BETA),
                            GAMMA, new AchievementText("Winch king", "Condition " + GAMMA))),
                    testAchievementCatalog);
        }
    }

    @Autowired
    private AchievementService achievementService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtUtils jwtUtils;

    @Autowired
    private de.ct.manager.schedule.user.MembershipService memberships;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        MEMBERS.forEach(id -> {
            jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", id, "member" + id + "@test.com");
            jdbcTemplate.update("INSERT INTO tenant_membership (id, version, user_id) VALUES (?, 0, ?)", id, id);
            jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, ?)", id, ROLE_USER);
        });
    }



    /**
     * ALPHA: 6 of 10 users (common), BETA: 2 (uncommon), GAMMA: 1 (rare). Points: 9106 = 50, the test user and 9101 =
     * 30, 9102–9105 = 10, the administrator, 9107 and 9108 = 0.
     */
    private void insertHolders() {
        for (String id : List.of(USER_ID, "9101", "9102", "9103", "9104", "9105")) {
            insertSeen(id, ALPHA);
        }
        insertSeen(USER_ID, BETA);
        insertSeen("9101", BETA);
        insertSeen("9106", GAMMA);
    }

    private void insertSeen(String userId, String key) {
        jdbcTemplate.update("INSERT INTO user_achievement (id, version, user_id, achievement_key, unlocked_at, seen_at) "
                + "VALUES (?, 0, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)", UUID.randomUUID().toString(), userId, key);
    }

    private int countOf(String userId, String key) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM user_achievement WHERE user_id = ? AND achievement_key = ?", Integer.class,
                userId, key);
    }

    private User user(String id) {
        return userRepository.findById(id).orElseThrow();
    }

    private ResponseEntity<String> call(HttpMethod method, String path, HttpHeaders headers) {
        return restTemplate.exchange(createURLWithPort(path), method, new HttpEntity<>(headers), String.class);
    }

    private JsonNode get(String path, UserRole role) throws Exception {
        return get(path, role, "de");
    }

    /** GET with the language of the UI in Accept-Language; null sends no header. */
    private JsonNode get(String path, UserRole role, String acceptLanguage) throws Exception {
        HttpHeaders headers = createHeadersWithToken(role);
        if (acceptLanguage != null) {
            headers.set(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        }
        ResponseEntity<String> response = call(HttpMethod.GET, path, headers);
        Assertions.assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        return objectMapper.readTree(response.getBody());
    }

    private HttpHeaders kioskHeaders(String userId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(jwtUtils.generateKioskToken(memberships.details(user(userId))));
        return headers;
    }

    private static JsonNode item(JsonNode overview, int position) {
        return overview.get("items").get(position);
    }

    // --- awarding

    @Test
    void testAwardsEveryAchievementOnlyOnce() throws Exception {
        achievementService.award(user(USER_ID), ALPHA);
        achievementService.award(user(USER_ID), ALPHA);

        Assertions.assertThat(countOf(USER_ID, ALPHA)).isEqualTo(1);
        Assertions.assertThat(achievementService.has(user(USER_ID), ALPHA)).isTrue();
        Assertions.assertThat(achievementService.has(user(USER_ID), BETA)).isFalse();
        JsonNode overview = get("achievements", UserRole.ROLE_USER);
        Assertions.assertThat(overview.get("unlocked").asInt()).isEqualTo(1);
        Assertions.assertThat(overview.get("total").asInt()).isEqualTo(3);
    }

    @Test
    void testAwardsTheSignedInUser() {
        achievementService.award(memberships.details(user("9101")), BETA);

        Assertions.assertThat(countOf("9101", BETA)).isEqualTo(1);
    }

    @Test
    void testAwardsOnlyWhenTheActionIsCommitted() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        transaction.executeWithoutResult(status -> {
            achievementService.award(user(USER_ID), ALPHA);
            // stored after the commit only
            Assertions.assertThat(countOf(USER_ID, ALPHA)).isZero();
            status.setRollbackOnly();
        });
        Assertions.assertThat(countOf(USER_ID, ALPHA)).isZero();

        transaction.executeWithoutResult(status -> achievementService.award(user(USER_ID), ALPHA));
        Assertions.assertThat(countOf(USER_ID, ALPHA)).isEqualTo(1);
    }

    @Test
    void testUnknownKeysAreAProgrammingError() {
        Assertions.assertThatThrownBy(() -> achievementService.award(user(USER_ID), "UNKNOWN")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void testDeletedUsersEarnNothing() {
        userService.deleteUser("9101", "admin@test.de");

        achievementService.award(user("9101"), ALPHA);

        Assertions.assertThat(countOf("9101", ALPHA)).isZero();
    }

    // --- overview

    @Test
    void testLockedAchievementsOnlyShowWhereTheyBelongAndHowRareTheyAre() throws Exception {
        insertSeen(USER_ID, BETA);

        JsonNode overview = get("achievements", UserRole.ROLE_USER);

        JsonNode locked = item(overview, 0);
        Assertions.assertThat(locked.get("position").asInt()).isZero();
        Assertions.assertThat(locked.get("unlocked").asBoolean()).isFalse();
        Assertions.assertThat(locked.get("category").asText()).isEqualTo("GENERAL");
        Assertions.assertThat(locked.get("rarity").asText()).isEqualTo("ULTRA_RARE");
        for (String hidden : List.of("key", "name", "description", "icon", "unlockedAt")) {
            Assertions.assertThat(locked.get(hidden).isNull()).as(hidden).isTrue();
        }
        // the condition does not leak anywhere in the answer
        Assertions.assertThat(overview.toString()).doesNotContain(ALPHA, "Erster", "Condition ALPHA", GAMMA, "Winch king");

        JsonNode unlocked = item(overview, 1);
        Assertions.assertThat(unlocked.get("unlocked").asBoolean()).isTrue();
        Assertions.assertThat(unlocked.get("key").asText()).isEqualTo(BETA);
        Assertions.assertThat(unlocked.get("category").asText()).isEqualTo("MAINTENANCE");
        Assertions.assertThat(unlocked.get("icon").asText()).isEqualTo("i-lucide-trophy");
        Assertions.assertThat(unlocked.get("name").asText()).isEqualTo("Schrauber");
        Assertions.assertThat(unlocked.get("description").asText()).isEqualTo("Bedingung BETA");
        Assertions.assertThat(unlocked.get("unlockedAt").isNull()).isFalse();
    }

    // --- languages

    @Test
    void testTextsComeInTheLanguageOfTheRequestElseInEnglish() throws Exception {
        insertSeen(USER_ID, BETA);
        insertSeen(USER_ID, GAMMA);

        JsonNode english = get("achievements", UserRole.ROLE_USER, "en");
        Assertions.assertThat(item(english, 1).get("name").asText()).isEqualTo("Mechanic");
        Assertions.assertThat(item(english, 1).get("description").asText()).isEqualTo("Condition BETA");

        // a language without texts, no header and a malformed header: English
        for (String language : new String[] { "fr", null, "%%%" }) {
            JsonNode overview = get("achievements", UserRole.ROLE_USER, language);
            Assertions.assertThat(item(overview, 1).get("name").asText()).as(language).isEqualTo("Mechanic");
        }
        // the first listed language that has texts, regions do not matter
        Assertions.assertThat(item(get("achievements", UserRole.ROLE_USER, "fr-FR, de-AT;q=0.8, en;q=0.5"), 1).get("name").asText())
                .isEqualTo("Schrauber");

        // GAMMA has no German text: English instead, the others stay German
        JsonNode german = get("achievements", UserRole.ROLE_USER, "de");
        Assertions.assertThat(item(german, 1).get("name").asText()).isEqualTo("Schrauber");
        Assertions.assertThat(item(german, 2).get("name").asText()).isEqualTo("Winch king");
        Assertions.assertThat(item(german, 2).get("description").asText()).isEqualTo("Condition GAMMA");
    }

    @Test
    void testRarityIsTheShareOfUsersHoldingTheAchievement() throws Exception {
        insertHolders();

        JsonNode overview = get("achievements", UserRole.ROLE_USER);

        Assertions.assertThat(overview.get("userCount").asLong()).isEqualTo(10);
        Assertions.assertThat(item(overview, 0).get("percent").asDouble()).isEqualTo(60.0);
        Assertions.assertThat(item(overview, 0).get("rarity").asText()).isEqualTo("COMMON");
        Assertions.assertThat(item(overview, 1).get("percent").asDouble()).isEqualTo(20.0);
        Assertions.assertThat(item(overview, 1).get("rarity").asText()).isEqualTo("UNCOMMON");
        // locked for the test user, still with its share
        Assertions.assertThat(item(overview, 2).get("percent").asDouble()).isEqualTo(10.0);
        Assertions.assertThat(item(overview, 2).get("rarity").asText()).isEqualTo("RARE");
        Assertions.assertThat(item(overview, 2).get("points").asInt()).isEqualTo(50);
        // common 10 + uncommon 20
        Assertions.assertThat(overview.get("points").asInt()).isEqualTo(30);
        Assertions.assertThat(overview.get("unlocked").asInt()).isEqualTo(2);
    }

    @Test
    void testDeletedUsersLeaveTheBaseOfTheShares() throws Exception {
        insertHolders();

        userService.deleteUser("9101", "admin@test.de");

        Assertions.assertThat(countOf("9101", ALPHA)).isZero();
        JsonNode overview = get("achievements", UserRole.ROLE_USER);
        Assertions.assertThat(overview.get("userCount").asLong()).isEqualTo(9);
        // 5 of 9
        Assertions.assertThat(item(overview, 0).get("percent").asDouble()).isEqualTo(55.6);
        // 1 of 9
        Assertions.assertThat(item(overview, 1).get("percent").asDouble()).isEqualTo(11.1);
        Assertions.assertThat(item(overview, 1).get("rarity").asText()).isEqualTo("RARE");
    }

    @Test
    void testIgnoresAchievementsThatLeftTheCatalog() throws Exception {
        insertSeen(USER_ID, "RETIRED");
        jdbcTemplate.update("UPDATE user_achievement SET seen_at = NULL");

        JsonNode overview = get("achievements", UserRole.ROLE_USER);
        Assertions.assertThat(overview.get("total").asInt()).isEqualTo(3);
        Assertions.assertThat(overview.get("unlocked").asInt()).isZero();
        Assertions.assertThat(get("achievements/unseen", UserRole.ROLE_USER)).isEmpty();
        Assertions.assertThat(get("achievements/leaderboard", UserRole.ROLE_USER).get("rows").get(0).get("points").asInt()).isZero();
    }

    // --- toast

    @Test
    void testNewAchievementsAreShownOnce() throws Exception {
        achievementService.award(user(USER_ID), GAMMA);
        achievementService.award(user(USER_ID), ALPHA);

        JsonNode unseen = get("achievements/unseen", UserRole.ROLE_USER);
        Assertions.assertThat(unseen).hasSize(2);
        // oldest first, with everything the toast shows
        Assertions.assertThat(unseen.get(0).get("key").asText()).isEqualTo(GAMMA);
        Assertions.assertThat(unseen.get(0).get("position").asInt()).isEqualTo(2);
        Assertions.assertThat(unseen.get(0).get("name").asText()).isEqualTo("Winch king");
        Assertions.assertThat(get("achievements/unseen", UserRole.ROLE_USER).get(1).get("name").asText()).isEqualTo("Erster!");
        Assertions.assertThat(unseen.get(0).get("rarity").asText()).isNotBlank();
        // not for the other users
        Assertions.assertThat(get("achievements/unseen", UserRole.ROLE_ADMIN)).isEmpty();

        Assertions.assertThat(call(HttpMethod.PUT, "achievements/GAMMA/seen", createHeadersWithToken(UserRole.ROLE_USER)).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        // twice does not hurt
        Assertions.assertThat(call(HttpMethod.PUT, "achievements/GAMMA/seen", createHeadersWithToken(UserRole.ROLE_USER)).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);

        unseen = get("achievements/unseen", UserRole.ROLE_USER);
        Assertions.assertThat(unseen).hasSize(1);
        Assertions.assertThat(unseen.get(0).get("key").asText()).isEqualTo(ALPHA);
    }

    @Test
    void testOnlyOwnAchievementsCanBeMarkedSeen() {
        achievementService.award(user("9101"), ALPHA);

        Assertions.assertThat(call(HttpMethod.PUT, "achievements/ALPHA/seen", createHeadersWithToken(UserRole.ROLE_USER)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.PUT, "achievements/UNKNOWN/seen", createHeadersWithToken(UserRole.ROLE_USER)).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // --- leaderboard

    @Test
    void testLeaderboardRanksAllUsersByPointsWithoutNames() throws Exception {
        insertHolders();

        JsonNode leaderboard = get("achievements/leaderboard", UserRole.ROLE_USER);

        Assertions.assertThat(leaderboard.get("userCount").asLong()).isEqualTo(10);
        Assertions.assertThat(leaderboard.get("ownRank").asInt()).isEqualTo(2);
        List<JsonNode> rows = StreamSupport.stream(leaderboard.get("rows").spliterator(), false).toList();
        // users without trophies are listed too; equal points share the rank
        Assertions.assertThat(rows).extracting(row -> row.get("rank").asInt()).containsExactly(1, 2, 2, 4, 4, 4, 4, 8, 8, 8);
        Assertions.assertThat(rows).extracting(row -> row.get("points").asInt()).containsExactly(50, 30, 30, 10, 10, 10, 10, 0, 0, 0);
        Assertions.assertThat(rows).extracting(row -> row.get("achievements").asInt()).containsExactly(1, 2, 2, 1, 1, 1, 1, 0, 0, 0);
        // only the own line is marked, nothing tells who the others are
        Assertions.assertThat(rows).filteredOn(row -> row.get("me").asBoolean()).hasSize(1);
        Assertions.assertThat(rows.get(1).get("me").asBoolean()).isTrue();
        rows.forEach(row -> Assertions.assertThat(row.properties()).extracting(entry -> entry.getKey())
                .containsExactlyInAnyOrder("rank", "points", "achievements", "me"));
        Assertions.assertThat(leaderboard.toString()).doesNotContain("@test", "9106", USER_ID);

        JsonNode adminView = get("achievements/leaderboard", UserRole.ROLE_ADMIN);
        Assertions.assertThat(adminView.get("ownRank").asInt()).isEqualTo(8);
    }

    // --- administrators

    @Test
    void testAdministratorsGrantAndRevokeAchievements() throws Exception {
        insertSeen(USER_ID, ALPHA);

        JsonNode list = get("achievements/users/" + USER_ID, UserRole.ROLE_ADMIN);
        Assertions.assertThat(list).hasSize(3);
        // administrators see every achievement with its condition
        Assertions.assertThat(list.get(2).get("key").asText()).isEqualTo(GAMMA);
        Assertions.assertThat(list.get(1).get("description").asText()).isEqualTo("Bedingung BETA");
        Assertions.assertThat(list.get(2).get("description").asText()).isEqualTo("Condition GAMMA");
        Assertions.assertThat(get("achievements/users/" + USER_ID, UserRole.ROLE_ADMIN, "en").get(1).get("name").asText()).isEqualTo("Mechanic");
        Assertions.assertThat(list.get(0).get("unlocked").asBoolean()).isTrue();
        Assertions.assertThat(list.get(0).get("grantedBy").isNull()).isTrue();
        Assertions.assertThat(list.get(2).get("unlocked").asBoolean()).isFalse();

        ResponseEntity<String> granted = call(HttpMethod.PUT, "achievements/users/" + USER_ID + "/GAMMA", createHeadersWithToken(UserRole.ROLE_ADMIN));
        Assertions.assertThat(granted.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode gamma = objectMapper.readTree(granted.getBody()).get(2);
        Assertions.assertThat(gamma.get("unlocked").asBoolean()).isTrue();
        Assertions.assertThat(gamma.get("grantedBy").get("id").asText()).isEqualTo(ADMIN_ID);
        Assertions.assertThat(gamma.get("grantedBy").get("name").asText()).isEqualTo("admin@test.de");
        // granting again changes nothing
        call(HttpMethod.PUT, "achievements/users/" + USER_ID + "/GAMMA", createHeadersWithToken(UserRole.ROLE_ADMIN));
        Assertions.assertThat(countOf(USER_ID, GAMMA)).isEqualTo(1);
        // the user gets the toast
        Assertions.assertThat(get("achievements/unseen", UserRole.ROLE_USER)).extracting(node -> node.get("key").asText()).containsExactly(GAMMA);

        ResponseEntity<String> revoked = call(HttpMethod.DELETE, "achievements/users/" + USER_ID + "/GAMMA", createHeadersWithToken(UserRole.ROLE_ADMIN));
        Assertions.assertThat(revoked.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(revoked.getBody()).get(2).get("unlocked").asBoolean()).isFalse();
        Assertions.assertThat(countOf(USER_ID, GAMMA)).isZero();
        Assertions.assertThat(countOf(USER_ID, ALPHA)).isEqualTo(1);
    }

    @Test
    void testOnlyAdministratorsGrantAchievements() {
        HttpHeaders member = createHeadersWithToken(UserRole.ROLE_USER);
        Assertions.assertThat(call(HttpMethod.GET, "achievements/users/" + USER_ID, member).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.PUT, "achievements/users/" + USER_ID + "/ALPHA", member).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(call(HttpMethod.DELETE, "achievements/users/" + USER_ID + "/ALPHA", member).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        Assertions.assertThat(countOf(USER_ID, ALPHA)).isZero();
    }

    @Test
    void testUnknownUsersAndAchievementsAreNotFound() {
        HttpHeaders admin = createHeadersWithToken(UserRole.ROLE_ADMIN);
        Assertions.assertThat(call(HttpMethod.GET, "achievements/users/missing", admin).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.PUT, "achievements/users/" + USER_ID + "/UNKNOWN", admin).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        Assertions.assertThat(call(HttpMethod.DELETE, "achievements/users/" + USER_ID + "/UNKNOWN", admin).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        userService.deleteUser("9101", "admin@test.de");
        Assertions.assertThat(call(HttpMethod.PUT, "achievements/users/9101/ALPHA", admin).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    // --- kiosk and sign in

    @Test
    void testKioskSessionsSeeTheirTrophiesButCannotGrant() throws Exception {
        insertSeen(USER_ID, ALPHA);

        ResponseEntity<String> overview = call(HttpMethod.GET, "achievements", kioskHeaders(USER_ID));
        Assertions.assertThat(overview.getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(objectMapper.readTree(overview.getBody()).get("unlocked").asInt()).isEqualTo(1);
        Assertions.assertThat(call(HttpMethod.GET, "achievements/unseen", kioskHeaders(USER_ID)).getStatusCode()).isEqualTo(HttpStatus.OK);
        Assertions.assertThat(call(HttpMethod.GET, "achievements/leaderboard", kioskHeaders(USER_ID)).getStatusCode()).isEqualTo(HttpStatus.OK);
        // the administrator role does not count in kiosk sessions
        Assertions.assertThat(call(HttpMethod.GET, "achievements/users/" + USER_ID, kioskHeaders(ADMIN_ID)).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void testNeedsASignedInUser() {
        Assertions.assertThat(call(HttpMethod.GET, "achievements", createHeadersWithToken(null)).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
