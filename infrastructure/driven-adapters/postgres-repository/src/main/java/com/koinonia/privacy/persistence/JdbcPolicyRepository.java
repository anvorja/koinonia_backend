package com.koinonia.privacy.persistence;

import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.gateways.PolicyRepository;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPolicyRepository implements PolicyRepository {
    private final JdbcClient jdbc;
    private final Duration kept;
    private volatile Read last;

    /**
     * @param kept a policy never changes once published, and every permission of every person looks at all of them. A
     *             new one is seen this much later, at most.
     */
    JdbcPolicyRepository(JdbcClient jdbc, @Value("${koinonia.privacy.policies-kept}") Duration kept) {
        this.jdbc = jdbc;
        this.kept = kept;
    }

    @Override
    public List<Policy> findPublished() {
        final Read before = last;
        if (before != null && System.nanoTime() - before.at < kept.toNanos()) {
            return before.policies;
        }
        final Read now = new Read(read(), System.nanoTime());
        last = now;
        return now.policies;
    }

    private record Read(List<Policy> policies, long at) {
    }

    private List<Policy> read() {
        return jdbc.sql("SELECT version, title, body, renews, published_at FROM privacy.policy "
                        + "WHERE published_at <= now() ORDER BY version")
                .query((row, index) -> new Policy(row.getInt("version"), row.getString("title"),
                        row.getString("body"), row.getObject("published_at", OffsetDateTime.class).toInstant(),
                        Arrays.stream((String[]) row.getArray("renews").getArray()).map(Purpose::valueOf)
                                .collect(Collectors.toSet())))
                .list();
    }
}
