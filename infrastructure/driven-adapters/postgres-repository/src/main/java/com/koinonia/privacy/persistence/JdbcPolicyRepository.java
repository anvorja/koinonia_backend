package com.koinonia.privacy.persistence;

import com.koinonia.privacy.Purpose;
import com.koinonia.privacy.model.Policy;
import com.koinonia.privacy.model.gateways.PolicyRepository;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPolicyRepository implements PolicyRepository {
    private final JdbcClient jdbc;

    JdbcPolicyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Policy> findPublished() {
        return jdbc.sql("SELECT version, title, body, renews, published_at FROM privacy.policy "
                        + "WHERE published_at <= now() ORDER BY version")
                .query((row, index) -> new Policy(row.getInt("version"), row.getString("title"),
                        row.getString("body"), row.getObject("published_at", OffsetDateTime.class).toInstant(),
                        Arrays.stream((String[]) row.getArray("renews").getArray()).map(Purpose::valueOf)
                                .collect(Collectors.toSet())))
                .list();
    }
}
