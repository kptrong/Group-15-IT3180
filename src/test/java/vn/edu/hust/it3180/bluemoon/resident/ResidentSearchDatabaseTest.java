package vn.edu.hust.it3180.bluemoon.resident;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@EnabledIfEnvironmentVariable(named = "TV02_TEST_DB_URL", matches = "jdbc:mysql:.*")
class ResidentSearchDatabaseTest {
    @Test
    void findsFormattedIdentityAndKeepsExactIdBeforeBothLimits() throws SQLException {
        try (var connection = DriverManager.getConnection(System.getenv("TV02_TEST_DB_URL"),
                System.getenv("TV02_TEST_DB_USER"), System.getenv("TV02_TEST_DB_PASSWORD"))) {
            createTemporaryTables(connection);
            // Temporary tables are visible only on this connection. Keep it open between service calls.
            var serviceConnection = mock(Connection.class, delegatesTo(connection));
            doNothing().when(serviceConnection).close();
            var source = mock(DataSource.class);
            when(source.getConnection()).thenReturn(serviceConnection);
            var service = new ResidentService(source);

            String formattedIdentity = "ab 123 456";
            long residentId = service.save(null, "Z - Nguyen Minh An", formattedIdentity, null, null, null);
            assertThat(service.search(formattedIdentity)).extracting(ResidentService.Resident::id)
                    .containsExactly(residentId);
            assertThat(service.lookupForHousehold(formattedIdentity, null))
                    .extracting(candidate -> candidate.resident().id()).containsExactly(residentId);

            String idQuery = Long.toString(residentId);
            try (var insert = connection.prepareStatement("INSERT INTO nhan_khau (ho_ten, dien_thoai) VALUES (?, ?)")) {
                insert.setString(1, "A - Partial match");
                insert.setString(2, "0" + idQuery);
                for (int i = 0; i < 201; i++) {
                    insert.addBatch();
                }
                insert.executeBatch();
            }

            var results = service.search(idQuery);
            assertThat(results).hasSize(200);
            assertThat(results.get(0).id()).isEqualTo(residentId);
            var candidates = service.lookupForHousehold(idQuery, null);
            assertThat(candidates).hasSize(100);
            assertThat(candidates.get(0).resident().id()).isEqualTo(residentId);
        }
    }

    private static void createTemporaryTables(Connection connection) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TEMPORARY TABLE nhan_khau (
                        id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
                        ho_ten VARCHAR(120) NOT NULL,
                        so_dinh_danh VARCHAR(20) UNIQUE,
                        ngay_sinh DATE,
                        dien_thoai VARCHAR(20),
                        ghi_chu VARCHAR(255)
                    )
                    """);
            statement.execute("""
                    CREATE TEMPORARY TABLE thanh_vien_ho (
                        nhan_khau_id BIGINT UNSIGNED NOT NULL,
                        ho_khau_id BIGINT UNSIGNED NOT NULL,
                        tu_ngay DATE NOT NULL,
                        den_ngay DATE
                    )
                    """);
        }
    }
}
