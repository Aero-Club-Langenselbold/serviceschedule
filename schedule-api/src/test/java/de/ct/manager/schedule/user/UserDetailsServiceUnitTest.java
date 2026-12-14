package de.ct.manager.schedule.user;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
class UserDetailsServiceUnitTest {

    @Mock
    UserRepository userRepository;

    @Mock
    TenantMembershipRepository membershipRepository;

    UserDetailsServiceImpl userDetailsService;

    private final User user = new User("test", "password");

    @BeforeEach
    void setUp() {
        userDetailsService = new UserDetailsServiceImpl(userRepository, new MembershipService(membershipRepository, userRepository, org.mockito.Mockito.mock(de.ct.manager.schedule.tenant.Tenants.class)));
    }

    private TenantMembership member(UserRole... roles) {
        TenantMembership membership = new TenantMembership(user);
        membership.getRoles().addAll(List.of(roles));
        when(userRepository.findByUsername("test")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUser_Id(user.getId())).thenReturn(Optional.of(membership));
        return membership;
    }

    private List<String> authorities() {
        return userDetailsService.loadUserByUsername("test").getAuthorities().stream().map(authority -> authority.getAuthority()).toList();
    }

    @Test
    void testLoadByUsername() {
        member(UserRole.ROLE_USER);

        UserDetails ud = userDetailsService.loadUserByUsername("test");

        Assertions.assertThat(ud.getUsername()).isEqualTo("test");
        Assertions.assertThat(ud.getPassword()).isEqualTo("password");
        Assertions.assertThat(authorities()).containsExactly("ROLE_USER");
    }

    @Test
    void testRolesAndRightsComeFromTheMembershipThePlatformRoleFromTheAccount() {
        member(UserRole.ROLE_USER, UserRole.ROLE_ADMIN).getPermissions().add(UserPermission.PERMISSION_ALARM_MANAGE);
        Assertions.assertThat(authorities()).containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN", "PERMISSION_ALARM_MANAGE");

        user.setSuperAdmin(true);
        Assertions.assertThat(authorities()).containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN", "PERMISSION_ALARM_MANAGE", "ROLE_SUPER_ADMIN");
    }

    @Test
    void testOnlySuperAdministratorsGetInWithoutMembership() {
        TenantMembership membership = member(UserRole.ROLE_ADMIN);
        membership.setDeletedAt(Instant.now());
        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("test"));

        when(membershipRepository.findByUser_Id(user.getId())).thenReturn(Optional.empty());
        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("test"));

        user.setSuperAdmin(true);
        Assertions.assertThat(authorities()).containsExactly("ROLE_SUPER_ADMIN");
    }

    @Test
    void testUsernameNotFound() {
        when(userRepository.findByUsername("test")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("test"));
    }
}
