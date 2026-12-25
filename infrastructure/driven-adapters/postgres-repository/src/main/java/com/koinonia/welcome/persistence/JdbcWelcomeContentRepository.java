package com.koinonia.welcome.persistence;

import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWelcomeContentRepository implements WelcomeContentRepository {
    private final JdbcClient jdbc;

    JdbcWelcomeContentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<WelcomeContent> findApproved() {
        return jdbc.sql("""
                        SELECT slug, title, summary, body
                        FROM welcome.content
                        WHERE status = 'APPROVED'
                        ORDER BY reading_order, slug
                        """)
                .query((row, index) -> new WelcomeContent(row.getString("slug"), row.getString("title"),
                        row.getString("summary"), row.getString("body")))
                .list();
    }
}
