package com.koinonia.learning.persistence;

import com.koinonia.learning.model.LearningEvent;
import com.koinonia.learning.model.gateways.LearningLog;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcLearningLog implements LearningLog {
    private final JdbcClient jdbc;

    JdbcLearningLog(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(LearningEvent event) {
        jdbc.sql("INSERT INTO learning.learning_event (subject_id, kind, done_by, done_at) "
                        + "VALUES (:subject, :kind, :by::uuid, :at)")
                .param("subject", event.subject()).param("kind", event.kind().name()).param("by", event.by())
                .param("at", Rows.at(event.at())).update();
    }
}
