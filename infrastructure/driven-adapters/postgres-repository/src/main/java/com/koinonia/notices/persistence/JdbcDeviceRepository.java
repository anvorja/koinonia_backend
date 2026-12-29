package com.koinonia.notices.persistence;

import com.koinonia.notices.model.gateways.DeviceRepository;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcDeviceRepository implements DeviceRepository {
    private static final String TOKEN = "token";
    private static final String ACCOUNT = "account";

    private final JdbcClient jdbc;

    JdbcDeviceRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void register(String token, UUID accountId, Instant now, int max) {
        jdbc.sql("""
                        INSERT INTO notices.device (token, account_id, registered_at) VALUES (:token, :account, :now)
                        ON CONFLICT (token) DO UPDATE SET account_id = :account, registered_at = :now
                        """)
                .param(TOKEN, token).param(ACCOUNT, accountId).param("now", now.atOffset(ZoneOffset.UTC)).update();
        jdbc.sql("""
                        DELETE FROM notices.device WHERE token IN (
                            SELECT token FROM notices.device WHERE account_id = :account
                            ORDER BY registered_at DESC, token OFFSET :max)
                        """)
                .param(ACCOUNT, accountId).param("max", max).update();
    }

    @Override
    public List<String> findTokens(UUID accountId) {
        return jdbc.sql("SELECT token FROM notices.device WHERE account_id = :account ORDER BY registered_at DESC")
                .param(ACCOUNT, accountId).query(String.class).list();
    }

    @Override
    public void forget(String token) {
        jdbc.sql("DELETE FROM notices.device WHERE token = :token").param(TOKEN, token).update();
    }

    @Override
    public void forget(String token, UUID accountId) {
        jdbc.sql("DELETE FROM notices.device WHERE token = :token AND account_id = :account")
                .param(TOKEN, token).param(ACCOUNT, accountId).update();
    }

    @Override
    public void forgetAll(UUID accountId) {
        jdbc.sql("DELETE FROM notices.device WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }
}
