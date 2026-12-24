package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

// All commands on one instance participate in the caller's transaction.
public record BillingSql(Connection connection) {
    public interface Mapper<T> { T read(ResultSet row) throws SQLException; }

    public <T> List<T> rows(String sql, Mapper<T> mapper, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<T>();
                while (rows.next()) result.add(mapper.read(rows));
                return result;
            }
        }
    }

    public void execute(String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            statement.executeUpdate();
        }
    }

    public long insert(String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, values);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
                throw new SQLException("Thiếu ID sau khi ghi dữ liệu.");
            }
        }
    }

    public static <T> T transaction(javax.sql.DataSource source, Work<T> work) throws SQLException {
        try (var connection = source.getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                T result = work.run(new BillingSql(connection));
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    @FunctionalInterface
    public interface Work<T> { T run(BillingSql db) throws SQLException; }

    private static void bind(PreparedStatement statement, Object[] values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            Object value = values[i] instanceof Enum<?> item ? item.name() : values[i];
            statement.setObject(i + 1, value);
        }
    }
}
