package de.ct.manager.schedule.plugins.whatsapp;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.Map;

import org.springframework.stereotype.Component;

import de.ct.manager.schedule.plugins.whatsapp.WhatsAppSettings.Gateway;
import tools.jackson.databind.json.JsonMapper;

/** Sends a text through a gateway with the API of wwebjs-api ({@code POST …/client/sendMessage/<session>}, header {@code x-api-key}). */
@Component
public class WhatsAppClient {

    /** Redirects are not followed: they would take the key to another address. */
    private final HttpClient http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5)).build();
    private final JsonMapper mapper = JsonMapper.builder().build();

    /**
     * {@code number}: international, digits only. Answers the HTTP status of the gateway, which waits until the message is sent.
     * {@link IOException} when it cannot be reached or does not answer.
     */
    public int send(Gateway gateway, String number, String text) throws IOException, InterruptedException {
        String body = mapper.writeValueAsString(Map.of("chatId", number + "@c.us", "contentType", "string", "content", text));
        HttpRequest request = HttpRequest.newBuilder(gateway.url()).timeout(Duration.ofSeconds(30)).header("Content-Type", "application/json")
                .header("x-api-key", gateway.apiKey()).POST(BodyPublishers.ofString(body)).build();
        return http.send(request, BodyHandlers.discarding()).statusCode();
    }
}
