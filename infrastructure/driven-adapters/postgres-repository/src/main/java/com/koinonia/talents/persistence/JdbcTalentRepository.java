package com.koinonia.talents.persistence;

import com.koinonia.talents.model.ReviewStatus;
import com.koinonia.talents.model.Talent;
import com.koinonia.talents.model.TalentCategory;
import com.koinonia.talents.model.TalentKind;
import com.koinonia.talents.model.TalentReview;
import com.koinonia.talents.model.TalentSearch;
import com.koinonia.talents.model.Terms;
import com.koinonia.talents.model.gateways.TalentRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcTalentRepository implements TalentRepository {
    private static final String SELECT = "SELECT id, account_id, kind, category, title, description, terms, review, "
            + "answer, version FROM talents.talent";
    private final JdbcClient jdbc;

    JdbcTalentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void add(Talent talent) {
        write("""
                INSERT INTO talents.talent (id, account_id, kind, category, title, description, terms, review, answer,
                                            version)
                VALUES (:id, :account, :kind, :category, :title, :description, :terms, :review, :answer, :version)
                """, talent);
    }

    @Override
    public boolean update(Talent talent) {
        return write("""
                UPDATE talents.talent
                SET kind = :kind, category = :category, title = :title, description = :description, terms = :terms,
                    review = :review, answer = :answer, version = :version
                WHERE id = :id AND account_id = :account AND version = :version - 1
                """, talent) == 1;
    }

    private int write(String sql, Talent talent) {
        return jdbc.sql(sql)
                .param("id", talent.id())
                .param("account", talent.accountId())
                .param("kind", talent.kind().name())
                .param("category", talent.category().name())
                .param("title", talent.title())
                .param("description", talent.description(), Types.VARCHAR)
                .param("terms", talent.terms().name())
                .param("review", talent.review().name())
                .param("answer", talent.answer(), Types.VARCHAR)
                .param("version", talent.version())
                .update();
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM talents.talent WHERE id = :id").param("id", id).update();
    }

    @Override
    public void deleteAll(UUID accountId) {
        jdbc.sql("DELETE FROM talents.talent WHERE account_id = :account").param("account", accountId).update();
    }

    @Override
    public Optional<Talent> findById(UUID id) {
        return jdbc.sql(SELECT + " WHERE id = :id").param("id", id).query(JdbcTalentRepository::toTalent).optional();
    }

    @Override
    public List<Talent> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + " WHERE account_id = :account ORDER BY title, id").param("account", accountId)
                .query(JdbcTalentRepository::toTalent).list();
    }

    @Override
    public List<Talent> search(TalentSearch search, UUID after, int limit) {
        return jdbc.sql(SELECT + """
                         WHERE (CAST(:after AS uuid) IS NULL OR id > :after)
                          AND (CAST(:category AS text) IS NULL OR category = :category)
                          AND (CAST(:kind AS text) IS NULL OR kind = :kind)
                          AND (CAST(:terms AS text) IS NULL OR terms = :terms
                               OR (terms = 'BOTH' AND :terms IN ('PAID', 'VOLUNTEER')))
                          AND (CAST(:text AS text) IS NULL
                               OR strpos(translate(lower(concat(title, ' ', description)), 'áéíóúüñ', 'aeiouun'),
                                         translate(lower(:text), 'áéíóúüñ', 'aeiouun')) > 0)
                        ORDER BY id
                        LIMIT :limit
                        """)
                .param("after", after, Types.OTHER)
                .param("category", name(search.category()), Types.VARCHAR)
                .param("kind", name(search.kind()), Types.VARCHAR)
                .param("terms", name(search.terms()), Types.VARCHAR)
                .param("text", search.text(), Types.VARCHAR)
                .param("limit", limit)
                .query(JdbcTalentRepository::toTalent)
                .list();
    }

    @Override
    public List<Talent> findAsked(int limit) {
        return jdbc.sql(SELECT + " WHERE review = 'ASKED' ORDER BY id LIMIT :limit").param("limit", limit)
                .query(JdbcTalentRepository::toTalent).list();
    }

    @Override
    public void record(TalentReview review) {
        jdbc.sql("""
                        INSERT INTO talents.talent_review (talent_id, account_id, accepted, note, reviewer_id, at)
                        VALUES (:talent, :account, :accepted, :note, :reviewer, :at)
                        """)
                .param("talent", review.talentId())
                .param("account", review.accountId())
                .param("accepted", review.accepted())
                .param("note", review.note())
                .param("reviewer", review.reviewerId())
                .param("at", review.at().atOffset(ZoneOffset.UTC))
                .update();
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    private static Talent toTalent(ResultSet row, int index) throws SQLException {
        return new Talent(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                TalentKind.valueOf(row.getString("kind")), TalentCategory.valueOf(row.getString("category")),
                row.getString("title"), row.getString("description"), Terms.valueOf(row.getString("terms")),
                ReviewStatus.valueOf(row.getString("review")), row.getString("answer"), row.getInt("version"));
    }
}
