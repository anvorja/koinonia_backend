package com.koinonia.notices.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.DeviceRepository;
import com.koinonia.notices.model.gateways.PushQueue;
import com.koinonia.notices.model.gateways.PushSender;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeliverNoticesUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    private final UUID ana = UUID.randomUUID();
    private final Phones phones = new Phones();
    private final Queue queue = new Queue();
    private final Service service = new Service();
    private final DeliverNoticesUseCase deliver =
            new DeliverNoticesUseCase(queue, phones, service, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void reachesEveryPhoneAndForgetsTheOneThatIsGone() {
        phones.tokens.addAll(List.of("old", "new"));
        service.answers.put("old", PushSender.Outcome.GONE);
        queue.waiting.add(notice());
        deliver.deliver();
        assertThat(service.sent).containsExactly("old", "new");
        assertThat(phones.tokens).containsExactly("new");
        assertThat(queue.finished).hasSize(1);
    }

    @Test
    void stopsWhenTheServiceDoesNotAnswerAndLosesNothing() {
        phones.tokens.add("phone");
        service.answers.put("phone", PushSender.Outcome.UNAVAILABLE);
        queue.waiting.addAll(List.of(notice(), notice()));
        deliver.deliver();
        assertThat(service.sent).hasSize(1);
        assertThat(queue.waiting).hasSize(1);
        assertThat(queue.finished).isEmpty();
    }

    @Test
    void aRefusedOneDoesNotStopTheOthers() {
        phones.tokens.add("phone");
        service.answers.put("phone", PushSender.Outcome.REFUSED);
        queue.waiting.addAll(List.of(notice(), notice()));
        deliver.deliver();
        assertThat(service.sent).hasSize(2);
        assertThat(queue.finished).isEmpty();
    }

    @Test
    void whoHasNoPhoneIsNotTriedAgain() {
        queue.waiting.add(notice());
        deliver.deliver();
        assertThat(queue.finished).hasSize(1);
    }

    @Test
    void withoutAKeyNothingIsTaken() {
        service.enabled = false;
        queue.waiting.add(notice());
        deliver.deliver();
        assertThat(queue.waiting).hasSize(1);
    }

    private Notice notice() {
        return Notice.send(ana, NoticeKind.URGENT_REPORT, NOW);
    }

    private static final class Queue implements PushQueue {
        private final Deque<Notice> waiting = new ArrayDeque<>();
        private final List<UUID> finished = new ArrayList<>();

        @Override
        public Optional<Notice> take(Instant now, Instant since, int maxAttempts) {
            assertThat(since).isEqualTo(now.minus(DeliverNoticesUseCase.USEFUL));
            return Optional.ofNullable(waiting.poll());
        }

        @Override
        public void finish(UUID noticeId) {
            finished.add(noticeId);
        }
    }

    static final class Phones implements DeviceRepository {
        final List<String> tokens = new ArrayList<>();

        @Override
        public void register(String token, UUID accountId, Instant now, int max) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<String> findTokens(UUID accountId) {
            return List.copyOf(tokens);
        }

        @Override
        public void forget(String token) {
            tokens.remove(token);
        }

        @Override
        public void forget(String token, UUID accountId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void forgetAll(UUID accountId) {
            tokens.clear();
        }
    }

    private static final class Service implements PushSender {
        private final Map<String, Outcome> answers = new HashMap<>();
        private final List<String> sent = new ArrayList<>();
        private boolean enabled = true;

        @Override
        public boolean isEnabled() {
            return enabled;
        }

        @Override
        public Outcome send(String deviceToken, Notice notice) {
            sent.add(deviceToken);
            return answers.getOrDefault(deviceToken, Outcome.SENT);
        }
    }
}
