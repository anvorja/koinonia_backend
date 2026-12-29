package com.koinonia.notices.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.koinonia.access.Identity;
import com.koinonia.access.People;
import com.koinonia.notices.NoticeKind;
import com.koinonia.notices.NoticeTopic;
import com.koinonia.notices.model.Notice;
import com.koinonia.notices.model.gateways.NoticeRepository;
import com.koinonia.notices.model.gateways.SilencedTopicRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class NoticeUseCasesTest {
    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    private final Stored stored = new Stored();
    private final Silenced silenced = new Silenced();
    private final SendNoticesUseCase send = new SendNoticesUseCase(stored, silenced,
            Clock.fixed(NOW, ZoneOffset.UTC));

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
    void whatSomeoneSilencedStaysInTheListAndOffTheirPhone() {
        final UUID ana = UUID.randomUUID();
        final UUID luis = UUID.randomUUID();
        final People people = mock(People.class);
        when(people.caller("ana")).thenReturn(new Identity(ana, "Ana", "A1"));
        final ChooseNoticesUseCase choose = new ChooseNoticesUseCase(people, silenced);
        assertThat(choose.choices("ana")).hasSize(NoticeTopic.values().length)
                .allMatch(ChooseNoticesUseCase.Choice::on);
        choose.choose("ana", NoticeTopic.PRAYER, false);
        assertThat(choose.choices("ana")).filteredOn(each -> !each.on())
                .extracting(ChooseNoticesUseCase.Choice::topic).containsExactly(NoticeTopic.PRAYER);
        send.send(NoticeKind.PRAYER_ANSWERED, List.of(ana, luis));
        assertThat(stored.all).hasSize(2);
        assertThat(stored.quiet).containsExactly(ana);

        stored.quiet.clear();
        send.send(NoticeKind.FAMILY_ASKED, List.of(ana));
        choose.choose("ana", NoticeTopic.PRAYER, true);
        send.send(NoticeKind.PRAYER_ANSWERED, List.of(ana));
        assertThat(stored.quiet).isEmpty();
    }

    @Test
    void theOldOnesAreForgotten() {
        assertThat(send.forgetOld()).isEqualTo(3);
        assertThat(stored.limit).isEqualTo(NOW.minus(Duration.ofDays(90)));
    }

    @Test
    void nothingIsLeftOfAnErasedAccount() {
        final UUID gone = UUID.randomUUID();
        final DeliverNoticesUseCaseTest.Phones phones = new DeliverNoticesUseCaseTest.Phones();
        final Silenced silenced = new Silenced();
        phones.tokens.add("phone");
        silenced.silence(gone, NoticeTopic.values()[0]);
        stored.add(List.of(Notice.send(gone, NoticeKind.values()[0], NOW)), Set.of());
        new EraseNoticesUseCase(stored, phones, silenced).eraseAccount(gone);
        assertThat(phones.tokens).isEmpty();
        assertThat(silenced.findByAccount(gone)).isEmpty();
        assertThat(stored.all).noneMatch(each -> each.accountId().equals(gone));
    }

    private static final class Stored implements NoticeRepository {
        private final List<Notice> all = new ArrayList<>();
        private final Set<UUID> quiet = new HashSet<>();
        private Instant limit;

        @Override
        public void add(List<Notice> notices, Set<UUID> silenced) {
            all.addAll(notices);
            quiet.addAll(silenced);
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

        @Override
        public void deleteAll(UUID accountId) {
            all.removeIf(each -> each.accountId().equals(accountId));
        }
    }

    private static final class Silenced implements SilencedTopicRepository {
        private final Map<UUID, Set<NoticeTopic>> kept = new HashMap<>();

        @Override
        public Set<NoticeTopic> findByAccount(UUID accountId) {
            return kept.getOrDefault(accountId, Set.of());
        }

        @Override
        public Set<UUID> whoSilenced(NoticeTopic topic, Collection<UUID> accountIds) {
            return accountIds.stream().filter(each -> findByAccount(each).contains(topic))
                    .collect(Collectors.toSet());
        }

        @Override
        public void silence(UUID accountId, NoticeTopic topic) {
            kept.computeIfAbsent(accountId, each -> new HashSet<>()).add(topic);
        }

        @Override
        public void allow(UUID accountId, NoticeTopic topic) {
            kept.getOrDefault(accountId, new HashSet<>()).remove(topic);
        }

        @Override
        public void deleteAll(UUID accountId) {
            kept.remove(accountId);
        }
    }
}
