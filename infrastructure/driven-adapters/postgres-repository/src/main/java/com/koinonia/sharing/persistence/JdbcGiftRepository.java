package com.koinonia.sharing.persistence;

import com.koinonia.sharing.model.Gift;
import com.koinonia.sharing.model.Need;
import com.koinonia.sharing.model.gateways.GiftRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcGiftRepository implements GiftRepository {
    private static final String GIFT = "SELECT id, giver_id, title, details, expires_on, prescription, checked_by, "
            + "status, at_church, reason, created_at, changed_at, version FROM sharing.gift ";
    private static final String NEED = "SELECT id, account_id, gift_id, delivery_id, what, medicine, status, reason, "
            + "created_at, changed_at, version FROM sharing.need ";
    private static final String BY_ID = "WHERE id = :id";
    private static final String LOCKED = " FOR UPDATE";
    private static final String ID = "id";
    private static final String STATUS = "status";
    private static final String REASON = "reason";
    private static final String VERSION = "version";
    private static final String CHANGED = "changed";

    private final JdbcClient jdbc;

    JdbcGiftRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Gift> findForChange(UUID id) {
        return jdbc.sql(GIFT + BY_ID + LOCKED).param(ID, id).query(JdbcGiftRepository::readGift).optional();
    }

    @Override
    public Optional<Gift> find(UUID id) {
        return jdbc.sql(GIFT + BY_ID).param(ID, id).query(JdbcGiftRepository::readGift).optional();
    }

    @Override
    public List<Gift> findByGiver(UUID accountId) {
        return jdbc.sql(GIFT + "WHERE giver_id = :id ORDER BY created_at DESC, id").param(ID, accountId)
                .query(JdbcGiftRepository::readGift).list();
    }

    @Override
    public List<Gift> findOpen() {
        return jdbc.sql(GIFT + "WHERE status IN ('WAITING', 'AVAILABLE', 'ASSIGNED') ORDER BY created_at, id")
                .query(JdbcGiftRepository::readGift).list();
    }

    @Override
    public void add(Gift gift) {
        with(jdbc.sql("""
                INSERT INTO sharing.gift (id, giver_id, title, details, expires_on, prescription, checked_by, status,
                                          at_church, reason, created_at, changed_at, version)
                VALUES (:id, :giver, :title, :details, :expires, :prescription, :checker, :status, :here, :reason,
                        :created, :changed, :version)"""), gift)
                .param("giver", gift.giverId()).param("title", gift.title())
                .param("details", gift.details(), Types.VARCHAR)
                .param("expires", gift.isMedicine() ? gift.medicine().expiresOn() : null, Types.DATE)
                .param("created", at(gift.createdAt())).update();
    }

    @Override
    public boolean update(Gift gift) {
        return with(jdbc.sql("""
                UPDATE sharing.gift SET prescription = :prescription, checked_by = :checker, status = :status,
                    at_church = :here, reason = :reason, changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1"""), gift).update() == 1;
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM sharing.gift " + BY_ID).param(ID, id).update();
    }

    @Override
    public Optional<Need> findNeed(UUID id) {
        return jdbc.sql(NEED + BY_ID).param(ID, id).query(JdbcGiftRepository::readNeed).optional();
    }

    @Override
    public Optional<Need> findNeedForChange(UUID id) {
        return jdbc.sql(NEED + BY_ID + LOCKED).param(ID, id).query(JdbcGiftRepository::readNeed).optional();
    }

    @Override
    public Optional<Need> findReceiverForChange(UUID giftId) {
        return jdbc.sql(NEED + "WHERE gift_id = :id AND status IN ('ASSIGNED', 'HANDED', 'CONFIRMED')" + LOCKED)
                .param(ID, giftId).query(JdbcGiftRepository::readNeed).optional();
    }

    @Override
    public List<Need> findNeedsOf(UUID accountId) {
        return jdbc.sql(NEED + "WHERE account_id = :id ORDER BY created_at DESC, id").param(ID, accountId)
                .query(JdbcGiftRepository::readNeed).list();
    }

    @Override
    public List<Need> findOpenNeeds() {
        return jdbc.sql(NEED + "WHERE status IN ('WAITING', 'ASSIGNED', 'HANDED') ORDER BY created_at, id")
                .query(JdbcGiftRepository::readNeed).list();
    }

    @Override
    public void addNeed(Need need) {
        with(jdbc.sql("""
                INSERT INTO sharing.need (id, account_id, gift_id, delivery_id, what, medicine, status, reason,
                                          created_at, changed_at, version)
                VALUES (:id, :account, :gift, :delivery, :what, :medicine, :status, :reason, :created, :changed,
                        :version)"""),
                need).param("account", need.accountId()).param("what", need.what())
                .param("medicine", need.medicine()).param("created", at(need.createdAt())).update();
    }

    @Override
    public boolean updateNeed(Need need) {
        return with(jdbc.sql("""
                UPDATE sharing.need SET gift_id = :gift, delivery_id = :delivery, status = :status, reason = :reason,
                    changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1"""), need).update() == 1;
    }

    @Override
    public void deleteNeed(UUID id) {
        jdbc.sql("DELETE FROM sharing.need " + BY_ID).param(ID, id).update();
    }

    @Override
    public int deleteBefore(Instant ended, Instant forgotten) {
        // A gift and who was going to receive it are forgotten together.
        final int needs = jdbc.sql("""
                DELETE FROM sharing.need n
                WHERE n.status IN ('HANDED', 'CONFIRMED', 'DECLINED') AND n.changed_at < :ended
                   OR n.status = 'WAITING' AND n.changed_at < :forgotten
                   OR n.status = 'ASSIGNED' AND n.delivery_id IS NULL AND n.changed_at < :forgotten AND NOT EXISTS (
                          SELECT FROM sharing.gift g WHERE g.id = n.gift_id AND g.changed_at >= :forgotten)""")
                .param("ended", at(ended)).param("forgotten", at(forgotten)).update();
        return needs + jdbc.sql("""
                DELETE FROM sharing.gift g
                WHERE g.status IN ('RETURNED', 'HANDED') AND g.changed_at < :ended
                   OR g.status IN ('WAITING', 'AVAILABLE') AND g.changed_at < :forgotten
                   OR g.status = 'ASSIGNED' AND g.changed_at < :forgotten AND NOT EXISTS (
                          SELECT FROM sharing.need n WHERE n.gift_id = g.id AND n.status = 'ASSIGNED')""")
                .param("ended", at(ended)).param("forgotten", at(forgotten)).update();
    }

    private static StatementSpec with(StatementSpec sql, Gift gift) {
        return sql.param(ID, gift.id())
                .param("prescription", gift.isMedicine() && gift.medicine().prescription())
                .param("checker", gift.isMedicine() ? gift.medicine().checkedBy() : null, Types.OTHER)
                .param(STATUS, gift.status().name()).param("here", gift.atChurch())
                .param(REASON, gift.reason(), Types.VARCHAR).param(CHANGED, at(gift.changedAt()))
                .param(VERSION, gift.version());
    }

    private static StatementSpec with(StatementSpec sql, Need need) {
        return sql.param(ID, need.id()).param("gift", need.giftId(), Types.OTHER)
                .param("delivery", need.deliveryId(), Types.OTHER)
                .param(STATUS, need.status().name()).param(REASON, need.reason(), Types.VARCHAR)
                .param(CHANGED, at(need.changedAt())).param(VERSION, need.version());
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static Gift readGift(ResultSet row, int index) throws SQLException {
        final LocalDate expires = row.getObject("expires_on", LocalDate.class);
        return new Gift(row.getObject(ID, UUID.class), row.getObject("giver_id", UUID.class),
                row.getString("title"), row.getString("details"),
                expires == null ? null : new Gift.Medicine(expires, row.getBoolean("prescription"),
                        row.getObject("checked_by", UUID.class)),
                Gift.Status.valueOf(row.getString(STATUS)), row.getBoolean("at_church"), row.getString(REASON),
                instant(row, "created_at"), instant(row, "changed_at"), row.getInt(VERSION));
    }

    private static Need readNeed(ResultSet row, int index) throws SQLException {
        return new Need(row.getObject(ID, UUID.class), row.getObject("account_id", UUID.class),
                row.getObject("gift_id", UUID.class), row.getObject("delivery_id", UUID.class),
                row.getString("what"), row.getBoolean("medicine"), Need.Status.valueOf(row.getString(STATUS)),
                row.getString(REASON), instant(row, "created_at"), instant(row, "changed_at"), row.getInt(VERSION));
    }
}
