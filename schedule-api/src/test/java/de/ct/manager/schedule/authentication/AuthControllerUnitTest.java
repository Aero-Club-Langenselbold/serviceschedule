package de.ct.manager.schedule.authentication;

import static de.ct.manager.schedule.util.TestUtils.TEST_ADMIN;
import static de.ct.manager.schedule.util.TestUtils.TEST_ADMIN_PW;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.user.Role;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractControllerUnitTest;

@WebMvcTest(AuthController.class)
public class AuthControllerUnitTest extends AbstractControllerUnitTest {

    @Test
    void testSignInSuccess() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);

        mockMvc.perform(
            post("/auth/signin")
                .content(objectMapper.writeValueAsString(new LoginRequest(TEST_ADMIN, TEST_ADMIN_PW, null, null)))
                .contentType("application/json")
            )
            .andDo(print())
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.username", is(TEST_ADMIN)))
            .andExpect(jsonPath("$.id", is("1234")))
            .andExpect(jsonPath("$.token", notNullValue()))
            .andExpect(jsonPath("$.roles", notNullValue()));
    }

    @Test
    void testLoginOptionsTellOnlyWhetherVereinsfliegerIsUsed() throws Exception {
        when(vfApiKeyStore.securityQuestion()).thenReturn(Optional.of("Lieblingsfarbe?"));
        when(vfApiKeyStore.securityAnswer()).thenReturn(Optional.of("Blau"));

        // the security question belongs to the Vereinsflieger sign in
        when(vfApiKeyStore.isEnabled()).thenReturn(false);
        mockMvc.perform(get("/auth/login-options"))
            .andExpect(status().isOk())
            .andExpect(content().json("{\"vfLogin\":false,\"securityQuestion\":null}", true));

        when(vfApiKeyStore.isEnabled()).thenReturn(true);
        mockMvc.perform(get("/auth/login-options"))
            .andExpect(status().isOk())
            .andExpect(content().json("{\"vfLogin\":true,\"securityQuestion\":\"Lieblingsfarbe?\"}", true));
    }

    @Test
    void testSignInUsesVereinsfliegerWhenAnApiKeyIsSet() throws Exception {
        when(vfApiKeyStore.isEnabled()).thenReturn(true);
        when(vfApiKeyStore.securityQuestion()).thenReturn(Optional.of("Lieblingsfarbe?"));
        when(vfApiKeyStore.securityAnswer()).thenReturn(Optional.of("Blau"));
        UserDetailsImpl details = new UserDetailsImpl("vf-1", TEST_ADMIN, "x", de.ct.manager.schedule.util.TestUtils.createAuthorities(UserRole.ROLE_USER));
        when(vfConnector.signIn(any())).thenReturn(new UsernamePasswordAuthenticationToken(details, "x"));

        mockMvc.perform(
            post("/auth/signin")
                .content(objectMapper.writeValueAsString(new LoginRequest(TEST_ADMIN, TEST_ADMIN_PW, "123456", "blau")))
                .contentType("application/json")
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username", is(TEST_ADMIN)));

        verify(authenticationManager, never()).authenticate(any());
    }

    @Test
    void testTheSecurityAnswerIsCheckedBeforeVereinsflieger() throws Exception {
        when(vfApiKeyStore.isEnabled()).thenReturn(true);
        when(vfApiKeyStore.securityQuestion()).thenReturn(Optional.of("Lieblingsfarbe?"));
        when(vfApiKeyStore.securityAnswer()).thenReturn(Optional.of("Blau"));

        for (String answer : new String[] { "Rot", null }) {
            mockMvc.perform(
                post("/auth/signin")
                    .content(objectMapper.writeValueAsString(new LoginRequest(TEST_ADMIN, TEST_ADMIN_PW, "123456", answer)))
                    .contentType("application/json")
                )
                .andExpect(status().isBadRequest());
        }
        verify(vfConnector, never()).signIn(any());
    }

    @Test
    void testTheVereinsfliegerSignInIsClosedWithoutSecurityQuestion() throws Exception {
        when(vfApiKeyStore.isEnabled()).thenReturn(true);

        mockMvc.perform(
            post("/auth/signin")
                .content(objectMapper.writeValueAsString(new LoginRequest(TEST_ADMIN, TEST_ADMIN_PW, "123456", "Blau")))
                .contentType("application/json")
            )
            .andExpect(status().isServiceUnavailable());
        verify(vfConnector, never()).signIn(any());
    }

    @Test
    void testSignInIsLocalWithoutApiKey() throws Exception {
        mockValidAuthentication(UserRole.ROLE_ADMIN);
        when(vfApiKeyStore.isEnabled()).thenReturn(false);

        mockMvc.perform(
            post("/auth/signin")
                .content(objectMapper.writeValueAsString(new LoginRequest(TEST_ADMIN, TEST_ADMIN_PW, null, null)))
                .contentType("application/json")
            )
            .andExpect(status().isOk());

        verify(vfConnector, never()).signIn(any());
    }

    @Test
    void testSignInFailure() throws Exception {
        UsernamePasswordAuthenticationToken token = new UsernamePasswordAuthenticationToken(TEST_ADMIN, "I'm_pretty_wrong");

        when(userRepository.findByUsername(TEST_ADMIN)).thenReturn(Optional.of(createTestUser(UserRole.ROLE_ADMIN)));
        when(authenticationManager.authenticate(token)).thenThrow(new BadCredentialsException("Bad credentials"));

        mockMvc.perform(
            post("/auth/signin")
                .content(objectMapper.writeValueAsString(new LoginRequest(TEST_ADMIN, "I'm_pretty_wrong", null, null)))
                .contentType("application/json")
            )
            .andDo(print())
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));
    }

    @Test
    void testSignUpSuccess() throws Exception {

        Role userRole = new Role();
        userRole.setName(UserRole.ROLE_USER);

        when(userRepository.existsByUsername(TEST_ADMIN)).thenReturn(false);
        when(participantRepository.findByEmail(TEST_ADMIN)).thenReturn(Optional.of(createTestParticipant("4711")));
        when(roleRepository.findByName(UserRole.ROLE_USER)).thenReturn(Optional.of(userRole));

        mockMvc.perform(
            post("/auth/signup")
                .content(objectMapper.writeValueAsString(new SignupRequest(TEST_ADMIN, TEST_ADMIN_PW, "4711")))
                .contentType("application/json")
            )
            .andDo(print())
            .andExpect(status().isOk());
    }



    @Test
    void testRegistrationKeyError() throws Exception {

        when(userRepository.existsByUsername(TEST_ADMIN)).thenReturn(false);
        when(participantRepository.findByEmail(TEST_ADMIN)).thenReturn(Optional.of(createTestParticipant("4712")));

        mockMvc.perform(
            post("/auth/signup")
                .content(objectMapper.writeValueAsString(new SignupRequest(TEST_ADMIN, TEST_ADMIN_PW, "4711")))
                .contentType("application/json")
            )
            .andDo(print())
            .andExpect(status().isBadRequest());
    }

    @Test
    void testSignUpError() throws Exception {

        when(userRepository.existsByUsername(TEST_ADMIN)).thenReturn(true);

        mockMvc.perform(
            post("/auth/signup")
                .content(objectMapper.writeValueAsString(new SignupRequest(TEST_ADMIN, TEST_ADMIN_PW, "4711")))
                .contentType("application/json")
            )
            .andDo(print())
            .andExpect(status().isBadRequest());
    }

    private Participant createTestParticipant(String key) {
        Participant p = new Participant();
        p.setEmail(TEST_ADMIN);
        p.setRegistrationKey(key);
        return p;
    }
}
