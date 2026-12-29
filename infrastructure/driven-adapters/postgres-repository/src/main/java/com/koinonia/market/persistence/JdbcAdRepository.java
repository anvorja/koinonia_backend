package com.koinonia.market.persistence;

import com.koinonia.market.model.Ad;
import com.koinonia.market.model.AdDetails;
import com.koinonia.market.model.Contract;
import com.koinonia.market.model.MarketEvent;
import com.koinonia.market.model.gateways.AdRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAdRepository implements AdRepository {
    private static final String ADS = "SELECT * FROM market.ad ";
    private static final String BY_ID = "WHERE id = :id";
    private static final String NEWEST = " ORDER BY created_at DESC, id";
    private static final String ID = "id";
    private static final String KIND = "kind";
    private static final String STATUS = "status";
    private static final String VERSION = "version";
    private static final String TODAY = "today";

    private final JdbcClient jdbc;

    JdbcAdRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Ad ad) {
        details("""
                INSERT INTO market.ad (id, owner_id, kind, title, about, neighborhood, paid, contact, employer,
                    schedule, contract, pay, status, created_at, version)
                VALUES (:id, :owner, :kind, :title, :about, :neighborhood, :paid::boolean, :contact, :employer,
                    :schedule, :contract, :pay, :status, :at, :version)""", ad)
                .param("owner", ad.ownerId()).param(KIND, ad.details().kind().name())
                .param("at", Rows.at(ad.createdAt())).update();
    }

    @Override
    public boolean update(Ad ad) {
        return details("""
                UPDATE market.ad SET title = :title, about = :about, neighborhood = :neighborhood,
                    paid = :paid::boolean, contact = :contact, employer = :employer, schedule = :schedule,
                    contract = :contract, pay = :pay, status = :status, answer = :answer, last_day = :lastDay::date,
                    warned = warned AND last_day IS NOT DISTINCT FROM :lastDay::date,
                    closed_at = :closedAt::timestamptz, version = :version
                WHERE id = :id AND version = :version - 1""", ad)
                .param("answer", ad.answer()).param("lastDay", ad.lastDay())
                .param("closedAt", Rows.at(ad.closedAt())).update() == 1;
    }

    private JdbcClient.StatementSpec details(String sql, Ad ad) {
        final AdDetails details = ad.details();
        return jdbc.sql(sql).param(ID, ad.id()).param("title", details.title()).param("about", details.about())
                .param("neighborhood", details.neighborhood()).param("paid", details.paid())
                .param("contact", details.contact()).param("employer", details.employer())
                .param("schedule", details.schedule())
                .param("contract", details.contract() == null ? null : details.contract().name())
                .param("pay", details.pay()).param(STATUS, ad.status().name()).param(VERSION, ad.version());
    }

    @Override
    public Optional<Ad> find(UUID id) {
        return jdbc.sql(ADS + BY_ID).param(ID, id).query(JdbcAdRepository::ad).optional();
    }

    @Override
    public Optional<Ad> findForChange(UUID id) {
        return jdbc.sql(ADS + BY_ID + " FOR UPDATE").param(ID, id).query(JdbcAdRepository::ad).optional();
    }

    @Override
    public List<Ad> findByOwner(UUID accountId) {
        return jdbc.sql(ADS + "WHERE owner_id = :owner" + NEWEST).param("owner", accountId)
                .query(JdbcAdRepository::ad).list();
    }

    @Override
    public List<Ad> findShown(LocalDate today) {
        return jdbc.sql(ADS + "WHERE status = 'PUBLISHED' AND last_day >= :today" + NEWEST).param(TODAY, today)
                .query(JdbcAdRepository::ad).list();
    }

    @Override
    public List<Ad> findWaiting() {
        return jdbc.sql(ADS + "WHERE status = 'WAITING' ORDER BY created_at, id").query(JdbcAdRepository::ad).list();
    }

    @Override
    public List<Ad> findOverJobs(LocalDate today) {
        return jdbc.sql(ADS + "WHERE status = 'PUBLISHED' AND kind = 'JOB' AND last_day < :today ORDER BY id")
                .param(TODAY, today).query(JdbcAdRepository::ad).list();
    }

    @Override
    public List<Ad> takeEnding(LocalDate by) {
        return jdbc.sql("UPDATE market.ad SET warned = true WHERE status = 'PUBLISHED' AND kind = 'BUSINESS' "
                + "AND NOT warned AND last_day <= :by RETURNING *").param("by", by).query(JdbcAdRepository::ad).list();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM market.ad " + BY_ID).param(ID, id).update();
    }

    @Override
    public int forget(Instant closedBefore, LocalDate idleSince) {
        return jdbc.sql("""
                DELETE FROM market.ad WHERE closed_at < :closed OR status = 'PUBLISHED' AND last_day < :idle
                    OR status IN ('WAITING', 'REJECTED') AND created_at < :idle""")
                .param("closed", Rows.at(closedBefore)).param("idle", idleSince).update();
    }

    @Override
    public void log(MarketEvent event) {
        jdbc.sql("INSERT INTO market.ad_event (ad_id, kind, done_by, done_at) VALUES (:id, :kind, :by::uuid, :at)")
                .param(ID, event.adId()).param(KIND, event.kind().name()).param("by", event.by())
                .param("at", Rows.at(event.at())).update();
    }

    private static Ad ad(ResultSet row, int number) throws SQLException {
        final String contract = row.getString("contract");
        return new Ad(Rows.id(row, ID), Rows.id(row, "owner_id"),
                new AdDetails(AdDetails.Kind.valueOf(row.getString(KIND)), row.getString("title"),
                        row.getString("about"), row.getString("neighborhood"), Rows.flag(row, "paid"),
                        row.getString("contact"), row.getString("employer"), row.getString("schedule"),
                        contract == null ? null : Contract.valueOf(contract), row.getString("pay")),
                Ad.Status.valueOf(row.getString(STATUS)), row.getString("answer"), Rows.instant(row, "created_at"),
                row.getObject("last_day", LocalDate.class), Rows.instant(row, "closed_at"), row.getInt(VERSION));
    }
}
