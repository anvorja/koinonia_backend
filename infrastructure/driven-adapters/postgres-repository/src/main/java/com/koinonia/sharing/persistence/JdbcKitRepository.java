package com.koinonia.sharing.persistence;

import com.koinonia.sharing.model.Category;
import com.koinonia.sharing.model.Kit;
import com.koinonia.sharing.model.Measure;
import com.koinonia.sharing.model.Supply;
import com.koinonia.sharing.model.gateways.KitRepository;
import java.sql.Types;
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
class JdbcKitRepository implements KitRepository {
    private static final String KIT = """
            SELECT k.id, k.name, k.families, k.version, p.category, p.name AS part, p.size, p.measure, p.quantity
            FROM sharing.kit k JOIN sharing.kit_part p ON p.kit_id = k.id
            """;
    private static final String ID = "id";
    private static final String NAME = "name";
    private static final String FAMILIES = "families";
    private static final String VERSION = "version";

    private final JdbcClient jdbc;

    JdbcKitRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Kit> findAll() {
        return gather(jdbc.sql(KIT + "ORDER BY lower(k.name), k.id, p.position"));
    }

    @Override
    public Optional<Kit> find(UUID id) {
        return gather(jdbc.sql(KIT + "WHERE k.id = :id ORDER BY p.position").param(ID, id)).stream().findFirst();
    }

    @Override
    public void add(Kit kit) {
        with(jdbc.sql("INSERT INTO sharing.kit (id, name, families, version) "
                + "VALUES (:id, :name, :families, :version)"), kit).update();
        addParts(kit);
    }

    @Override
    public boolean update(Kit kit) {
        if (with(jdbc.sql("UPDATE sharing.kit SET name = :name, families = :families, version = :version "
                + "WHERE id = :id AND version = :version - 1"), kit).update() == 0) {
            return false;
        }
        jdbc.sql("DELETE FROM sharing.kit_part WHERE kit_id = :id").param(ID, kit.id()).update();
        addParts(kit);
        return true;
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM sharing.kit WHERE id = :id").param(ID, id).update();
    }

    private void addParts(Kit kit) {
        for (int position = 0; position < kit.parts().size(); position++) {
            final Kit.Part part = kit.parts().get(position);
            final Supply supply = part.supply();
            jdbc.sql("""
                    INSERT INTO sharing.kit_part (kit_id, position, category, name, size, measure, quantity)
                    VALUES (:id, :position, :category, :name, :size, :measure, :quantity)""").param(ID, kit.id())
                    .param("position", position).param("category", supply.category().name())
                    .param(NAME, supply.name()).param("size", supply.size(), Types.VARCHAR)
                    .param("measure", supply.measure().name()).param("quantity", part.quantity()).update();
        }
    }

    private static StatementSpec with(StatementSpec sql, Kit kit) {
        return sql.param(ID, kit.id()).param(NAME, kit.name()).param(FAMILIES, kit.families())
                .param(VERSION, kit.version());
    }

    /** One row for each part, those of the same kit together. */
    private static List<Kit> gather(StatementSpec sql) {
        final Map<UUID, Kit> all = new LinkedHashMap<>();
        sql.query(row -> {
            final UUID id = row.getObject(ID, UUID.class);
            if (!all.containsKey(id)) {
                all.put(id, new Kit(id, row.getString(NAME), row.getInt(FAMILIES), new ArrayList<>(),
                        row.getInt(VERSION)));
            }
            all.get(id).parts().add(new Kit.Part(new Supply(Category.valueOf(row.getString("category")),
                    row.getString("part"), row.getString("size"), Measure.valueOf(row.getString("measure"))),
                    row.getInt("quantity")));
        });
        return List.copyOf(all.values());
    }
}
