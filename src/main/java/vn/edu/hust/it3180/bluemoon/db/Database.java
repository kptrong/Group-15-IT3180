package vn.edu.hust.it3180.bluemoon.db;

import org.flywaydb.core.Flyway;

public final class Database {
    private Database() {
    }

    public static Flyway fromEnvironment() {
        String url = requireEnvironment("BLUEMOON_DB_URL");
        String user = requireEnvironment("BLUEMOON_DB_USER");
        String password = requireEnvironment("BLUEMOON_DB_PASSWORD");

        if (!url.startsWith("jdbc:mysql://")) {
            throw new IllegalArgumentException("BLUEMOON_DB_URL must start with jdbc:mysql://");
        }

        return Flyway.configure()
                .dataSource(url, user, password)
                .locations("classpath:db/migration")
                .createSchemas(false)
                .cleanDisabled(true)
                .load();
    }

    private static String requireEnvironment(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing environment variable: " + name);
        }
        return value;
    }
}
