package vn.edu.hust.it3180.bluemoon.resident;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "TV02_TEST_DB_URL", matches = "jdbc:mysql:.*")
class ResidentHistoryDatabaseTest {
    private static final LocalDate START = LocalDate.of(2026, 12, 2);
    private static final LocalDate END = LocalDate.of(2026, 12, 5);

    @Test
    void temporaryAbsenceEndsExclusivelyAndKeepsHouseholdHistory() throws Exception {
        var flyway = Flyway.configure().dataSource(System.getenv("TV02_TEST_DB_URL"),
                System.getenv("TV02_TEST_DB_USER"), System.getenv("TV02_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        var dataSource = flyway.getConfiguration().getDataSource();
        var residents = new ResidentService(dataSource);
        var households = new HouseholdService(dataSource);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        long actor = createActor(dataSource, "tv02_" + suffix);
        long resident = residents.save(null, "TV02 Demo " + suffix, "T" + suffix, null, null, null);
        long apartment = households.createApartment("TV02-" + suffix, (short) 4, null,
                new BigDecimal("75.00"), START.minusDays(12));
        long household = households.createHousehold("TV02-" + suffix, apartment, resident, START.minusDays(12), null,
                actor);

        residents.addStay(resident, household, "TAM_VANG", START, END, "TV02 Buoi 5 boundary check", actor);

        var activeDay = residents.historyAt(resident, END.minusDays(1));
        assertThat(activeDay.stays()).singleElement().satisfies(stay -> {
            assertThat(stay.type()).isEqualTo("TAM_VANG");
            assertThat(stay.start()).isEqualTo(START);
            assertThat(stay.end()).isEqualTo(END);
        });
        assertThat(activeDay.memberships()).singleElement()
                .satisfies(member -> assertThat(member.householdId()).isEqualTo(household));
        assertThat(activeDay.residences()).singleElement()
                .satisfies(residence -> assertThat(residence.householdId()).isEqualTo(household));

        var endDay = residents.historyAt(resident, END);
        assertThat(endDay.stays()).isEmpty();
        assertThat(endDay.memberships()).singleElement()
                .satisfies(member -> assertThat(member.householdId()).isEqualTo(household));
        assertThat(endDay.residences()).singleElement()
                .satisfies(residence -> assertThat(residence.householdId()).isEqualTo(household));
        assertThat(residents.stays(resident)).singleElement()
                .satisfies(stay -> assertThat(stay.end()).isEqualTo(END));
    }

    private static long createActor(javax.sql.DataSource dataSource, String username) throws SQLException {
        try (var connection = dataSource.getConnection();
             var statement = connection.prepareStatement("""
                     INSERT INTO tai_khoan (ten_dang_nhap, mat_khau_bam, quyen, trang_thai, ho_ten, tao_luc)
                     VALUES (?, 'fixture', 'NGHIEP_VU', 'KHOA', 'TV02 Test', UTC_TIMESTAMP(3))
                     """, PreparedStatement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, username);
            statement.executeUpdate();
            try (var keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Không tạo được tài khoản thử TV02.");
                }
                return keys.getLong(1);
            }
        }
    }
}
