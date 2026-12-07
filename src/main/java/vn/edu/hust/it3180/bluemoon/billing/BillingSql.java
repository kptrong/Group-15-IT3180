package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

// All commands on one instance participate in the caller's transaction.
record BillingSql(Connection connection) {
    interface Mapper<T> { T read(ResultSet row) throws SQLException; }

    <T> List<T> rows(String sql, Mapper<T> mapper, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<T>();
                while (rows.next()) result.add(mapper.read(rows));
                return result;
            }
        }
    }

    void execute(String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql)) {
            bind(statement, values);
            statement.executeUpdate();
        }
    }

    long insert(String sql, Object... values) throws SQLException {
        try (var statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, values);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (keys.next()) return keys.getLong(1);
                throw new SQLException("Thiếu ID sau khi ghi dữ liệu.");
            }
        }
    }

    private static void bind(PreparedStatement statement, Object[] values) throws SQLException {
        for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
    }
}
