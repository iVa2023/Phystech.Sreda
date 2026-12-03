package phystechsreda.repository.common;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;

public abstract class JdbcListingRepository<T, D> implements ListingRepository<T, D> {
    private final DataSource source;
    private final String table;
    private final String authorColumn;
    private final String detailsColumns;
    private final String parameters;
    private final String visible;
    private final String editable;
    private final String withdrawnStatus;
    private final String columns;

    protected JdbcListingRepository(DataSource source, String table, String authorColumn,
                                    String detailsColumns, String parameters, String visible,
                                    String editable, String withdrawnStatus, String additionalColumns) {
        this.source = Objects.requireNonNull(source);
        this.table = table;
        this.authorColumn = authorColumn;
        this.detailsColumns = detailsColumns;
        this.parameters = parameters;
        this.visible = visible;
        this.editable = editable;
        this.withdrawnStatus = withdrawnStatus;
        columns = "id, " + authorColumn + ", status, created_at, hidden_reason, " + detailsColumns + additionalColumns;
    }

    @Override
    public T create(UUID authorId, D details) {
        String sql = "INSERT INTO " + table + " (" + authorColumn + ", " + detailsColumns
                + ") VALUES (?, " + parameters + ") RETURNING " + columns;
        return query(sql, statement -> {
            statement.setObject(1, authorId);
            bindDetails(statement, 2, details);
        }).getFirst();
    }

    @Override
    public Optional<T> findById(UUID id) {
        return first(query(select() + " WHERE id = ?", statement -> statement.setObject(1, id)));
    }

    @Override
    public List<T> findByAuthor(UUID authorId) {
        return query(select() + " WHERE " + authorColumn + " = ? ORDER BY created_at DESC, id DESC",
                statement -> statement.setObject(1, authorId));
    }

    @Override
    public List<T> findVisible(int limit, int offset) {
        if (limit <= 0 || offset < 0) {
            throw new IllegalArgumentException("limit must be positive and offset non-negative");
        }
        return query(select() + " WHERE " + visible + " AND hidden_reason IS NULL"
                        + " ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                statement -> {
                    statement.setInt(1, limit);
                    statement.setInt(2, offset);
                });
    }

    @Override
    public Optional<T> update(UUID id, UUID authorId, D details) {
        String sql = "UPDATE " + table + " SET (" + detailsColumns + ") = (" + parameters
                + ") WHERE id = ? AND " + authorColumn + " = ? AND " + editable + " RETURNING " + columns;
        return first(query(sql, statement -> {
            int next = bindDetails(statement, 1, details);
            statement.setObject(next, id);
            statement.setObject(next + 1, authorId);
        }));
    }

    @Override
    public boolean withdraw(UUID id, UUID authorId) {
        return changeStatus(id, authorId, withdrawnStatus, editable);
    }

    @Override
    public List<T> findHidden() {
        return query(select() + " WHERE hidden_reason IS NOT NULL ORDER BY created_at DESC, id DESC",
                statement -> {
                });
    }

    @Override
    public boolean hide(UUID id, String reason) {
        Objects.requireNonNull(reason, "reason is null");
        return changeHiddenReason(id, reason);
    }

    @Override
    public boolean restore(UUID id) {
        return changeHiddenReason(id, null);
    }

    private boolean changeHiddenReason(UUID id, String reason) {
        String sql = "UPDATE " + table + " SET hidden_reason = ? WHERE id = ?";
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, reason);
            statement.setObject(2, id);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw databaseError(e);
        }
    }

    protected final boolean changeStatus(UUID id, UUID authorId, String status, String allowed) {
        String sql = "UPDATE " + table + " SET status = ? WHERE id = ? AND " + authorColumn
                + " = ? AND " + allowed;
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, status, Types.OTHER);
            statement.setObject(2, id);
            statement.setObject(3, authorId);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw databaseError(e);
        }
    }

    protected abstract int bindDetails(PreparedStatement statement, int first, D details) throws SQLException;

    protected abstract T read(ResultSet result) throws SQLException;

    private String select() {
        return "SELECT " + columns + " FROM " + table;
    }

    private Optional<T> first(List<T> rows) {
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.getFirst());
    }

    private List<T> query(String sql, Parameters binder) {
        try (Connection connection = source.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet result = statement.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (result.next()) {
                    rows.add(read(result));
                }
                return List.copyOf(rows);
            }
        } catch (SQLException e) {
            throw databaseError(e);
        }
    }

    private IllegalStateException databaseError(SQLException e) {
        return new IllegalStateException("Database error for " + table, e);
    }

    @FunctionalInterface
    private interface Parameters {
        void bind(PreparedStatement statement) throws SQLException;
    }
}
