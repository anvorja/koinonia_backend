package com.koinonia.assistant.persistence;

import com.koinonia.assistant.model.Request;
import com.koinonia.assistant.model.gateways.RequestRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcRequestRepository implements RequestRepository {
    private static final String ALL = "SELECT * FROM assistant.request ";
    private static final String ACCOUNT = "account";
    private static final String ID = "id";

    private final JdbcClient jdbc;

    JdbcRequestRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Request request) {
        jdbc.sql("""
                INSERT INTO assistant.request (id, account_id, text, status, created_at, version)
                VALUES (:id, :account, :text, :status, :at, :version)""")
                .param(ID, request.id()).param(ACCOUNT, request.accountId()).param("text", request.text())
                .param("status", request.status().name()).param("at", Rows.at(request.createdAt()))
                .param("version", request.version()).update();
    }

    @Override
    public Optional<Request> findForChange(UUID id) {
        return jdbc.sql(ALL + "WHERE id = :id FOR UPDATE").param(ID, id).query(JdbcRequestRepository::request)
                .optional();
    }

    @Override
    public void update(Request request) {
        jdbc.sql("""
                UPDATE assistant.request SET status = :status, answer = :answer, answered_by = :by,
                       answered_at = :at, version = :version WHERE id = :id""")
                .param(ID, request.id()).param("status", request.status().name()).param("answer", request.answer())
                .param("by", request.answeredBy()).param("at", Rows.at(request.answeredAt()))
                .param("version", request.version()).update();
    }

    @Override
    public List<Request> findAll(int limit) {
        return jdbc.sql(ALL + "ORDER BY status DESC, CASE status WHEN 'WAITING' THEN created_at END, "
                        + "answered_at DESC, id LIMIT :limit")
                .param("limit", limit).query(JdbcRequestRepository::request).list();
    }

    @Override
    public List<Request> findByAccount(UUID accountId) {
        return jdbc.sql(ALL + "WHERE account_id = :account ORDER BY created_at DESC, id").param(ACCOUNT, accountId)
                .query(JdbcRequestRepository::request).list();
    }

    @Override
    public int countWaiting(UUID accountId) {
        return jdbc.sql("SELECT count(*) FROM assistant.request WHERE account_id = :account AND status = 'WAITING'")
                .param(ACCOUNT, accountId).query(Integer.class).single();
    }

    @Override
    public boolean withdraw(UUID id, UUID accountId) {
        return jdbc.sql("DELETE FROM assistant.request WHERE id = :id AND account_id = :account "
                + "AND status = 'WAITING'").param(ID, id).param(ACCOUNT, accountId).update() == 1;
    }

    @Override
    public void deleteByAccount(UUID accountId) {
        jdbc.sql("DELETE FROM assistant.request WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public int deleteAnsweredBefore(Instant moment) {
        return jdbc.sql("DELETE FROM assistant.request WHERE answered_at < :moment")
                .param("moment", Rows.at(moment)).update();
    }

    private static Request request(ResultSet row, int number) throws SQLException {
        return new Request(Rows.id(row, ID), Rows.id(row, "account_id"), row.getString("text"),
                Request.Status.valueOf(row.getString("status")), row.getString("answer"),
                Rows.id(row, "answered_by"), Rows.instant(row, "created_at"), Rows.instant(row, "answered_at"),
                row.getInt("version"));
    }
}
