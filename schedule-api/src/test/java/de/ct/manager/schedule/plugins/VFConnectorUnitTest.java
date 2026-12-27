package de.ct.manager.schedule.plugins;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.ObjectMapper;

import de.ct.manager.schedule.authentication.LoginRequest;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.plugins.vf.VFApiKeyStore;
import de.ct.manager.schedule.plugins.vf.VFConnector;
import de.ct.manager.schedule.plugins.vf.VFAccessDeniedException;
import de.ct.manager.schedule.plugins.vf.VFLoginRequest;
import de.ct.manager.schedule.plugins.vf.VFMember;
import de.ct.manager.schedule.plugins.vf.VFRequestTokenResponse;
import de.ct.manager.schedule.plugins.vf.VFResponse;
import de.ct.manager.schedule.plugins.vf.VFSessionExpiredException;
import de.ct.manager.schedule.plugins.vf.VFUserResponse;
import de.ct.manager.schedule.security.JacksonConfig;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.TenantMembership;
import de.ct.manager.schedule.user.TenantMembershipRepository;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // stubs shared between tests, as before under SpringExtension
public class VFConnectorUnitTest {

    private static final String VF_API_URL = "http://api.vflocal.de/rest";

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TenantMembershipRepository membershipRepository;

    @Mock
    private ParticipantRepository participantRepository;

    @Mock
    private VFApiKeyStore apiKeyStore;

    @Mock
    private Tenants tenants;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    private VFConnector vfConnector;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        when(apiKeyStore.currentKey()).thenReturn(java.util.Optional.of("4711"));
        org.mockito.Mockito.lenient().when(membershipRepository.save(any())).thenAnswer(call -> call.getArgument(0));
        vfConnector = new VFConnector(restTemplate, VF_API_URL, apiKeyStore, userRepository, new MembershipService(membershipRepository, userRepository, tenants), participantRepository,
                passwordEncoder, tenants);
        tools.jackson.databind.json.JsonMapper.Builder builder = tools.jackson.databind.json.JsonMapper.builder();
        new JacksonConfig().scheduleJsonMapperCustomizer().customize(builder);
        objectMapper = builder.build();
    }

    @Test
    void testRequestToken() throws Exception {
        Path filePath = Paths.get("src/test/resources/plugins/vf/request_token_response.json");
        String mockResponseJson = Files.readString(filePath);

        VFRequestTokenResponse mockResponse = objectMapper.readValue(mockResponseJson, VFRequestTokenResponse.class);

        when(restTemplate.getForObject(VF_API_URL + "/auth/accesstoken", VFRequestTokenResponse.class)).thenReturn(mockResponse);

        // Call the method
        String response = vfConnector.getRequestToken();

        // Assert the response
        assertEquals("2cb11f03b89a46532c34e2293eac50f6fbebf460581020d4c19e95e9b84a8d4d", response);
        verify(restTemplate, times(1)).getForObject(VF_API_URL + "/auth/accesstoken", VFRequestTokenResponse.class);
    }

    private static final String VF_EMAIL = "max.powers@worlddominationtour.com";

    /** Mocks a successful sign in at Vereinsflieger for the user of request_user_response.json. */
    private void mockVereinsfliegerSignIn() throws Exception {
        Path tokenPath = Paths.get("src/test/resources/plugins/vf/request_token_response.json");
        VFRequestTokenResponse mockTokenResponse = objectMapper.readValue(Files.readString(tokenPath), VFRequestTokenResponse.class);
        when(restTemplate.getForObject(VF_API_URL + "/auth/accesstoken", VFRequestTokenResponse.class)).thenReturn(mockTokenResponse);

        VFResponse mockResponse = new VFResponse();
        mockResponse.setHttpstatuscode(HttpStatus.OK.value());
        when(restTemplate.postForObject(eq(VF_API_URL + "/auth/signin"), any(), eq(VFResponse.class))).thenReturn(mockResponse);

        Path userPath = Paths.get("src/test/resources/plugins/vf/request_user_response.json");
        VFUserResponse mockUserResponse = objectMapper.readValue(Files.readString(userPath), VFUserResponse.class);
        when(restTemplate.postForObject(eq(VF_API_URL + "/auth/getuser"), any(), eq(VFUserResponse.class))).thenReturn(mockUserResponse);

        when(userRepository.save(any())).thenAnswer(saved -> saved.getArgument(0));
    }

    private static LoginRequest loginRequest() {
        LoginRequest lr = new LoginRequest();
        lr.setUsername("testuser");
        lr.setPassword("testpassword");
        return lr;
    }

    private static Participant participant() {
        Participant participant = new Participant();
        participant.setFirstname("Max");
        participant.setLastname("Powers");
        participant.setEmail(VF_EMAIL);
        return participant;
    }

    private User existingUser(UserRole role) {
        User user = new User(VF_EMAIL, "x");
        TenantMembership membership = new TenantMembership(user);
        membership.getRoles().add(role);
        when(membershipRepository.findByUser_Id(user.getId())).thenReturn(java.util.Optional.of(membership));
        return user;
    }

    @Test
    void testSignInSuccess() throws Exception {
        mockVereinsfliegerSignIn();
        when(userRepository.findByUsername(any())).thenReturn(java.util.Optional.empty());
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.of(participant()));

        Authentication auth = vfConnector.signIn(loginRequest());

        assertEquals(VF_EMAIL, ((UserDetails) auth.getPrincipal()).getUsername());
        verify(restTemplate, times(1)).getForObject(VF_API_URL + "/auth/accesstoken", VFRequestTokenResponse.class);
        verify(restTemplate, times(1)).postForObject(eq(VF_API_URL + "/auth/signin"), any(), eq(VFResponse.class));
        verify(restTemplate, times(1)).postForObject(eq(VF_API_URL + "/auth/getuser"), any(), eq(VFUserResponse.class));

        // the new account remembers the participant name
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertEquals(VF_EMAIL, saved.getValue().getUsername());
        ArgumentCaptor<TenantMembership> joined = ArgumentCaptor.forClass(TenantMembership.class);
        verify(membershipRepository, org.mockito.Mockito.atLeastOnce()).save(joined.capture());
        assertEquals("Powers, Max", joined.getValue().getDisplayName());
        assertEquals(java.util.Set.of(UserRole.ROLE_USER), joined.getValue().getRoles());
        // and a hash no known value matches: neither the e-mail address nor the Vereinsflieger password
        String password = saved.getValue().getPassword();
        assertTrue(password.matches("\\$2a\\$10\\$[./A-Za-z0-9]{53}"), password);
        assertFalse(passwordEncoder.matches(VF_EMAIL, password));
        assertFalse(passwordEncoder.matches("testpassword", password));
    }

    @Test
    void testSignInWithoutParticipantIsRefusedAndCreatesNoAccount() throws Exception {
        mockVereinsfliegerSignIn();
        when(userRepository.findByUsername(any())).thenReturn(java.util.Optional.empty());
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.empty());

        ResponseStatusException refused = assertThrows(ResponseStatusException.class, () -> vfConnector.signIn(loginRequest()));

        assertEquals(HttpStatus.FORBIDDEN, refused.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void testSignInOfAnExistingMemberWithoutParticipantIsRefused() throws Exception {
        mockVereinsfliegerSignIn();
        User user = existingUser(UserRole.ROLE_USER);
        when(userRepository.findByUsername(VF_EMAIL)).thenReturn(java.util.Optional.of(user));
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.empty());

        ResponseStatusException refused = assertThrows(ResponseStatusException.class, () -> vfConnector.signIn(loginRequest()));

        assertEquals(HttpStatus.FORBIDDEN, refused.getStatusCode());
    }

    @Test
    void testAFormerMemberWithParticipantBecomesAPlainMemberAgain() throws Exception {
        mockVereinsfliegerSignIn();
        User user = existingUser(UserRole.ROLE_USER);
        TenantMembership membership = membershipRepository.findByUser_Id(user.getId()).orElseThrow();
        membership.getRoles().clear();
        membership.setDeletedAt(java.time.Instant.now());
        when(userRepository.findByUsername(VF_EMAIL)).thenReturn(java.util.Optional.of(user));
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.of(participant()));

        Authentication auth = vfConnector.signIn(loginRequest());

        assertEquals(java.util.List.of("ROLE_USER"), auth.getPrincipal() instanceof UserDetails details
                ? details.getAuthorities().stream().map(authority -> authority.getAuthority()).toList() : null);
        assertTrue(membership.isActive());
        // the password of the account, from before, does not open the club again
        assertFalse(membership.isOpenToAccount());
        verify(membershipRepository, org.mockito.Mockito.atLeastOnce()).save(membership);
        verify(userRepository, never()).save(any());
    }

    @Test
    void testAdministratorsSignInWithoutParticipant() throws Exception {
        mockVereinsfliegerSignIn();
        User user = existingUser(UserRole.ROLE_ADMIN);
        when(userRepository.findByUsername(VF_EMAIL)).thenReturn(java.util.Optional.of(user));
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.empty());

        Authentication auth = vfConnector.signIn(loginRequest());

        assertEquals(VF_EMAIL, ((UserDetails) auth.getPrincipal()).getUsername());
        verify(userRepository, never()).save(any());
    }

    private java.util.List<String> signedInWith() {
        return ((UserDetails) vfConnector.signIn(loginRequest()).getPrincipal()).getAuthorities().stream().map(authority -> authority.getAuthority()).toList();
    }

    @Test
    void testWithSeveralClubsVereinsfliegerDoesNotVouchForSuperAdministrators() throws Exception {
        mockVereinsfliegerSignIn();
        User user = existingUser(UserRole.ROLE_USER);
        user.setSuperAdmin(true);
        when(userRepository.findByUsername(VF_EMAIL)).thenReturn(java.util.Optional.of(user));
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.of(participant()));

        assertEquals(java.util.List.of("ROLE_USER", "ROLE_SUPER_ADMIN"), signedInWith());
        when(tenants.isShared()).thenReturn(true);
        assertEquals(java.util.List.of("ROLE_USER"), signedInWith());

        // nor do they get in without a participant any more
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.empty());
        assertEquals(HttpStatus.FORBIDDEN, assertThrows(ResponseStatusException.class, () -> vfConnector.signIn(loginRequest())).getStatusCode());
    }

    @Test
    void testTheVereinsfliegerSessionBelongsToTheClub() throws Exception {
        mockVereinsfliegerSignIn();
        when(userRepository.findByUsername(any())).thenReturn(java.util.Optional.empty());
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.of(participant()));
        when(restTemplate.postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class))).thenReturn("{}");
        vfConnector.signIn(loginRequest());

        assertTrue(vfConnector.listMembers(VF_EMAIL).isEmpty());
        try (var club = TenantContext.enter("other-club")) {
            assertThrows(VFSessionExpiredException.class, () -> vfConnector.listMembers(VF_EMAIL));
        }
    }

    /** The appkey sent with the sign in at Vereinsflieger. */
    private String sentAppkey() {
        ArgumentCaptor<Object> request = ArgumentCaptor.forClass(Object.class);
        verify(restTemplate).postForObject(eq(VF_API_URL + "/auth/signin"), request.capture(), eq(VFResponse.class));
        return ((VFLoginRequest) request.getValue()).getAppkey();
    }

    @Test
    void testSignInSendsTheCurrentApiKey() throws Exception {
        mockVereinsfliegerSignIn();
        when(apiKeyStore.currentKey()).thenReturn(java.util.Optional.of("stored-key"));
        when(userRepository.findByUsername(any())).thenReturn(java.util.Optional.empty());
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.of(participant()));

        vfConnector.signIn(loginRequest());

        assertEquals("stored-key", sentAppkey());
    }

    @Test
    void testSignInWithoutApiKeyIsUnavailable() {
        when(apiKeyStore.currentKey()).thenReturn(java.util.Optional.empty());

        ResponseStatusException refused = assertThrows(ResponseStatusException.class, () -> vfConnector.signIn(loginRequest()));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, refused.getStatusCode());
        verify(restTemplate, never()).getForObject(VF_API_URL + "/auth/accesstoken", VFRequestTokenResponse.class);
    }

    @Test
    void testVerifySignsInWithTheGivenKeyAndLeavesTheAccountsAlone() throws Exception {
        mockVereinsfliegerSignIn();

        VFUserResponse user = vfConnector.verify("new-key", loginRequest());

        assertEquals(VF_EMAIL, user.getEmail());
        assertEquals("new-key", sentAppkey());
        verify(apiKeyStore, never()).currentKey();
        verify(userRepository, never()).save(any());
        verify(userRepository, never()).findByUsername(any());
    }

    @Test
    void testVerifyFailsForRejectedCredentials() throws Exception {
        mockVereinsfliegerSignIn();
        VFResponse rejected = new VFResponse();
        rejected.setHttpstatuscode(HttpStatus.UNAUTHORIZED.value());
        when(restTemplate.postForObject(eq(VF_API_URL + "/auth/signin"), any(), eq(VFResponse.class))).thenReturn(rejected);

        assertThrows(org.springframework.security.authentication.BadCredentialsException.class, () -> vfConnector.verify("wrong-key", loginRequest()));
    }

    @Test
    void testListMembersReadsTheMemberListAndSignsOut() throws Exception {
        mockVereinsfliegerSignIn();
        String body = Files.readString(Paths.get("src/test/resources/plugins/vf/member_list_response.json"));
        when(restTemplate.postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class))).thenReturn(body);

        java.util.List<VFMember> members = vfConnector.listMembers(loginRequest());

        assertEquals(2, members.size());
        VFMember max = members.get(0);
        assertEquals("Powers", max.lastname());
        assertEquals(java.time.LocalDate.of(1980, 4, 12), max.birthday());
        assertEquals(java.time.LocalDate.of(2015, 3, 1), max.memberBegin());
        assertEquals(null, max.memberEnd());
        // the private number goes before the business one
        assertEquals("0173 1234567", max.mobileNumber());
        assertEquals("069 1234", max.phoneNumber());
        assertEquals(java.util.List.of("Windenfahrer", "Fluglehrer"), max.functions());
        assertEquals(java.util.List.of("Segelflug"), max.sectors());
        VFMember erika = members.get(1);
        assertEquals(null, erika.email());
        assertEquals(null, erika.memberBegin());
        assertEquals("0170 7654321", erika.mobileNumber());
        assertEquals(null, erika.phoneNumber());
        assertEquals(java.util.List.of("Motorflug", "Segelflug"), erika.sectors());
        assertEquals(java.util.List.of(), erika.functions());
        verify(restTemplate).delete(org.mockito.ArgumentMatchers.startsWith(VF_API_URL + "/auth/signout/"));
    }

    @Test
    void testListMembersWithoutTheRightIsDeniedAndSignsOut() throws Exception {
        mockVereinsfliegerSignIn();
        when(restTemplate.postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class)))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.create(HttpStatus.FORBIDDEN, "Forbidden", null, null, null));

        assertThrows(VFAccessDeniedException.class, () -> vfConnector.listMembers(loginRequest()));
        verify(restTemplate).delete(org.mockito.ArgumentMatchers.startsWith(VF_API_URL + "/auth/signout/"));
    }

    @Test
    void testListMembersWithWrongCredentialsFails() throws Exception {
        mockVereinsfliegerSignIn();
        VFResponse refused = new VFResponse();
        refused.setHttpstatuscode(HttpStatus.FORBIDDEN.value());
        when(restTemplate.postForObject(eq(VF_API_URL + "/auth/signin"), any(), eq(VFResponse.class))).thenReturn(refused);

        assertThrows(org.springframework.security.authentication.BadCredentialsException.class, () -> vfConnector.listMembers(loginRequest()));
        verify(restTemplate, never()).postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class));
    }

    /** Signs in through the app, which keeps the Vereinsflieger session of the user. */
    private void signInThroughTheApp() throws Exception {
        mockVereinsfliegerSignIn();
        when(userRepository.findByUsername(any())).thenReturn(java.util.Optional.empty());
        when(participantRepository.findFirstByEmailIgnoreCase(VF_EMAIL)).thenReturn(java.util.Optional.of(participant()));
        vfConnector.signIn(loginRequest());
        org.mockito.Mockito.clearInvocations(restTemplate);
    }

    @Test
    void testListMembersWithTheSessionOfTheSignInNeedsNoNewSignIn() throws Exception {
        signInThroughTheApp();
        String body = Files.readString(Paths.get("src/test/resources/plugins/vf/member_list_response.json"));
        when(restTemplate.postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class))).thenReturn(body);

        assertEquals(2, vfConnector.listMembers(VF_EMAIL.toUpperCase()).size());
        assertEquals(2, vfConnector.listMembers(VF_EMAIL).size());

        verify(restTemplate, never()).postForObject(eq(VF_API_URL + "/auth/signin"), any(), eq(VFResponse.class));
        verify(restTemplate, never()).getForObject(VF_API_URL + "/auth/accesstoken", VFRequestTokenResponse.class);
        // the session stays open for the next import
        verify(restTemplate, never()).delete(org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void testListMembersWithoutSessionNeedsTheCredentials() {
        assertThrows(VFSessionExpiredException.class, () -> vfConnector.listMembers(VF_EMAIL));
        verify(restTemplate, never()).postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class));
    }

    @Test
    void testAnEndedSessionIsForgottenAndNeedsTheCredentials() throws Exception {
        signInThroughTheApp();
        when(restTemplate.postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class)))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "Unauthorized", null, null, null));
        when(restTemplate.postForObject(eq(VF_API_URL + "/auth/getuser"), any(), eq(VFUserResponse.class)))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "Unauthorized", null, null, null));

        assertThrows(VFSessionExpiredException.class, () -> vfConnector.listMembers(VF_EMAIL));
        org.mockito.Mockito.clearInvocations(restTemplate);
        // forgotten: Vereinsflieger is not asked again
        assertThrows(VFSessionExpiredException.class, () -> vfConnector.listMembers(VF_EMAIL));
        verify(restTemplate, never()).postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class));
    }

    @Test
    void testAValidSessionWithoutTheRightIsDeniedAndKept() throws Exception {
        signInThroughTheApp();
        when(restTemplate.postForObject(eq(VF_API_URL + "/user/list"), any(), eq(String.class)))
                .thenThrow(org.springframework.web.client.HttpClientErrorException.create(HttpStatus.FORBIDDEN, "Forbidden", null, null, null));

        assertThrows(VFAccessDeniedException.class, () -> vfConnector.listMembers(VF_EMAIL));
        assertThrows(VFAccessDeniedException.class, () -> vfConnector.listMembers(VF_EMAIL));
    }
}
