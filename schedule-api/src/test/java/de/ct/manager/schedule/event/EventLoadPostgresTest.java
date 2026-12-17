package de.ct.manager.schedule.event;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.TestTenant;
import de.ct.manager.schedule.user.UserDetailsImpl;
import de.ct.manager.schedule.util.PostgresApplication;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;

/**
 * Phase 7 of docs/veranstaltungen-plan.md: 200 participants follow the event live on their devices and vote at the same
 * moment, over HTTP and on PostgreSQL with the pool of the production (10 connections). Prints the times it took.
 */
@Tag("postgres")
@Timeout(300)
@Slf4j
class EventLoadPostgresTest extends AbstractEventIntegrationTest {

    private static final int PARTICIPANTS = 200;
    private static final PostgreSQLContainer POSTGRES = PostgresApplication.start();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        PostgresApplication.register(registry, POSTGRES);
    }

    @Autowired
    private JwtUtils tokens;

    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).executor(Executors.newVirtualThreadPerTaskExecutor()).build();

    private record Channel(HttpResponse<java.io.InputStream> response, BufferedReader reader) {

        /** The name of the next signal, without the signs of life. */
        String next() throws java.io.IOException {
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.startsWith("event:")) {
                    return line.substring("event:".length()).strip();
                }
            }
            return null;
        }
    }

    @AfterEach
    void removeAccounts() {
        jdbcTemplate.update("DELETE FROM tenant_membership_role WHERE membership_id LIKE 'load-%'");
        jdbcTemplate.update("DELETE FROM tenant_membership WHERE id LIKE 'load-%'");
        jdbcTemplate.update("DELETE FROM auth_user WHERE id LIKE 'load-%'");
    }

    private String token(String email) {
        return tokens.generateJwtToken(new UserDetailsImpl(email, email, "", List.of()));
    }

    private Channel open(String event, String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(createURLWithPort("events/" + event + "/stream"))).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .timeout(Duration.ofSeconds(60)).build();
        HttpResponse<java.io.InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        Assertions.assertThat(response.statusCode()).isEqualTo(200);
        Channel channel = new Channel(response, new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8)));
        Assertions.assertThat(channel.next()).isEqualTo("connected");
        return channel;
    }

    private static <T> List<T> all(ExecutorService executor, List<Callable<T>> calls) throws Exception {
        List<T> results = new ArrayList<>();
        for (Future<T> future : executor.invokeAll(calls, 120, TimeUnit.SECONDS)) {
            results.add(future.get());
        }
        return results;
    }

    /** How long until every channel got the signal. */
    private static long untilEveryoneHears(ExecutorService executor, List<Channel> channels, String signal, Runnable cause) throws Exception {
        CountDownLatch listening = new CountDownLatch(channels.size());
        List<Future<String>> heard = new ArrayList<>();
        for (Channel channel : channels) {
            heard.add(executor.submit(() -> {
                listening.countDown();
                return channel.next();
            }));
        }
        listening.await();
        long start = System.nanoTime();
        cause.run();
        for (Future<String> future : heard) {
            Assertions.assertThat(future.get(30, TimeUnit.SECONDS)).isEqualTo(signal);
        }
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    @Test
    void testTwoHundredParticipantsFollowLiveAndVoteAtOnce() throws Exception {
        String event = running("LIST");
        List<String> tokens = new ArrayList<>();
        for (int i = 0; i < PARTICIPANTS; i++) {
            String id = String.format("load-%03d", i);
            String email = id + "@test.com";
            member(id, email);
            jdbcTemplate.update("INSERT INTO auth_user (id, version, username, password) VALUES (?, 0, ?, 'x')", id, email);
            jdbcTemplate.update("INSERT INTO tenant_membership (id, version, tenant_id, user_id) VALUES (?, 0, ?, ?)", id, TestTenant.ID, id);
            jdbcTemplate.update("INSERT INTO tenant_membership_role (membership_id, role) VALUES (?, 'ROLE_USER')", id);
            tokens.add(token(email));
        }

        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            long start = System.nanoTime();
            List<Integer> joined = all(executor, tokens.stream().<Callable<Integer>>map(token -> () -> {
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(token);
                return call(HttpMethod.POST, "events/" + event + "/join", headers, null).getStatusCode().value();
            }).toList());
            long joining = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            Assertions.assertThat(joined).containsOnly(200);

            start = System.nanoTime();
            List<Channel> channels = all(executor, tokens.stream().<Callable<Channel>>map(token -> () -> open(event, token)).toList());
            long connecting = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);

            JsonNode list = admin(HttpMethod.POST, "events/" + event + "/polls", Map.of("question", "Entlastung?", "type", "ANONYMOUS", "answerType", "YES_NO")).get("polls");
            String poll = "events/" + event + "/polls/" + list.get(0).get("id").asString();
            List<String> options = new ArrayList<>();
            list.get(0).get("options").forEach(option -> options.add(option.get("id").asString()));
            long opening = untilEveryoneHears(executor, channels, "polls", () -> admin(HttpMethod.POST, poll + "/open", null));

            CountDownLatch ready = new CountDownLatch(PARTICIPANTS);
            List<Long> latencies = Collections.synchronizedList(new ArrayList<>());
            start = System.nanoTime();
            List<Integer> voted = all(executor, java.util.stream.IntStream.range(0, PARTICIPANTS).<Callable<Integer>>mapToObj(i -> () -> {
                HttpHeaders headers = new HttpHeaders();
                headers.setBearerAuth(tokens.get(i));
                ready.countDown();
                ready.await();
                long own = System.nanoTime();
                int status = call(HttpMethod.PUT, poll + "/vote", headers, Map.of("optionIds", List.of(options.get(i % 3)))).getStatusCode().value();
                latencies.add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - own));
                return status;
            }).toList());
            long voting = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            Assertions.assertThat(voted).containsOnly(200);

            long closing = untilEveryoneHears(executor, channels, "polls", () -> admin(HttpMethod.POST, poll + "/close", null));
            JsonNode result = admin(HttpMethod.GET, "events/" + event + "/polls", null).get("polls").get(0).get("result");
            Assertions.assertThat(result.get("ballots").asInt()).isEqualTo(PARTICIPANTS);
            Assertions.assertThat(result.get("options").get(0).get("votes").asInt()).isEqualTo(67);
            Assertions.assertThat(result.get("options").get(2).get("votes").asInt()).isEqualTo(66);

            Collections.sort(latencies);
            log.warn("Load of {} participants: joining {} ms, connecting {} ms, the opened poll reached everybody in {} ms, all voted in {} ms "
                    + "(each vote: median {} ms, 95 % {} ms, slowest {} ms), the closed poll reached everybody in {} ms", PARTICIPANTS, joining, connecting, opening, voting,
                    latencies.get(PARTICIPANTS / 2), latencies.get(PARTICIPANTS * 95 / 100), latencies.getLast(), closing);
            // generous: a meeting waits a few seconds, not a minute
            Assertions.assertThat(voting).isLessThan(30_000);
            Assertions.assertThat(Math.max(opening, closing)).isLessThan(5_000);
            for (Channel channel : channels) {
                channel.response().body().close();
            }
        }
    }
}
