package com.koinonia.notices;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** For the tests of the modules that send notices. */
public class SentNotices implements Notices {
    private final List<Sent> sent = new ArrayList<>();

    @Override
    public void send(NoticeKind kind, Collection<UUID> accountIds) {
        accountIds.forEach(account -> sent.add(new Sent(kind, account)));
    }

    public List<Sent> all() {
        return List.copyOf(sent);
    }

    public record Sent(NoticeKind kind, UUID accountId) {
    }
}
