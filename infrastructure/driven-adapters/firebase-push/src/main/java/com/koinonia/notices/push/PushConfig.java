package com.koinonia.notices.push;

import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.PushSender;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
class PushConfig {
    private static final Logger LOG = LoggerFactory.getLogger(PushConfig.class);
    private static final Duration CONNECT = Duration.ofSeconds(3);
    private static final Duration READ = Duration.ofSeconds(5);

    @Bean
    PushSender pushSender(@Value("${koinonia.notices.firebase-key:}") String key, Clock clock) {
        if (key.isBlank()) {
            LOG.warn("Without FIREBASE_KEY no notice reaches the phones: they are only seen inside the application");
            return new NoPush();
        }
        final JdkClientHttpRequestFactory requests =
                new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT).build());
        requests.setReadTimeout(READ);
        return new FirebasePush(RestClient.builder().requestFactory(requests), FirebaseKey.read(key), clock);
    }

    private static final class NoPush implements PushSender {
        @Override
        public boolean isEnabled() {
            return false;
        }

        @Override
        public Outcome send(String deviceToken, Notice notice) {
            return Outcome.UNAVAILABLE;
        }
    }
}
