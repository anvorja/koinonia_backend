package com.koinonia.notices.model;

import static org.assertj.core.api.Assertions.assertThat;

import com.koinonia.notices.NoticeKind;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NoticeTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    @Test
    void isUnreadUntilThePersonOpensTheList() {
        final UUID account = UUID.randomUUID();
        final Notice sent = Notice.send(account, NoticeKind.FAMILY_ASKED, NOW);
        assertThat(sent.accountId()).isEqualTo(account);
        assertThat(sent.isRead()).isFalse();
        assertThat(new Notice(sent.id(), account, sent.kind(), NOW, NOW).isRead()).isTrue();
    }

    @Test
    void theWordsFitInANoticeOfThePhone() {
        assertThat(NoticeKind.values()).allSatisfy(kind -> {
            assertThat(kind.title()).isNotBlank().hasSizeLessThanOrEqualTo(40);
            assertThat(kind.text()).endsWith(".").hasSizeLessThanOrEqualTo(120);
        });
    }
}
