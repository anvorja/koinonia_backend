package com.koinonia.backups.persistence;

import com.koinonia.backups.model.BackupEvent;
import com.koinonia.backups.model.BackupEvent.CopyFile;
import com.koinonia.backups.model.CopyRequest;
import com.koinonia.backups.model.DeviceKey;
import com.koinonia.backups.model.Origin;
import com.koinonia.backups.model.Permission;
import com.koinonia.backups.model.Purpose;
import com.koinonia.backups.model.gateways.BackupRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcBackupRepository implements BackupRepository {
    private static final String ACCOUNT = "account";
    private static final String PURPOSE = "purpose";
    private static final String UNTIL = "until";
    private static final String NOW = "now";
    private static final String DEVICE = "device";
    private static final String BROWSER = "browser";

    private final JdbcClient jdbc;

    JdbcBackupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<DeviceKey> findDevices(UUID accountId) {
        return jdbc.sql("SELECT * FROM backups.device WHERE account_id = :account ORDER BY created_at, id")
                .param(ACCOUNT, accountId)
                .query((row, index) -> new DeviceKey(row.getObject("id", UUID.class), accountId,
                        row.getString("name"), row.getBytes("handle"),
                        new DeviceKey.PublicKeyData(row.getBytes("public_key"), row.getInt("algorithm")),
                        row.getLong("uses"), instant(row, "created_at"),
                        instant(row, "usable_from"), instant(row, "last_used_at"))).list();
    }

    @Override
    public boolean addDevice(DeviceKey device) {
        return jdbc.sql("""
                INSERT INTO backups.device (id, account_id, name, handle, public_key, algorithm, uses, created_at,
                    usable_from)
                VALUES (:id, :account, :name, :handle, :key, :algorithm, :uses, :at, :from) ON CONFLICT DO NOTHING""")
                .param("id", device.id()).param(ACCOUNT, device.accountId()).param("name", device.name())
                .param("handle", device.handle()).param("key", device.key().encoded())
                .param("algorithm", device.key().algorithm()).param("uses", device.uses())
                .param("at", utc(device.createdAt())).param("from", utc(device.usableFrom())).update() == 1;
    }

    @Override
    public boolean used(DeviceKey device, long uses, Instant at) {
        return jdbc.sql("UPDATE backups.device SET uses = :uses, last_used_at = :at WHERE id = :id AND uses = :seen")
                .param("uses", uses).param("at", utc(at)).param("id", device.id()).param("seen", device.uses())
                .update() == 1;
    }

    @Override
    public boolean removeDevice(UUID accountId, UUID id) {
        return jdbc.sql("DELETE FROM backups.device WHERE id = :id AND account_id = :account")
                .param("id", id).param(ACCOUNT, accountId).update() == 1;
    }

    @Override
    public void ask(UUID accountId, Purpose purpose, byte[] challenge, Instant until) {
        jdbc.sql("""
                INSERT INTO backups.challenge (account_id, purpose, value, until)
                VALUES (:account, :purpose, :value, :until)
                ON CONFLICT (account_id, purpose) DO UPDATE SET value = excluded.value, until = excluded.until""")
                .param(ACCOUNT, accountId).param(PURPOSE, purpose.name()).param("value", challenge)
                .param(UNTIL, utc(until)).update();
    }

    @Override
    public Optional<byte[]> takeChallenge(UUID accountId, Purpose purpose, Instant now) {
        return jdbc.sql("""
                WITH taken AS (DELETE FROM backups.challenge WHERE account_id = :account AND purpose = :purpose
                    RETURNING value, until)
                SELECT value FROM taken WHERE until > :now""")
                .param(ACCOUNT, accountId).param(PURPOSE, purpose.name()).param(NOW, utc(now))
                .query((row, index) -> row.getBytes("value")).optional();
    }

    @Override
    public void permit(UUID accountId, Permission permission) {
        jdbc.sql("""
                INSERT INTO backups.permit (account_id, until, device, browser)
                VALUES (:account, :until, :device, :browser)
                ON CONFLICT (account_id) DO UPDATE SET until = excluded.until, device = excluded.device,
                    browser = excluded.browser""")
                .param(ACCOUNT, accountId).param(UNTIL, utc(permission.until()))
                .param(DEVICE, permission.device()).param(BROWSER, permission.window()).update();
    }

    @Override
    public Optional<Permission> findPermit(UUID accountId, Instant now) {
        return jdbc.sql("SELECT * FROM backups.permit WHERE account_id = :account AND until > :now")
                .param(ACCOUNT, accountId).param(NOW, utc(now)).query((row, index) -> permission(row)).optional();
    }

    @Override
    public Optional<Permission> takePermit(UUID accountId, String window, Instant now) {
        return jdbc.sql("""
                WITH taken AS (DELETE FROM backups.permit WHERE account_id = :account AND browser = :browser
                    RETURNING *)
                SELECT * FROM taken WHERE until > :now""")
                .param(ACCOUNT, accountId).param(BROWSER, window).param(NOW, utc(now))
                .query((row, index) -> permission(row)).optional();
    }

    @Override
    public void forbid(UUID accountId) {
        jdbc.sql("DELETE FROM backups.permit WHERE account_id = :account").param(ACCOUNT, accountId).update();
    }

    @Override
    public void ask(CopyRequest request) {
        jdbc.sql("DELETE FROM backups.request WHERE account_id = :account").param(ACCOUNT, request.accountId())
                .update();
        jdbc.sql("""
                INSERT INTO backups.request (id, account_id, number, browser, address, agent, asked_at, until)
                VALUES (:id, :account, :number, :browser, :address, :agent, :at, :until)""")
                .param("id", request.id()).param(ACCOUNT, request.accountId()).param("number", request.number())
                .param(BROWSER, request.window()).param("address", request.origin().address())
                .param("agent", request.origin().agent()).param("at", utc(request.askedAt()))
                .param(UNTIL, utc(request.until())).update();
    }

    @Override
    public Optional<CopyRequest> findRequest(UUID accountId, Instant now) {
        return jdbc.sql("SELECT * FROM backups.request WHERE account_id = :account AND until > :now")
                .param(ACCOUNT, accountId).param(NOW, utc(now))
                .query((row, index) -> new CopyRequest(row.getObject("id", UUID.class), accountId,
                        row.getString("number"), row.getString(BROWSER),
                        new Origin(row.getString("address"), row.getString("agent")), instant(row, "asked_at"),
                        instant(row, UNTIL), row.getInt("wrong"))).optional();
    }

    @Override
    public void wrongNumber(UUID id) {
        jdbc.sql("UPDATE backups.request SET wrong = wrong + 1 WHERE id = :id").param("id", id).update();
    }

    @Override
    public boolean endRequest(UUID id) {
        return jdbc.sql("DELETE FROM backups.request WHERE id = :id").param("id", id).update() == 1;
    }

    @Override
    public boolean hadDevices(UUID accountId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM backups.event WHERE made_by = :account AND kind = 'DEVICE_ADDED')""")
                .param(ACCOUNT, accountId).query(Boolean.class).single();
    }

    @Override
    public int countRefused(UUID accountId, Instant since) {
        return jdbc.sql("""
                SELECT count(*) FROM backups.event
                WHERE made_by = :account AND kind = 'REFUSED' AND made_at > :since""")
                .param(ACCOUNT, accountId).param("since", utc(since)).query(Integer.class).single();
    }

    @Override
    public void write(BackupEvent event) {
        final CopyFile file = event.file();
        jdbc.sql("""
                INSERT INTO backups.event (id, copy_id, kind, made_by, made_at, address, agent, device, file_name,
                    size, digest)
                VALUES (:id, :copy, :kind, :account, :at, :address, :agent, :device, :name, :size, :digest)""")
                .param("id", event.id()).param("copy", event.copyId(), Types.OTHER)
                .param("kind", event.kind().name()).param(ACCOUNT, event.madeBy()).param("at", utc(event.at()))
                .param("address", event.origin().address()).param("agent", event.origin().agent())
                .param(DEVICE, event.device(), Types.VARCHAR)
                .param("name", file == null ? null : file.name(), Types.VARCHAR)
                .param("size", file == null ? null : file.size(), Types.BIGINT)
                .param("digest", file == null ? null : file.digest(), Types.VARCHAR).update();
    }

    @Override
    public Optional<Instant> lastDelivery() {
        return jdbc.sql("""
                SELECT made_at FROM backups.event WHERE kind = 'COPY_DELIVERED' ORDER BY made_at DESC LIMIT 1""")
                .query((row, index) -> instant(row, "made_at")).optional();
    }

    @Override
    public List<BackupEvent> findLast(int most) {
        return jdbc.sql("SELECT * FROM backups.event ORDER BY made_at DESC, id LIMIT :most").param("most", most)
                .query((row, index) -> new BackupEvent(row.getObject("id", UUID.class),
                        row.getObject("copy_id", UUID.class), BackupEvent.Kind.valueOf(row.getString("kind")),
                        row.getObject("made_by", UUID.class), instant(row, "made_at"),
                        new Origin(row.getString("address"), row.getString("agent")), row.getString(DEVICE),
                        row.getString("digest") == null ? null : new CopyFile(row.getString("file_name"),
                                row.getLong("size"), row.getString("digest")))).list();
    }

    private static Permission permission(ResultSet row) throws SQLException {
        return new Permission(instant(row, UNTIL), row.getString(DEVICE), row.getString(BROWSER));
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        final Timestamp value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
