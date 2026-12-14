package de.ct.manager.schedule.util;

import static de.ct.manager.schedule.util.TestUtils.createAuthorities;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.ObjectMapper;

import de.ct.manager.schedule.authentication.AccountClubs;
import de.ct.manager.schedule.authentication.ClubSignInService;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.platform.PlatformAudit;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.security.AuthEntryPointJwt;
import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.security.WebSecurityConfig;
import de.ct.manager.schedule.settings.CommonSettingsRepository;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.tenant.InClub;
import de.ct.manager.schedule.tenant.ModuleAccess;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.TenantMembershipRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserDetailsServiceImpl;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;

@Import({
    AccountClubs.class,
    ClubSignInService.class,
    InClub.class,
    MembershipService.class,
    ModuleAccess.class,
    CurrentTenant.class,
    WebSecurityConfig.class,
    JwtUtils.class,
    AuthEntryPointJwt.class,
    UserDetailsServiceImpl.class
})
public abstract class AbstractControllerUnitTest {

    protected final ObjectMapper objectMapper = new ObjectMapper();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    private JwtUtils jwtUtils;

    @MockitoBean
    protected CommonSettingsRepository commonSettingsRepository;

    @MockitoBean
    protected UserRepository userRepository;

    @MockitoBean
    protected TenantMembershipRepository membershipRepository;

    @MockitoBean
    protected ParticipantRepository participantRepository;

    @MockitoBean
    protected de.ct.manager.schedule.user.MemberAccounts memberAccounts;

    @MockitoBean
    protected AuthenticationManager authenticationManager;

    @MockitoBean
    protected VFConnector vfConnector;

    @MockitoBean
    protected VFApiKeyStore vfApiKeyStore;

    @MockitoBean
    protected Tenants tenants;

    @MockitoBean
    protected PlatformAudit platformAudit;

    @BeforeEach
    void mockTheClub() {
        when(tenants.isActive(TestTenant.ID)).thenReturn(true);
        when(tenants.modules(TestTenant.ID)).thenReturn(EnumSet.allOf(ClubModule.class));
        when(tenants.onlyActive()).thenReturn(Optional.of(TestTenant.ID));
    }

    public void mockValidAuthentication(UserRole role) {
        UserDto user = TestUtils.getUserForRole(role);
        UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken(user.getUsername(), user.getPassword());

        Authentication authentication = new TestingAuthenticationToken(new UserDetailsImpl("1234", user.getUsername(), user.getPassword(), createAuthorities(role)), null);

        User testUser = createTestUser(role);
        when(userRepository.findByUsername(user.getUsername())).thenReturn(Optional.of(testUser));
        when(authenticationManager.authenticate(token)).thenReturn(authentication);
    }

    protected User createTestUser(UserRole userRole) {
        UserDto userMock = TestUtils.getUserForRole(userRole);

        User user = new User();
        // every role is another account, so a test may mock several
        user.setId(userRole == UserRole.ROLE_ADMIN ? "5678" : "1234");
        user.setUsername(userMock.getUsername());
        user.setPassword(userMock.getPassword());
        mockMembership(user, userRole);

        return user;
    }

    /** The user is a member of the club with the role. */
    protected TenantMembership mockMembership(User user, UserRole role) {
        TenantMembership membership = new TenantMembership(user);
        membership.getRoles().add(role);
        when(membershipRepository.findByUser_Id(user.getId())).thenReturn(Optional.of(membership));
        when(membershipRepository.save(membership)).thenReturn(membership);
        return membership;
    }

    protected String generateValidJwtToken(UserRole role) {
        UserDto user = TestUtils.getUserForRole(role);
        Authentication authentication = new TestingAuthenticationToken(new UserDetailsImpl("1234", user.getUsername(), user.getPassword(), createAuthorities(role)), null);

        return jwtUtils.generateJwtToken(authentication);
    }
}
