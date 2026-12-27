package de.ct.manager.schedule.plugins.vf;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.DigestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import de.ct.manager.schedule.authentication.LoginRequest;
import de.ct.manager.schedule.participant.Participant;
import de.ct.manager.schedule.participant.ParticipantRepository;
import de.ct.manager.schedule.security.JwtUtils.LoginMethod;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.tenant.Tenants;
import de.ct.manager.schedule.user.MembershipService;
import de.ct.manager.schedule.user.User;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.user.UserRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.decorators.Decorators;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/*
 * This class represents the connector to the German 'vereinsflieger.de' API. It is used for data fetching and authentication when a
 * Vereinsflieger API key is set ({@link VFApiKeyStore}).
 */
@Component
@Slf4j
public class VFConnector {

    private RestTemplate restTemplate;
    private String apiUrl;
    private VFApiKeyStore apiKeyStore;
    private UserRepository userRepository;
    private MembershipService memberships;
    private ParticipantRepository participantRepository;
    private PasswordEncoder passwordEncoder;
    private Tenants tenants;
    private CircuitBreaker circuitBreaker;
    private final ObjectMapper memberListMapper = new ObjectMapper();

    /**
     * Vereinsflieger sessions of the app sign in by club and username (lower case), kept in memory so a later member import does
     * not ask for the credentials again (the 2FA code cannot be reused). Only the access token is kept, never the
     * password. Vereinsflieger ends a session on its own; then the import asks for the credentials again.
     */
    private final Map<String, String> sessions = new ConcurrentHashMap<>();

    public VFConnector(RestTemplate restTemplate, @Value("${vf.api.url}") String apiUrl, VFApiKeyStore apiKeyStore, UserRepository userRepository, MembershipService memberships,
            ParticipantRepository participantRepository, PasswordEncoder passwordEncoder, Tenants tenants) {
        this.tenants = tenants;
        this.restTemplate = restTemplate;
        this.apiUrl = apiUrl;
        this.apiKeyStore = apiKeyStore;
        this.userRepository = userRepository;
        this.memberships = memberships;
        this.participantRepository = participantRepository;
        this.passwordEncoder = passwordEncoder;

        // Configure the Circuit Breaker
        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(50) // Open the circuit if 50% of calls fail
                .waitDurationInOpenState(Duration.ofSeconds(30)) // Wait 30 seconds before retrying
                .slidingWindowSize(10) // Evaluate the last 10 calls
                .build();

        this.circuitBreaker = CircuitBreaker.of("VFConnectorCircuitBreaker", config);
    }

    public String getRequestToken() {
        log.info("Requesting VF access token from {}/auth/accesstoken", apiUrl);
        // Define the API call logic
        Supplier<String> apiCall = () -> {
            VFRequestTokenResponse response = restTemplate.getForObject(apiUrl + "/auth/accesstoken", VFRequestTokenResponse.class);
            String token = response != null ? response.getAccesstoken() : null;
            log.debug("VF access token response: {}", response);
            return token;
        };

        // Wrap the API call with the Circuit Breaker
        Supplier<String> decoratedCall = Decorators.ofSupplier(apiCall)
                .withCircuitBreaker(circuitBreaker)
                .decorate();

        try {
            String token = decoratedCall.get();
            if (token == null) {
                log.warn("VF access token response was null or empty");
            } else {
                log.info("VF access token retrieved successfully (length={})", token.length());
            }
            return token;
        } catch (Exception e) {
            log.error("Failed to retrieve VF access token. Circuit breaker state: {}. Error: {}",
                    circuitBreaker.getState(), e.getMessage(), e);
            return "Fallback: API is currently unavailable";
        }
    }

    /**
     * Signs in at Vereinsflieger with the given API key and returns the Vereinsflieger user, without touching the local
     * accounts. Used to check a new API key before it is stored. Wrong credentials or key: {@link BadCredentialsException};
     * Vereinsflieger not reachable: {@link RuntimeException}.
     */
    public VFUserResponse verify(String apiKey, LoginRequest loginRequest) {
        String accesstoken = authenticate(apiKey, loginRequest);
        VFUserResponse userResponse = getUser(accesstoken);
        if (userResponse == null || userResponse.getEmail() == null) {
            throw new BadCredentialsException("Vereinsflieger returned no user");
        }
        return userResponse;
    }

    /** Signs in at Vereinsflieger and returns the access token of the session. */
    private String authenticate(String apiKey, LoginRequest loginRequest) {
        String accesstoken = getRequestToken();
        if (accesstoken == null) {
            log.error("signIn aborted: access token is null");
            throw new RuntimeException("Failed to retrieve access token from VF API");
        }
        if (accesstoken.startsWith("Fallback:")) {
            log.error("signIn aborted: VF API unavailable ({})", accesstoken);
            throw new RuntimeException(accesstoken);
        }

        VFLoginRequest vfLoginRequest = new VFLoginRequest();
        vfLoginRequest.setAppkey(apiKey);
        vfLoginRequest.setUsername(loginRequest.getUsername());
        vfLoginRequest.setPassword(md5(loginRequest.getPassword()));
        vfLoginRequest.setAuthSecret(loginRequest.getAuthSecret());
        vfLoginRequest.setAccesstoken(accesstoken);

        log.info("Sending VF signin request for user: {}", loginRequest.getUsername());
        Supplier<VFResponse> loginCall = () -> {
            return restTemplate.postForObject(apiUrl + "/auth/signin", vfLoginRequest, VFResponse.class);
        };

        Supplier<VFResponse> decoratedLoginCall = Decorators.ofSupplier(loginCall)
            .withCircuitBreaker(circuitBreaker)
            .decorate();

        VFResponse loginResponse = decoratedLoginCall.get();
        log.debug("VF signin response status: {}", loginResponse != null ? loginResponse.getHttpstatuscode() : "null");

        if (loginResponse == null || loginResponse.getHttpstatuscode() != HttpStatus.OK.value()) {
            log.warn("VF signin failed for user: {} — HTTP status: {}", loginRequest.getUsername(),
                    loginResponse != null ? loginResponse.getHttpstatuscode() : "null");
            throw new BadCredentialsException("Invalid username or password");
        }
        return accesstoken;
    }

    private static String md5(String password) {
        return DigestUtils.md5DigestAsHex((password == null ? "" : password).getBytes());
    }

    public Authentication signIn(LoginRequest loginRequest) {
        log.info("VF signIn attempt for user: {}", loginRequest.getUsername());
        String apiKey = apiKeyStore.currentKey()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No Vereinsflieger API key set"));
        String accesstoken = authenticate(apiKey, loginRequest);
        String password = md5(loginRequest.getPassword());

        VFUserResponse userResponse = getUser(accesstoken);
        log.debug("VF getUser response: email={}", userResponse != null ? userResponse.getEmail() : "null");

        if (userResponse != null && userResponse.getEmail() != null) {
            // save user to db and return user authentication
            // somebody the club added may be in the member list with another spelling of the address
            Optional<User> user = userRepository.findByUsername(userResponse.getEmail())
                    .or(() -> userRepository.findPendingMember(userResponse.getEmail()));
            Optional<Participant> participant = participantRepository.findFirstByEmailIgnoreCase(userResponse.getEmail());
            boolean admin = user.filter(existing -> (existing.isSuperAdmin() && !tenants.isShared()) || memberships.isAdmin(existing)).isPresent();
            // Only members with a participant may use the app; administrators are let in anyway so nobody locks them out.
            if (participant.isEmpty() && !admin) {
                log.warn("VF signin refused for user {}: no participant linked", userResponse.getEmail());
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No participant linked to this account");
            }
            String name = participant.map(Participant::getFullname).orElse(null);
            User account = user.orElseGet(() -> {
                log.info("VF user {} not found locally — creating new account", userResponse.getEmail());
                // no local password: a hash nobody knows the password for
                return memberships.createAccount(userResponse.getEmail(), passwordEncoder.encode(UUID.randomUUID().toString()), name);
            });
            if (participant.isPresent() || memberships.find(account).isPresent()) {
                // an account that is no member of this club yet (or any more) becomes one
                memberships.arriveThroughVereinsflieger(account, name);
            }
            Collection<? extends GrantedAuthority> authorities = memberships.details(account, LoginMethod.VF).getAuthorities();
            log.info("VF user {} authenticated with {}", userResponse.getEmail(), authorities);

            // keep the session for the member import (the sign in of an earlier login of the same user is replaced)
            sessions.put(sessionKey(account.getUsername()), accesstoken);

            UserDetails userDetails = new UserDetailsImpl(userResponse.getUid(),
                account.getUsername(),
                password,
                authorities
            );

            return new UsernamePasswordAuthenticationToken(userDetails, password);
        }

        log.error("VF signIn returned no user data for user: {}", loginRequest.getUsername());
        return null;
    }

    public VFUserResponse getUser(String accesstoken) {
        log.info("Requesting VF user info from {}/auth/getuser", apiUrl);
        VFRequest vfRequest = new VFRequest();
        vfRequest.setAccesstoken(accesstoken);

        Supplier<VFUserResponse> userCall = () -> {
            return restTemplate.postForObject(apiUrl + "/auth/getuser", vfRequest, VFUserResponse.class);
        };

        Supplier<VFUserResponse> decoratedUserCall = Decorators.ofSupplier(userCall)
            .withCircuitBreaker(circuitBreaker)
            .decorate();

        try {
            VFUserResponse response = decoratedUserCall.get();
            log.debug("VF getUser raw response: {}", response);
            return response;
        } catch (Exception e) {
            log.error("Failed to retrieve VF user info. Circuit breaker state: {}. Error: {}",
                    circuitBreaker.getState(), e.getMessage(), e);
            throw e;
        }
    }

    /**
     * Reads the member list of the club ({@code user/list}). Signs in with the given credentials (the account needs the
     * Vereinsflieger right "Mitgliederdaten bearbeiten") and the current API key, and signs out again afterwards.
     * Wrong credentials: {@link BadCredentialsException}; the account lacks the right: {@link VFAccessDeniedException};
     * no API key: {@code 503}; Vereinsflieger not reachable: {@link RuntimeException}.
     */
    public List<VFMember> listMembers(LoginRequest loginRequest) {
        String apiKey = apiKeyStore.currentKey()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "No Vereinsflieger API key set"));
        String accesstoken;
        try {
            accesstoken = authenticate(apiKey, loginRequest);
        } catch (HttpClientErrorException e) {
            // Vereinsflieger answers a failed sign in with 403
            log.warn("VF signin for the member list failed for user {}: HTTP {}", loginRequest.getUsername(), e.getStatusCode().value());
            throw new BadCredentialsException("Invalid username or password");
        }
        try {
            return readMemberList(accesstoken);
        } finally {
            signOut(accesstoken);
        }
    }

    /**
     * Reads the member list with the Vereinsflieger session kept from the app sign in of the given user, without asking
     * for credentials again. No session kept or Vereinsflieger ended it: {@link VFSessionExpiredException} (the session
     * is forgotten); the account lacks the right: {@link VFAccessDeniedException} (the session is kept);
     * Vereinsflieger not reachable: {@link RuntimeException}. The session stays open for further imports.
     */
    public List<VFMember> listMembers(String username) {
        String key = sessionKey(username);
        String accesstoken = sessions.get(key);
        if (accesstoken == null) {
            throw new VFSessionExpiredException("No Vereinsflieger session for " + username);
        }
        try {
            return readMemberList(accesstoken);
        } catch (VFAccessDeniedException e) {
            // 401/403 means either "session ended" or "right missing": the user info tells them apart
            if (sessionValid(accesstoken, username)) {
                throw e;
            }
            sessions.remove(key, accesstoken);
            log.info("VF session of {} has ended, the member import needs the credentials again", username);
            throw new VFSessionExpiredException("The Vereinsflieger session has ended");
        }
    }

    /** Whether Vereinsflieger still knows the session as the one of the given user. */
    private boolean sessionValid(String accesstoken, String username) {
        try {
            VFUserResponse user = getUser(accesstoken);
            return user != null && user.getEmail() != null && user.getEmail().equalsIgnoreCase(username);
        } catch (HttpClientErrorException e) {
            return false;
        }
    }

    private static String sessionKey(String username) {
        return TenantContext.current() + ":" + (username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
    }

    /** {@code user/list} with the given session; 401/403 (as HTTP status or in the body): {@link VFAccessDeniedException}. */
    private List<VFMember> readMemberList(String accesstoken) {
        VFRequest request = new VFRequest();
        request.setAccesstoken(accesstoken);
        Supplier<String> listCall = () -> restTemplate.postForObject(apiUrl + "/user/list", request, String.class);
        String body;
        try {
            body = Decorators.ofSupplier(listCall).withCircuitBreaker(circuitBreaker).decorate().get();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                log.warn("VF refused the member list: HTTP {}", e.getStatusCode().value());
                throw new VFAccessDeniedException("Vereinsflieger refused the member list");
            }
            throw e;
        }
        List<VFMember> members = parseMembers(body);
        log.info("Read {} members from Vereinsflieger", members.size());
        return members;
    }

    /** Ends the Vereinsflieger session; failures are only logged. */
    private void signOut(String accesstoken) {
        try {
            restTemplate.delete(apiUrl + "/auth/signout/" + accesstoken);
        } catch (RuntimeException e) {
            log.warn("VF signout failed: {}", e.getMessage());
        }
    }

    /**
     * Parses the answer of {@code user/list}. Vereinsflieger returns an object with the members under numeric keys
     * ({@code "0"}, {@code "1"} …) next to {@code httpstatuscode}; a plain array is accepted as well.
     */
    List<VFMember> parseMembers(String body) {
        if (body == null || body.isBlank()) {
            return List.of();
        }
        JsonNode root = memberListMapper.readTree(body);
        JsonNode status = root.get("httpstatuscode");
        if (status != null && !status.isNull()) {
            int code = status.asInt();
            if (code == 401 || code == 403) {
                throw new VFAccessDeniedException("Vereinsflieger refused the member list");
            }
            if (code != HttpStatus.OK.value()) {
                throw new IllegalStateException("Vereinsflieger answered the member list with " + code);
            }
        }
        List<VFMember> members = new ArrayList<>();
        for (JsonNode node : root) {
            if (!node.isObject()) {
                continue;
            }
            members.add(new VFMember(
                    text(node, "uid"),
                    text(node, "firstname"),
                    text(node, "lastname"),
                    text(node, "email"),
                    phone(node, "mobilenumber", "phonenumber2"),
                    phone(node, "homenumber", "phonenumber"),
                    date(node, "birthday"),
                    date(node, "memberbegin"),
                    date(node, "memberend"),
                    text(node, "memberstatus"),
                    strings(node, "roles"),
                    strings(node, "sector"),
                    strings(node, "functions")));
        }
        return members;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainer()) {
            return null;
        }
        String text = value.asString().trim();
        return text.isEmpty() ? null : text;
    }

    /** The first of the fields with a number; one too long to be stored counts as none. */
    private static String phone(JsonNode node, String... fields) {
        return Arrays.stream(fields).map(field -> text(node, field)).filter(number -> number != null && number.length() <= Participant.PHONE_LENGTH)
                .findFirst().orElse(null);
    }

    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("dd.MM.yyyy"));

    /** A date as {@code yyyy-MM-dd} (a time part is ignored) or {@code dd.MM.yyyy}; empty and {@code 0000-00-00} are {@code null}. */
    static LocalDate date(JsonNode node, String field) {
        String text = text(node, field);
        if (text == null || text.startsWith("0000")) {
            return null;
        }
        String date = text.length() > 10 ? text.substring(0, 10) : text;
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(date, format);
            } catch (DateTimeParseException e) {
                // next format
            }
        }
        log.warn("Unreadable date in the Vereinsflieger field {}", field);
        return null;
    }

    /** A string array; also accepts a comma separated string or objects (their first text value). */
    private static List<String> strings(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        if (value.isContainer()) {
            for (JsonNode element : value) {
                if (element.isObject()) {
                    for (JsonNode inner : element) {
                        if (inner.isValueNode() && !inner.isNull()) {
                            add(result, inner.asString());
                            break;
                        }
                    }
                } else if (element.isValueNode() && !element.isNull()) {
                    add(result, element.asString());
                }
            }
        } else {
            Arrays.stream(value.asString().split(",")).forEach(part -> add(result, part));
        }
        return result;
    }

    private static void add(List<String> list, String value) {
        String trimmed = value == null ? "" : value.trim();
        if (!trimmed.isEmpty() && !list.contains(trimmed)) {
            list.add(trimmed);
        }
    }
}
