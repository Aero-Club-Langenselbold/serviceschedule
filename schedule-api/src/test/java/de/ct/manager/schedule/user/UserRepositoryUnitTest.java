package de.ct.manager.schedule.user;

import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.EmbeddedDatabaseConnection;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import org.assertj.core.api.Assertions;

@DataJpaTest
@AutoConfigureTestDatabase(connection = EmbeddedDatabaseConnection.H2)
class UserRepositoryUnitTest {

    private static final String TEST_USER = "admin@world.com";
    private static final String TEST_PW = "pwned";

    @Autowired
    UserRepository userRepository;

    @Autowired
    TenantMembershipRepository membershipRepository;

    @BeforeEach
    void setup() {
        User user = userRepository.save(new User(TEST_USER, TEST_PW));
        membershipRepository.save(new TenantMembership(user));
        // an account that is no member (any more)
        TenantMembership ended = new TenantMembership(userRepository.save(new User("former@world.com", TEST_PW)));
        ended.getRoles().add(UserRole.ROLE_ADMIN);
        ended.setDeletedAt(Instant.now());
        membershipRepository.save(ended);
    }

    @AfterEach
    void destroy() {
        membershipRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void findUser() {
        Assertions.assertThat(userRepository.findByUsername(TEST_USER)).isPresent();
        Assertions.assertThat(userRepository.existsByUsername(TEST_USER)).isTrue();
    }

    @Test
    void rolesAndRightsBelongToTheMembership() {
        User user = userRepository.findByUsername(TEST_USER).orElseThrow();
        TenantMembership membership = membershipRepository.findByUser_Id(user.getId()).orElseThrow();
        membership.getRoles().add(UserRole.ROLE_ADMIN);
        membership.getPermissions().add(UserPermission.PERMISSION_SCHEDULE_MANAGE);
        membership.getPermissions().add(UserPermission.PERMISSION_ALARM_MANAGE);
        membershipRepository.saveAndFlush(membership);

        Assertions.assertThat(membershipRepository.findByUser_Id(user.getId()).orElseThrow().getPermissions())
                .containsExactlyInAnyOrder(UserPermission.PERMISSION_SCHEDULE_MANAGE, UserPermission.PERMISSION_ALARM_MANAGE);
        Assertions.assertThat(userRepository.findMembersWithPermission(UserPermission.PERMISSION_ALARM_MANAGE)).containsExactly(user);
        Assertions.assertThat(userRepository.findMembersWithPermission(UserPermission.PERMISSION_MEMBER_MANAGE)).isEmpty();
        Assertions.assertThat(userRepository.findMembersWithRole(UserRole.ROLE_ADMIN)).containsExactly(user);
    }

    @Test
    void formerMembersAreNotListed() {
        Assertions.assertThat(userRepository.findAllMembers()).extracting(User::getUsername).containsExactly(TEST_USER);
        Assertions.assertThat(userRepository.countMembers()).isEqualTo(1);
        Assertions.assertThat(userRepository.findMember(userRepository.findByUsername("former@world.com").orElseThrow().getId())).isEmpty();
        Assertions.assertThat(userRepository.findMembers(PageRequest.of(0, 10), "former").getContent()).isEmpty();
    }

    @Test
    void searchMatchesUsernameCaseInsensitive() {
        Assertions.assertThat(userRepository.findMembers(PageRequest.of(0, 10), "ADMIN@WORLD").getContent()).hasSize(1);
        Assertions.assertThat(userRepository.findMembers(PageRequest.of(0, 10), "nobody").getContent()).isEmpty();
    }

    @Test
    void findNonExistingUser() {
        Assertions.assertThat(userRepository.findByUsername("MrIncognito")).isEmpty();
        Assertions.assertThat(userRepository.existsByUsername("MrIncognito")).isFalse();
    }
}
