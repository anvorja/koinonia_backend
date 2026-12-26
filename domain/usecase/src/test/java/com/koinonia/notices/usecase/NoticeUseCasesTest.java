package com.koinonia.notices.usecase;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.NoticeRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NoticeUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    private final Stored stored = new Stored();
    private final SendNoticesUseCase send = new SendNoticesUseCase(stored, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void eachPersonIsToldOnce() {
        final UUID ana = UUID.randomUUID();
        final UUID luis = UUID.randomUUID();
        send.send(NoticeKind.URGENT_REPORT, List.of(ana, luis, ana));
        assertThat(stored.all).extracting(Notice::accountId).containsExactly(ana, luis);
        assertThat(stored.all).allSatisfy(each -> {
            assertThat(each.createdAt()).isEqualTo(NOW);
            assertThat(each.isRead()).isFalse();
        });
    }

    @Test
    void theOldOnesAreForgotten() {
        assertThat(send.forgetOld()).isEqualTo(3);
        assertThat(stored.limit).isEqualTo(NOW.minus(Duration.ofDays(90)));
    }

    private static final class Stored implements NoticeRepository {
        private final List<Notice> all = new ArrayList<>();
        private Instant limit;

        @Override
        public void add(List<Notice> notices) {
            all.addAll(notices);
        }

        @Override
        public List<Notice> findByAccount(UUID accountId, int limit) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int countUnread(UUID accountId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void markRead(UUID accountId, Instant until, Instant now) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int deleteBefore(Instant when) {
            limit = when;
            return 3;
        }
    }
}
