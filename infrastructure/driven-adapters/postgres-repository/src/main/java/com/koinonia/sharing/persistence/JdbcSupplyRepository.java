package com.koinonia.sharing.persistence;

import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Delivery;
import com.koinonia.sharing.model.Lot;
import com.koinonia.sharing.model.Measure;
import com.koinonia.sharing.model.Movement;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.SupplyOffer;
import com.koinonia.sharing.model.Wanted;
import com.koinonia.sharing.model.gateways.SupplyRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSupplyRepository implements SupplyRepository {
    private static final String OFFER = "SELECT id, giver_id, category, name, size, measure, quantity, status, lot_id, "
            + "reason, created_at, changed_at, version FROM sharing.supply_offer ";
    private static final String LOT = "SELECT id, category, name, size, measure, quantity, expires_on, prescription, "
            + "checked_by, warned, created_at, changed_at, version FROM sharing.lot ";
    private static final String DELIVERY = """
            SELECT d.id, coalesce(d.number, 0) AS number, d.kind, d.destination, d.recipient, d.role, d.done, d.done_by,
                   d.created_at, l.lot_id, l.category, l.name, l.size, l.measure, l.quantity, l.expires_on,
                   l.prescription
            FROM sharing.delivery d JOIN sharing.delivery_line l ON l.delivery_id = d.id
            """;
    private static final String BY_ID = "WHERE id = :id";
    private static final String LOCKED = " FOR UPDATE";
    private static final String ID = "id";
    private static final String STATUS = "status";
    private static final String REASON = "reason";
    private static final String QUANTITY = "quantity";
    private static final String CREATED = "created";
    private static final String CHANGED = "changed";
    private static final String VERSION = "version";
    private static final String KIND = "kind";
    private static final String CATEGORY = "category";
    private static final String CREATED_AT = "created_at";
    private static final String CHANGED_AT = "changed_at";
    private static final String LOT_ID = "lot_id";
    private static final String EXPIRES_ON = "expires_on";
    private static final String PRESCRIPTION = "prescription";

    private final JdbcClient jdbc;

    JdbcSupplyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Wanted> findWanted() {
        return jdbc.sql("SELECT category, level, note, changed_at FROM sharing.wanted ORDER BY category")
                .query((row, index) -> new Wanted(Category.valueOf(row.getString(CATEGORY)),
                        Wanted.Level.valueOf(row.getString("level")), row.getString("note"),
                        instant(row, CHANGED_AT))).list();
    }

    @Override
    public void saveWanted(Wanted wanted) {
        jdbc.sql("""
                INSERT INTO sharing.wanted (category, level, note, changed_at)
                VALUES (:category, :level, :note, :changed)
                ON CONFLICT (category) DO UPDATE SET level = excluded.level, note = excluded.note,
                    changed_at = excluded.changed_at""").param(CATEGORY, wanted.category().name())
                .param("level", wanted.level().name()).param("note", wanted.note(), Types.VARCHAR)
                .param(CHANGED, at(wanted.changedAt())).update();
    }

    @Override
    public List<SupplyOffer> findExpectedOffers() {
        return jdbc.sql(OFFER + "WHERE status = 'EXPECTED' ORDER BY created_at, id")
                .query(JdbcSupplyRepository::readOffer).list();
    }

    @Override
    public List<SupplyOffer> findOffersOf(UUID accountId) {
        return jdbc.sql(OFFER + "WHERE giver_id = :id ORDER BY created_at DESC, id").param(ID, accountId)
                .query(JdbcSupplyRepository::readOffer).list();
    }

    @Override
    public Optional<SupplyOffer> findOfferForChange(UUID id) {
        return jdbc.sql(OFFER + BY_ID + LOCKED).param(ID, id).query(JdbcSupplyRepository::readOffer).optional();
    }

    @Override
    public boolean isFrom(UUID lotId, UUID accountId) {
        return jdbc.sql("SELECT EXISTS (SELECT FROM sharing.supply_offer WHERE lot_id = :lot AND giver_id = :id)")
                .param("lot", lotId).param(ID, accountId).query(Boolean.class).single();
    }

    @Override
    public void addOffer(SupplyOffer offer) {
        with(with(jdbc.sql("""
                INSERT INTO sharing.supply_offer (id, giver_id, category, name, size, measure, quantity, status, lot_id,
                                                  reason, created_at, changed_at, version)
                VALUES (:id, :giver, :category, :name, :size, :measure, :quantity, :status, :lot, :reason, :created,
                        :changed, :version)"""), offer), offer.supply()).param("giver", offer.giverId())
                .param(QUANTITY, offer.quantity()).param(CREATED, at(offer.createdAt())).update();
    }

    @Override
    public boolean updateOffer(SupplyOffer offer) {
        return with(jdbc.sql("""
                UPDATE sharing.supply_offer SET status = :status, lot_id = :lot, reason = :reason,
                    changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1"""), offer).update() == 1;
    }

    @Override
    public void deleteOffer(UUID id) {
        jdbc.sql("DELETE FROM sharing.supply_offer " + BY_ID).param(ID, id).update();
    }

    @Override
    public List<Lot> findLots() {
        return jdbc.sql(LOT + "WHERE quantity > 0 ORDER BY expires_on NULLS LAST, lower(name), id")
                .query(JdbcSupplyRepository::readLot).list();
    }

    @Override
    public Optional<Lot> findLotForChange(UUID id) {
        return jdbc.sql(LOT + BY_ID + LOCKED).param(ID, id).query(JdbcSupplyRepository::readLot).optional();
    }

    @Override
    public void addLot(Lot lot) {
        with(with(jdbc.sql("""
                INSERT INTO sharing.lot (id, category, name, size, measure, quantity, expires_on, prescription,
                                         checked_by, warned, created_at, changed_at, version)
                VALUES (:id, :category, :name, :size, :measure, :quantity, :expires, :prescription, :checker, :warned,
                        :created, :changed, :version)"""), lot), lot.supply())
                .param("expires", lot.expiresOn(), Types.DATE).param(CREATED, at(lot.createdAt())).update();
    }

    @Override
    public boolean updateLot(Lot lot) {
        return with(jdbc.sql("""
                UPDATE sharing.lot SET quantity = :quantity, prescription = :prescription, checked_by = :checker,
                    warned = :warned, changed_at = :changed, version = :version
                WHERE id = :id AND version = :version - 1"""), lot).update() == 1;
    }

    @Override
    public List<Movement> findMovements(UUID lotId) {
        return jdbc.sql("SELECT lot_id, kind, change, reason, done_by, done_at FROM sharing.movement "
                + "WHERE lot_id = :id ORDER BY id DESC").param(ID, lotId)
                .query((row, index) -> new Movement(row.getObject(LOT_ID, UUID.class),
                        Movement.Kind.valueOf(row.getString(KIND)), row.getInt("change"), row.getString(REASON),
                        row.getObject("done_by", UUID.class), instant(row, "done_at"))).list();
    }

    @Override
    public void addMovement(Movement movement) {
        jdbc.sql("""
                INSERT INTO sharing.movement (lot_id, kind, change, reason, done_by, done_at)
                VALUES (:lot, :kind, :change, :reason, :by, :at)""").param("lot", movement.lotId())
                .param(KIND, movement.kind().name()).param("change", movement.change())
                .param(REASON, movement.reason(), Types.VARCHAR).param("by", movement.by(), Types.OTHER)
                .param("at", at(movement.when())).update();
    }

    @Override
    public void addDelivery(Delivery delivery) {
        jdbc.sql("""
                INSERT INTO sharing.delivery (id, number, kind, destination, recipient, role, done, done_by, created_at)
                VALUES (:id, CASE WHEN :kind = 'INSTITUTION' THEN nextval('sharing.delivery_number') END, :kind,
                        :destination, :recipient, :role, :done, :by, :created)""").param(ID, delivery.id())
                .param(KIND, delivery.kind().name(), Types.VARCHAR)
                .param("destination", delivery.destination(), Types.VARCHAR)
                .param("recipient", delivery.recipient(), Types.VARCHAR).param("role", delivery.role(), Types.VARCHAR)
                .param("done", delivery.done()).param("by", delivery.by()).param(CREATED, at(delivery.createdAt()))
                .update();
        delivery.lines().forEach(line -> with(jdbc.sql("""
                INSERT INTO sharing.delivery_line (delivery_id, lot_id, category, name, size, measure, quantity,
                                                   expires_on, prescription)
                VALUES (:id, :lot, :category, :name, :size, :measure, :quantity, :expires, :prescription)"""),
                line.supply()).param(ID, delivery.id()).param("lot", line.lotId()).param(QUANTITY, line.quantity())
                .param("expires", line.expiresOn(), Types.DATE).param(PRESCRIPTION, line.prescription()).update());
    }

    @Override
    public Optional<Delivery> findDelivery(UUID id) {
        return gather(jdbc.sql(DELIVERY + "WHERE d.id = :id ORDER BY l.category, l.name, l.lot_id").param(ID, id))
                .stream().findFirst();
    }

    @Override
    public List<Delivery> findDeliveries(int most) {
        return gather(jdbc.sql(DELIVERY + """
                WHERE d.id IN (SELECT id FROM sharing.delivery WHERE kind <> 'PERSON'
                               ORDER BY created_at DESC, id LIMIT :most)
                ORDER BY d.created_at DESC, d.id, l.category, l.name, l.lot_id""").param("most", most));
    }

    @Override
    public void finishDelivery(UUID id) {
        jdbc.sql("UPDATE sharing.delivery SET done = true " + BY_ID).param(ID, id).update();
    }

    @Override
    public void deleteDelivery(UUID id) {
        jdbc.sql("DELETE FROM sharing.delivery " + BY_ID).param(ID, id).update();
    }

    @Override
    public int deleteBefore(Instant ended, Instant forgotten, Instant old) {
        return jdbc.sql("""
                DELETE FROM sharing.supply_offer
                WHERE status <> 'EXPECTED' AND changed_at < :ended
                   OR status = 'EXPECTED' AND changed_at < :forgotten""").param("ended", at(ended))
                .param("forgotten", at(forgotten)).update()
                + jdbc.sql("DELETE FROM sharing.delivery WHERE done AND created_at < :old").param("old", at(old))
                .update()
                + jdbc.sql("DELETE FROM sharing.lot WHERE quantity = 0 AND changed_at < :old").param("old", at(old))
                .update();
    }

    private static StatementSpec with(StatementSpec sql, Supply supply) {
        return sql.param(CATEGORY, supply.category().name()).param("name", supply.name())
                .param("size", supply.size(), Types.VARCHAR).param("measure", supply.measure().name());
    }

    private static StatementSpec with(StatementSpec sql, SupplyOffer offer) {
        return sql.param(ID, offer.id()).param(STATUS, offer.status().name())
                .param("lot", offer.lotId(), Types.OTHER).param(REASON, offer.reason(), Types.VARCHAR)
                .param(CHANGED, at(offer.changedAt())).param(VERSION, offer.version());
    }

    private static StatementSpec with(StatementSpec sql, Lot lot) {
        return sql.param(ID, lot.id()).param(QUANTITY, lot.quantity()).param(PRESCRIPTION, lot.prescription())
                .param("checker", lot.checkedBy(), Types.OTHER).param("warned", lot.warned())
                .param(CHANGED, at(lot.changedAt())).param(VERSION, lot.version());
    }

    private static OffsetDateTime at(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static Supply readSupply(ResultSet row) throws SQLException {
        return new Supply(Category.valueOf(row.getString(CATEGORY)), row.getString("name"), row.getString("size"),
                Measure.valueOf(row.getString("measure")));
    }

    private static SupplyOffer readOffer(ResultSet row, int index) throws SQLException {
        return new SupplyOffer(row.getObject(ID, UUID.class), row.getObject("giver_id", UUID.class), readSupply(row),
                row.getInt(QUANTITY), SupplyOffer.Status.valueOf(row.getString(STATUS)),
                row.getObject(LOT_ID, UUID.class), row.getString(REASON), instant(row, CREATED_AT),
                instant(row, CHANGED_AT), row.getInt(VERSION));
    }

    private static Lot readLot(ResultSet row, int index) throws SQLException {
        return new Lot(row.getObject(ID, UUID.class), readSupply(row), row.getInt(QUANTITY),
                row.getObject(EXPIRES_ON, LocalDate.class), row.getBoolean(PRESCRIPTION),
                row.getObject("checked_by", UUID.class), row.getBoolean("warned"), instant(row, CREATED_AT),
                instant(row, CHANGED_AT), row.getInt(VERSION));
    }

    /** One row for each line, those of the same delivery together. */
    private static List<Delivery> gather(StatementSpec sql) {
        final Map<UUID, Delivery> all = new LinkedHashMap<>();
        sql.query(row -> {
            final UUID id = row.getObject(ID, UUID.class);
            if (!all.containsKey(id)) {
                all.put(id, new Delivery(id, row.getLong("number"), Delivery.Kind.valueOf(row.getString(KIND)),
                        row.getString("destination"), row.getString("recipient"), row.getString("role"),
                        row.getBoolean("done"), new ArrayList<>(), row.getObject("done_by", UUID.class),
                        instant(row, CREATED_AT)));
            }
            all.get(id).lines().add(new Delivery.Line(row.getObject(LOT_ID, UUID.class), readSupply(row),
                    row.getInt(QUANTITY), row.getObject(EXPIRES_ON, LocalDate.class),
                    row.getBoolean(PRESCRIPTION)));
        });
        return List.copyOf(all.values());
    }
}
