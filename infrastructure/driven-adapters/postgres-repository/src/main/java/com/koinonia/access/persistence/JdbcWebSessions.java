package com.koinonia.access.persistence;

import com.koinonia.access.model.gateways.WebSessions;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWebSessions implements WebSessions {
    private final JdbcClient jdbc;

    JdbcWebSessions(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void closeAll(String subject) {
        jdbc.sql("DELETE FROM access.web_session WHERE principal_name = :subject").param("subject", subject).update();
    }
}
