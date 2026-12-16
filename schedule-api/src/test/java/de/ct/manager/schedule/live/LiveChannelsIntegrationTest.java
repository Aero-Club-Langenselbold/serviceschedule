package de.ct.manager.schedule.live;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;

import com.zaxxer.hikari.HikariDataSource;

import de.ct.manager.schedule.security.JwtUtils;
import de.ct.manager.schedule.tenant.ClubModule;
import de.ct.manager.schedule.tenant.RequiresModule;
import de.ct.manager.schedule.tenant.TenantContext;
import de.ct.manager.schedule.user.UserRepository;
import de.ct.manager.schedule.user.UserRole;
import de.ct.manager.schedule.util.AbstractIntegrationTest;
import jakarta.servlet.http.HttpServletRequest;

/** Live channels over real HTTP, with a database pool far smaller than the number of channels. */
@ExtendWith(OutputCaptureExtension.class)
@Import(LiveChannelsIntegrationTest.Channels.class)
@TestPropertySource(properties = { "spring.datasource.url=jdbc:h2:mem:live", "spring.datasource.hikari.maximum-pool-size=3", "spring.datasource.hikari.connection-timeout=2000",
        "app.liveHeartbeatMs=300", "app.liveDurationMs=4000" })
@Timeout(60)
class LiveChannelsIntegrationTest extends AbstractIntegrationTest {

    private static final int CHANNELS = 25;

    /** As a module will use it: closed without the module, reads with Hibernate before it opens the channel. */
    @TestConfiguration
    static class Channels {

        @RestController
        @RequiresModule(ClubModule.SCHEDULE)
        static class ChannelController {

            private final LiveChannels channels;
            private final UserRepository users;

            ChannelController(LiveChannels channels, UserRepository users) {
                this.channels = channels;
                this.users = users;
            }

            @GetMapping("/test-channel/{topic}")
            public ResponseEntity<SseEmitter> open(@PathVariable String topic, HttpServletRequest request) {
                Assertions.assertThat(users.count()).isPositive();
                return channels.open(topic, request);
            }
        }
    }

    private record Channel(HttpResponse<InputStream> response, BufferedReader reader) {

        /** The next signal as "name:data", without the signs of life; {@code null} at the proper end of the channel. */
        String next() throws IOException {
            String name = null;
            for (String line = reader.readLine(); line != null; line = reader.readLine()) {
                if (line.startsWith("event:")) {
                    name = line.substring("event:".length()).strip();
                } else if (line.startsWith("data:")) {
                    return name + ":" + line.substring("data:".length()).strip();
                }
            }
            return null;
        }
    }

    @Autowired
    private LiveChannels channels;
    @Autowired
    private HikariDataSource dataSource;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private JwtUtils jwtUtils;

    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private Channel open(String path, UserRole role) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(createURLWithPort(path)))
                .header(HttpHeaders.AUTHORIZATION, createHeadersWithToken(role).getFirst(HttpHeaders.AUTHORIZATION)).timeout(Duration.ofSeconds(10)).build();
        HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        return new Channel(response, new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8)));
    }

    private static void assertQuiet(CapturedOutput output) {
        Assertions.assertThat(output.getAll()).doesNotContain("ERROR", "Exception");
    }

    @Test
    void testMoreChannelsThanDatabaseConnections() throws Exception {
        List<Channel> open = new ArrayList<>();
        for (int i = 0; i < CHANNELS; i++) {
            Channel channel = open("test-channel/many", UserRole.ROLE_USER);
            Assertions.assertThat(channel.response().statusCode()).as("channel " + i).isEqualTo(200);
            Assertions.assertThat(channel.next()).isEqualTo("connected:");
            open.add(channel);
        }
        Assertions.assertThat(dataSource.getHikariPoolMXBean().getActiveConnections()).isZero();
        ResponseEntity<String> ordinary = restTemplate.exchange(createURLWithPort("plan/list"), HttpMethod.GET, new HttpEntity<>(createHeadersWithToken(UserRole.ROLE_USER)), String.class);
        Assertions.assertThat(ordinary.getStatusCode()).isEqualTo(HttpStatus.OK);

        // neither another club nor another topic gets through
        try (var club = TenantContext.enter("another-club")) {
            channels.send("many", "foreign", "");
        }
        channels.send("other", "foreign", "");
        channels.send("many", "attendees", "12");
        channels.send("many", "attendees", "13");
        for (Channel channel : open) {
            Assertions.assertThat(channel.next()).isEqualTo("attendees:12");
            Assertions.assertThat(channel.next()).isEqualTo("attendees:13");
        }
    }

    @Test
    void testAChannelSendsSignsOfLifeAndEndsProperly(CapturedOutput output) throws Exception {
        Channel channel = open("test-channel/quiet", UserRole.ROLE_USER);
        HttpHeaders headers = new HttpHeaders();
        channel.response().headers().map().forEach(headers::addAll);
        Assertions.assertThat(headers.getFirst("X-Accel-Buffering")).isEqualTo("no");
        Assertions.assertThat(headers.getCacheControl()).contains("no-store");
        Assertions.assertThat(headers.getContentType().toString()).startsWith("text/event-stream");

        List<String> lines = channel.reader().lines().toList(); // fails unless the server ends the answer properly
        Assertions.assertThat(lines.stream().filter(":"::equals).count()).isGreaterThan(5);
        Thread.sleep(500);
        assertQuiet(output);
    }

    @Test
    void testAChannelEndsWithTheToken() throws Exception {
        Object expiration = ReflectionTestUtils.getField(jwtUtils, "jwtExpirationMs");
        long start = System.nanoTime();
        try {
            ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", 2000);
            Channel channel = open("test-channel/short", UserRole.ROLE_USER);
            Assertions.assertThat(channel.next()).isEqualTo("connected:");
            Assertions.assertThat(channel.next()).isNull();
        } finally {
            ReflectionTestUtils.setField(jwtUtils, "jwtExpirationMs", expiration);
        }
        // the server looks for ended channels once a second
        Assertions.assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(3600));
    }

    @Test
    void testAClosedPageLeavesNothingBehind(CapturedOutput output) throws Exception {
        Channel channel = open("test-channel/closed", UserRole.ROLE_USER);
        Assertions.assertThat(channel.next()).isEqualTo("connected:");
        channel.response().body().close();
        for (int i = 0; i < 30 && !topics().contains("closed"); i++) {
            Thread.sleep(50);
        }
        for (int i = 0; i < 60 && topics().contains("closed"); i++) {
            Thread.sleep(50);
        }
        Assertions.assertThat(topics()).doesNotContain("closed");
        assertQuiet(output);
    }

    private String topics() {
        return String.valueOf(ReflectionTestUtils.getField(channels, "channels"));
    }

    @Test
    void testOnlySuperAdministratorsTestTheChannelOfTheInstallation() throws Exception {
        Assertions.assertThat(open("platform/live-test", UserRole.ROLE_ADMIN).response().statusCode()).isEqualTo(403);
        jdbcTemplate.update("UPDATE auth_user SET super_admin = TRUE WHERE username = 'admin@test.de'");
        Channel channel = open("platform/live-test", UserRole.ROLE_ADMIN);
        Assertions.assertThat(channel.response().statusCode()).isEqualTo(200);
        Assertions.assertThat(channel.next()).isEqualTo("connected:");
    }
}
