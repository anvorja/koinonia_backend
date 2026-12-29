package com.koinonia.market.persistence;

import com.koinonia.market.model.Application;
import com.koinonia.market.model.gateways.ApplicationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcApplicationRepository implements ApplicationRepository {
    private static final String ALL = "SELECT * FROM market.application ";
    private static final String BY_ACCOUNT = "WHERE account_id = :account";
    private static final String BY_ID = "WHERE id = :id";
    private static final String ACCOUNT = "account";
    private static final String ID = "id";
    private static final String STATUS = "status";
    private static final String PHONE = "phone";

    private final JdbcClient jdbc;

    JdbcApplicationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean add(Application application) {
        return jdbc.sql("""
                INSERT INTO market.application (id, ad_id, account_id, message, phone, status, created_at)
                VALUES (:id, :ad, :account, :message, :phone, :status, :at)
                ON CONFLICT (ad_id, account_id) DO NOTHING""")
                .param(ID, application.id()).param("ad", application.adId()).param(ACCOUNT, application.accountId())
                .param("message", application.message()).param(PHONE, application.phone())
                .param(STATUS, application.status().name()).param("at", Rows.at(application.createdAt()))
                .update() == 1;
    }

    @Override
    public void update(Application application) {
        jdbc.sql("UPDATE market.application SET status = :status, phone = :phone, reply = :reply " + BY_ID)
                .param(ID, application.id()).param(STATUS, application.status().name())
                .param(PHONE, application.phone()).param("reply", application.reply()).update();
    }

    @Override
    public Optional<Application> find(UUID id) {
        return jdbc.sql(ALL + BY_ID).param(ID, id).query(JdbcApplicationRepository::application).optional();
    }

    @Override
    public List<Application> findByAd(UUID adId) {
        return jdbc.sql(ALL + "WHERE ad_id = :ad ORDER BY created_at, id").param("ad", adId)
                .query(JdbcApplicationRepository::application).list();
    }

    @Override
    public List<Application> findByAccount(UUID accountId) {
        return jdbc.sql(ALL + BY_ACCOUNT + " ORDER BY created_at DESC, id").param(ACCOUNT, accountId)
                .query(JdbcApplicationRepository::application).list();
    }

    @Override
    public Map<UUID, Integer> count(Collection<UUID> ads) {
        if (ads.isEmpty()) {
            return Map.of();
        }
        return jdbc.sql("SELECT ad_id, count(*) AS total FROM market.application WHERE ad_id IN (:ads) GROUP BY ad_id")
                .param("ads", ads).query((row, number) -> Map.entry(Rows.id(row, "ad_id"), row.getInt("total")))
                .list().stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM market.application " + BY_ID).param(ID, id).update();
    }

    @Override
    public void deleteByAccount(UUID accountId) {
        jdbc.sql("DELETE FROM market.application " + BY_ACCOUNT).param(ACCOUNT, accountId).update();
    }

    private static Application application(ResultSet row, int number) throws SQLException {
        return new Application(Rows.id(row, ID), Rows.id(row, "ad_id"), Rows.id(row, "account_id"),
                row.getString("message"), row.getBoolean(PHONE), Application.Status.valueOf(row.getString(STATUS)),
                row.getString("reply"), Rows.instant(row, "created_at"));
    }
}
