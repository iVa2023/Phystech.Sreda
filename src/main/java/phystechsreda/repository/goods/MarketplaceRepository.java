package phystechsreda.repository.goods;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import phystechsreda.model.common.ListingStatus;
import phystechsreda.model.goods.Marketplace;
import phystechsreda.model.goods.Marketplace.*;
import javax.sql.DataSource;
import java.io.IOException;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;

public final class MarketplaceRepository {
    private final DataSource source;
    private final ObjectMapper json;

    public MarketplaceRepository(DataSource source) {
        this.source = source;
        var dates = new SimpleModule();
        dates.addSerializer(LocalDate.class, ToStringSerializer.instance);
        dates.addDeserializer(LocalDate.class, new JsonDeserializer<LocalDate>() {
            public LocalDate deserialize(JsonParser p, DeserializationContext context) throws IOException {
                return LocalDate.parse(p.getText());
            }
        });
        json = new ObjectMapper().registerModule(dates);
    }

    public <T> T transact(Function<Marketplace,T> operation) {
        try (var connection = source.getConnection()) {
            connection.setAutoCommit(false);
            try (var lock = connection.createStatement()) {
                lock.execute("LOCK TABLE users, goods IN SHARE ROW EXCLUSIVE MODE");
                var state = new Marketplace();
                var beforeMembers = new HashMap<UUID,String>();
                var beforeItems = new HashMap<UUID,Snapshot>();
                load(connection, state, beforeMembers, beforeItems);
                T result = operation.apply(state);
                save(connection, state, beforeMembers, beforeItems);
                deliver(connection, state);
                connection.commit();
                return result;
            } catch (RuntimeException | SQLException | IOException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException | IOException e) {
            throw new IllegalStateException("Ошибка хранилища барахолки: " + e.getMessage(), e);
        }
    }

    private record Snapshot(Card card, ListingStatus status, String data) {}
    private void load(Connection c, Marketplace state, Map<UUID,String> members, Map<UUID,Snapshot> items)
            throws SQLException, IOException {
        try (var s = c.createStatement(); var r = s.executeQuery("SELECT id,name,phone,blocked_at,marketplace FROM users")) {
            while (r.next()) {
                Member m = json.readValue(r.getString("marketplace"), Member.class);
                m.id = r.getObject("id", UUID.class);
                m.phone = r.getString("phone");
                m.name = r.getString("name");
                m.accountBlocked = r.getObject("blocked_at") != null;
                state.members.put(m.id, m);
                members.put(m.id, json.writeValueAsString(m));
            }
        }
        try (var s = c.createStatement(); var r = s.executeQuery("SELECT * FROM goods ORDER BY created_at DESC,id")) {
            while (r.next()) {
                Item i = json.readValue(r.getString("marketplace"), Item.class);
                i.id = r.getObject("id", UUID.class);
                i.owner = r.getObject("seller_id", UUID.class);
                i.status = ListingStatus.valueOf(r.getString("status"));
                i.card = new Card(r.getString("title"), r.getString("description"), r.getString("category"),
                        r.getString("condition"), i.offer, i.terms, i.rentAmount, r.getBigDecimal("price"),
                        i.photo, i.building, i.floor, i.room, i.minimumRating);
                state.items.put(i.id, i);
                items.put(i.id, new Snapshot(i.card, i.status, json.writeValueAsString(i)));
            }
        }
        try (var s = c.createStatement(); var r = s.executeQuery("SELECT id,organizer_id,status,starts_at,ends_at,location FROM events")) {
            while (r.next()) state.events.put(r.getObject(1, UUID.class),
                    new Event(r.getObject(2, UUID.class), r.getString(3), r.getString(4), r.getString(5), r.getString(6)));
        }
        try (var s = c.createStatement(); var r = s.executeQuery("SELECT id FROM tasks")) {
            while (r.next()) state.tasks.add(r.getObject(1, UUID.class));
        }
    }

    private void deliver(Connection c, Marketplace state) throws SQLException {
        String sql = "INSERT INTO notifications(user_id,text,created_at) VALUES (?,?,clock_timestamp())";
        try (var s = c.prepareStatement(sql)) {
            for (Member member : state.members.values()) {
                for (String text : member.messages) {
                    s.setObject(1, member.id);
                    s.setString(2, text);
                    s.addBatch();
                }
                member.messages.clear();
            }
            s.executeBatch();
        }
    }

    private void save(Connection c, Marketplace state, Map<UUID,String> members, Map<UUID,Snapshot> items)
            throws SQLException, IOException {
        try (var s = c.prepareStatement("UPDATE users SET marketplace = ?::jsonb WHERE id = ?")) {
            for (Member member : state.members.values()) {
                String data = json.writeValueAsString(member);
                if (data.equals(members.get(member.id))) continue;
                s.setString(1, data);
                s.setObject(2, member.id);
                s.addBatch();
            }
            s.executeBatch();
        }
        String sql = """
                INSERT INTO goods(id,seller_id,title,description,category,condition,price,status,marketplace)
                VALUES (?,?,?,?,?,?,?,?::listing_status,?::jsonb)
                ON CONFLICT(id) DO UPDATE SET title=excluded.title,description=excluded.description,
                category=excluded.category,condition=excluded.condition,price=excluded.price,
                status=excluded.status,marketplace=excluded.marketplace
                """;
        try (var s = c.prepareStatement(sql)) {
            for (Item item : state.items.values()) {
                Card card = item.card;
                String data = json.writeValueAsString(item);
                if (new Snapshot(card, item.status, data).equals(items.get(item.id))) continue;
                s.setObject(1, item.id);
                s.setObject(2, item.owner);
                s.setString(3, card.title());
                s.setString(4, card.description());
                s.setString(5, card.category());
                s.setString(6, card.condition());
                s.setBigDecimal(7, card.price());
                s.setString(8, item.status.name());
                s.setString(9, data);
                s.addBatch();
            }
            s.executeBatch();
        }
    }
}
