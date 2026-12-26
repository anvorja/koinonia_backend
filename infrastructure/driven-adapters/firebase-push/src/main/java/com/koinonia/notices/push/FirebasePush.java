package com.koinonia.notices.push;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.PushSender;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/** Firebase Cloud Messaging. Google receives the words of the notice, which never say who or why. */
class FirebasePush implements PushSender {
    /** The application creates this channel, so the phone rings. */
    static final String CHANNEL = "avisos";
    private static final Logger LOG = LoggerFactory.getLogger(FirebasePush.class);
    private static final Duration MARGIN = Duration.ofMinutes(5);
    private static final String GRANT = "urn:ietf:params:oauth:grant-type:jwt-bearer";

    private final RestClient http;
    private final FirebaseKey key;
    private final Clock clock;
    private Access access = new Access(null, Instant.EPOCH);

    FirebasePush(RestClient.Builder http, FirebaseKey key, Clock clock) {
        this.http = http.build();
        this.key = key;
        this.clock = clock;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    /** It is not repeated here: the queue does it later, and the tag makes a second one replace the first. */
    @Override
    public Outcome send(String deviceToken, Notice notice) {
        final String token;
        try {
            token = accessToken();
        } catch (RestClientException refused) {
            LOG.error("Google did not accept the key of Firebase: {}", refused instanceof
                    RestClientResponseException answer ? answer.getStatusCode() : refused.getClass().getSimpleName());
            return Outcome.UNAVAILABLE;
        }
        try {
            http.post().uri("https://fcm.googleapis.com/v1/projects/{project}/messages:send", key.projectId())
                    .headers(headers -> headers.setBearerAuth(token))
                    .contentType(MediaType.APPLICATION_JSON).body(message(deviceToken, notice))
                    .retrieve().toBodilessEntity();
            return Outcome.SENT;
        } catch (RestClientResponseException refused) {
            return outcome(refused);
        } catch (RestClientException silent) {
            LOG.warn("Firebase did not answer: {}", silent.getClass().getSimpleName());
            return Outcome.UNAVAILABLE;
        }
    }

    /** The log never has the body, which could repeat the identifier of the phone. */
    private Outcome outcome(RestClientResponseException refused) {
        final HttpStatusCode status = refused.getStatusCode();
        if (status.isSameCodeAs(HttpStatus.NOT_FOUND) && refused.getResponseBodyAsString().contains("UNREGISTERED")) {
            return Outcome.GONE;
        }
        LOG.warn("Firebase refused a notice: {}", status);
        if (status.isSameCodeAs(HttpStatus.BAD_REQUEST)) {
            return Outcome.REFUSED;
        }
        forgetAccess();
        return Outcome.UNAVAILABLE;
    }

    private static Map<String, Object> message(String deviceToken, Notice notice) {
        final String id = notice.id().toString();
        return Map.of("message", Map.of(
                "token", deviceToken,
                "notification", Map.of("title", notice.kind().title(), "body", notice.kind().text()),
                "data", Map.of("kind", notice.kind().name()),
                "android", Map.of("priority", "HIGH", "ttl", "3600s",
                        "notification", Map.of("channel_id", CHANNEL, "tag", id)),
                "apns", Map.of("headers", Map.of("apns-collapse-id", id),
                        "payload", Map.of("aps", Map.of("sound", "default")))));
    }

    private synchronized String accessToken() {
        final Instant now = clock.instant();
        if (!now.isBefore(access.until())) {
            final MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("grant_type", GRANT);
            form.add("assertion", key.assertion(now));
            final Token answer = http.post().uri(key.tokenUri()).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form).retrieve().body(Token.class);
            access = new Access(answer.accessToken(), now.plusSeconds(answer.expiresIn()).minus(MARGIN));
        }
        return access.token();
    }

    private synchronized void forgetAccess() {
        access = new Access(null, Instant.EPOCH);
    }

    private record Access(String token, Instant until) {
    }

    private record Token(@JsonProperty("access_token") String accessToken,
                         @JsonProperty("expires_in") long expiresIn) {
    }
}
