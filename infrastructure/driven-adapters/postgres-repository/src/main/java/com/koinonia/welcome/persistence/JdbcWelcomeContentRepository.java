package com.koinonia.welcome.persistence;

import com.koinonia.welcome.model.WelcomeContent;
import com.koinonia.welcome.model.WelcomeDraft;
import com.koinonia.welcome.model.WelcomePage;
import com.koinonia.welcome.model.WelcomeText;
import com.koinonia.welcome.model.gateways.WelcomeContentRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcWelcomeContentRepository implements WelcomeContentRepository {
    private static final String SLUG = "slug";
    private static final String VERSION = "version";
    private static final String WHEN = "when";

    private final JdbcClient jdbc;

    JdbcWelcomeContentRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<WelcomeContent> findApproved() {
        return jdbc.sql("""
                        SELECT slug, title, summary, body
                        FROM welcome.content
                        WHERE status = 'APPROVED'
                        ORDER BY reading_order, slug
                        """)
                .query((row, index) -> new WelcomeContent(row.getString(SLUG), row.getString("title"),
                        row.getString("summary"), row.getString("body")))
                .list();
    }

    @Override
    public List<WelcomePage> findPages() {
        return jdbc.sql("""
                        SELECT coalesce(c.slug, d.slug) AS slug, c.title, c.summary, c.body, c.updated_at,
                               c.status = 'APPROVED' AS visible, d.title AS draft_title, d.summary AS draft_summary,
                               d.body AS draft_body, d.written_by, d.written_at, d.version
                        FROM welcome.content c FULL JOIN welcome.draft d ON d.slug = c.slug
                        ORDER BY visible DESC NULLS LAST, c.reading_order NULLS LAST, slug
                        """)
                .query(JdbcWelcomeContentRepository::toPage).list();
    }

    @Override
    public void lockChanges() {
        jdbc.sql("SELECT pg_advisory_xact_lock(hashtext('welcome.content'))").query((row, index) -> 1).single();
    }

    @Override
    public Optional<WelcomeDraft> findDraft(String slug) {
        return jdbc.sql("""
                        SELECT slug, title AS draft_title, summary AS draft_summary, body AS draft_body, written_by,
                               written_at, version
                        FROM welcome.draft WHERE slug = :slug
                        """).param(SLUG, slug).query((row, index) -> toDraft(row)).optional();
    }

    @Override
    public boolean saveDraft(WelcomeDraft draft) {
        return with(draft.slug(), draft.text(), draft.version(), jdbc.sql(draft.version() == 1 ? """
                INSERT INTO welcome.draft (slug, title, summary, body, written_by, written_at, version)
                VALUES (:slug, :title, :summary, :body, :by, :when, :version) ON CONFLICT DO NOTHING
                """ : """
                UPDATE welcome.draft SET title = :title, summary = :summary, body = :body, written_by = :by,
                    written_at = :when, version = :version
                WHERE slug = :slug AND version = :version - 1
                """)).param("by", draft.writtenBy()).param(WHEN, utc(draft.writtenAt())).update() == 1;
    }

    @Override
    public boolean deleteDraft(String slug, int version) {
        return jdbc.sql("DELETE FROM welcome.draft WHERE slug = :slug AND version = :version")
                .param(SLUG, slug).param(VERSION, version).update() == 1;
    }

    @Override
    public void publish(WelcomeDraft draft, UUID approvedBy, Instant when) {
        with(draft.slug(), draft.text(), draft.version(), jdbc.sql("""
                INSERT INTO welcome.content (slug, title, summary, body, reading_order, status, updated_at)
                VALUES (:slug, :title, :summary, :body,
                        (SELECT coalesce(max(reading_order), 0) + 1 FROM welcome.content), 'APPROVED', :when)
                ON CONFLICT (slug) DO UPDATE SET title = excluded.title, summary = excluded.summary,
                    body = excluded.body, status = 'APPROVED', updated_at = excluded.updated_at
                """)).param(WHEN, utc(when)).update();
        keepHistory(draft.slug(), approvedBy, when);
    }

    @Override
    public boolean hide(String slug, UUID hiddenBy, Instant when) {
        final boolean hidden = jdbc.sql("UPDATE welcome.content SET status = 'DRAFT', updated_at = :when "
                        + "WHERE slug = :slug AND status = 'APPROVED'")
                .param(SLUG, slug).param(WHEN, utc(when)).update() == 1;
        if (hidden) {
            keepHistory(slug, hiddenBy, when);
        }
        return hidden;
    }

    @Override
    public void sort(List<String> slugs) {
        IntStream.range(0, slugs.size()).forEach(index ->
                jdbc.sql("UPDATE welcome.content SET reading_order = :position WHERE slug = :slug")
                        .param("position", index + 1).param(SLUG, slugs.get(index)).update());
    }

    private void keepHistory(String slug, UUID by, Instant when) {
        jdbc.sql("""
                INSERT INTO welcome.content_change (slug, title, summary, body, status, changed_by, changed_at)
                SELECT slug, title, summary, body, status, :by, :when FROM welcome.content WHERE slug = :slug
                """).param(SLUG, slug).param("by", by).param(WHEN, utc(when)).update();
    }

    private static JdbcClient.StatementSpec with(String slug, WelcomeText text, int version,
                                                 JdbcClient.StatementSpec statement) {
        return statement.param(SLUG, slug).param("title", text.title()).param("summary", text.summary())
                .param("body", text.body()).param(VERSION, version);
    }

    private static WelcomePage toPage(ResultSet row, int index) throws SQLException {
        final boolean approved = row.getString("title") != null;
        return new WelcomePage(row.getString(SLUG),
                approved ? new WelcomeText(row.getString("title"), row.getString("summary"), row.getString("body"))
                        : null,
                approved ? instant(row, "updated_at") : null, row.getBoolean("visible"),
                row.getString("draft_title") == null ? null : toDraft(row));
    }

    private static WelcomeDraft toDraft(ResultSet row) throws SQLException {
        return new WelcomeDraft(row.getString(SLUG),
                new WelcomeText(row.getString("draft_title"), row.getString("draft_summary"),
                        row.getString("draft_body")),
                row.getObject("written_by", UUID.class), instant(row, "written_at"), row.getInt(VERSION));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        return row.getObject(column, OffsetDateTime.class).toInstant();
    }

    private static OffsetDateTime utc(Instant when) {
        return when.atOffset(ZoneOffset.UTC);
    }
}
