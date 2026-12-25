package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import java.time.LocalDate;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "RESIDENT_UPGRADE_TEST_DB_URL", matches = "jdbc:mysql:.*")
class ResidentMigrationMySqlTest {
    @Test
    void upgradesTheV4AndV5SchemasAndKeepsExistingAccountsAndPayments() throws Exception {
        var config = Flyway.configure().dataSource(System.getenv("RESIDENT_UPGRADE_TEST_DB_URL"),
                System.getenv("RESIDENT_UPGRADE_TEST_DB_USER"), System.getenv("RESIDENT_UPGRADE_TEST_DB_PASSWORD"));
        var before = config.target("4").load();
        before.migrate();
        var source = before.getConfiguration().getDataSource();
        try (var connection = source.getConnection()) {
            var db = new BillingSql(connection);
            long admin = db.insert("""
                    INSERT INTO tai_khoan (ten_dang_nhap, mat_khau_bam, quyen, trang_thai, ho_ten, tao_luc)
                    VALUES ('old-admin', 'fixture', 'CAP_TAI_KHOAN', 'HOAT_DONG', 'Old admin', UTC_TIMESTAMP(3))
                    """);
            db.execute("""
                    INSERT INTO tai_khoan (ten_dang_nhap, mat_khau_bam, quyen, trang_thai, ho_ten, tao_luc)
                    VALUES ('old-operator', 'fixture', 'NGHIEP_VU', 'KHOA', 'Old operator', UTC_TIMESTAMP(3))
                    """);
            long home = db.insert("INSERT INTO ho_khau (ma_ho, tao_luc) VALUES ('OLD-HOME', UTC_TIMESTAMP(3))");
            long period = db.insert("INSERT INTO ky_thu (loai_ky, nam, thang) VALUES ('THANG', 2026, 12)");
            long fee = db.insert("""
                    INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
                    VALUES ('OLD', 'Phí cũ', 'BAT_BUOC', 'THANG', 'CO_DINH', '2026-01-01')
                    """);
            long slip = db.insert("""
                    INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                                           can_cu_goc, han_nop, trang_thai, tao_boi_id, tao_luc)
                    VALUES (?, ?, ?, 525000, 525000, JSON_OBJECT(), '2026-12-31', 'DA_THU', ?, UTC_TIMESTAMP(3))
                    """, home, fee, period, admin);
            db.execute("INSERT INTO thanh_toan_phieu VALUES (?, 525000, '2026-12-02', ?, UTC_TIMESTAMP(3))", slip, admin);
            assertThat(before.info().current().getVersion().getVersion()).isEqualTo("4");

            var after = config.target("5").load();
            assertThat(after.migrate().migrationsExecuted).isEqualTo(1);
            assertThat(after.info().current().getVersion().getVersion()).isEqualTo("5");
            assertThat(db.rows("SELECT CONCAT_WS(':', quyen, trang_thai) FROM tai_khoan WHERE nhan_khau_id IS NULL ORDER BY id",
                    r -> r.getString(1))).containsExactly("CAP_TAI_KHOAN:HOAT_DONG", "NGHIEP_VU:KHOA");
            assertThatThrownBy(() -> db.execute("UPDATE tai_khoan SET quyen='RESIDENT' WHERE id=?", admin))
                    .isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> db.execute("UPDATE tai_khoan SET quyen='RESIDENT', nhan_khau_id=99999999 WHERE id=?", admin))
                    .isInstanceOf(SQLException.class);
            var current = config.target("8").load();
            assertThat(current.migrate().migrationsExecuted).isEqualTo(3);
            var withVietQr = config.target("9").load();
            assertThat(withVietQr.migrate().migrationsExecuted).isEqualTo(1);
            var withTransferContent = config.target("10").load();
            assertThat(withTransferContent.migrate().migrationsExecuted).isEqualTo(1);
            assertThat(withTransferContent.migrate().migrationsExecuted).isZero();
            var currentWorkflow = config.target("15").load();
            assertThat(currentWorkflow.migrate().migrationsExecuted).isEqualTo(5);
            assertThat(currentWorkflow.migrate().migrationsExecuted).isZero();
            var slips = new PaymentSlips(source);
            assertThat(slips.find(slip, LocalDate.of(2026, 12, 3))).hasValueSatisfying(old -> {
                assertThat(old.householdCode()).isEqualTo("OLD-HOME");
                assertThat(old.status()).isEqualTo(PaymentSlips.Status.DA_THU);
                assertThat(old.paidAmount()).isEqualByComparingTo("525000");
                assertThat(old.paidOn()).isEqualTo(LocalDate.of(2026, 12, 2));
            });
            assertThat(slips.paymentHistory(slip)).singleElement().satisfies(entry -> {
                assertThat(entry.reference()).isEqualTo("PT-" + slip);
                assertThat(entry.amount()).isEqualByComparingTo("525000");
                assertThat(entry.transferContent()).isNull();
            });
        }
    }
}
