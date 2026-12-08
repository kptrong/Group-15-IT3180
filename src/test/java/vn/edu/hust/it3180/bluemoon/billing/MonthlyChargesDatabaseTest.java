package vn.edu.hust.it3180.bluemoon.billing;

import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.concurrent.Executors;
import java.util.concurrent.Callable;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named="TV05_TEST_DB_URL", matches=".+")
class MonthlyChargesDatabaseTest {
    @Test void generateRetryRepairAndReconcileAcrossYearBoundary() throws Exception {
        var flyway = Flyway.configure().dataSource(System.getenv("TV05_TEST_DB_URL"),
                System.getenv("TV05_TEST_DB_USER"), System.getenv("TV05_TEST_DB_PASSWORD")).load();
        flyway.migrate();
        var source = flyway.getConfiguration().getDataSource();
        var charges = new MonthlyCharges(source, new ObjectMapper());
        var dec = YearMonth.of(2026,12);
        try (var connection = source.getConnection();
             var fixture = getClass().getResourceAsStream("/billing/tv05-december.sql")) {
            var db = new BillingSql(connection);
            assertThat(db.rows("SELECT COUNT(*) FROM ho_khau", r -> r.getInt(1))).containsExactly(0);
            for (String command : new String(fixture.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                if (!command.isBlank()) db.execute(command);
            }
            long actor = db.insert("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc)
                    VALUES ('tv05-test','locked','NGHIEP_VU','KHOA','TV05',NOW())
                    """);
            long second = db.insert("INSERT INTO ho_khau(ma_ho,tao_luc) VALUES ('BM-H02',NOW())");
            long apt = db.insert("INSERT INTO can_ho(ma_can) VALUES ('303')");
            db.execute("INSERT INTO khoang_o(can_ho_id,ho_khau_id,tu_ngay,den_ngay) VALUES (?,?,'2026-12-01','2027-01-01')", apt,second);
            Callable<MonthlyCharges.Result> run = () -> charges.generate(dec,"QL",actor);
            var pool = Executors.newFixedThreadPool(2);
            try {
                var futures = pool.invokeAll(java.util.List.of(run,run));
                var a = futures.get(0).get();
                var b = futures.get(1).get();
                assertThat(a.count("TAO_MOI")+b.count("TAO_MOI")).isEqualTo(1);
                assertThat(a.count("DA_CO")+b.count("DA_CO")).isEqualTo(1);
                assertThat(a.count("THIEU_DU_LIEU")).isEqualTo(1);
            } finally {
                pool.shutdownNow();
            }
            db.execute("UPDATE don_gia_phi SET don_gia=8000 WHERE loai_khoan_thu_id=(SELECT id FROM loai_khoan_thu WHERE ma_loai='QL')");
            db.execute("INSERT INTO dien_tich_can_ho(can_ho_id,dien_tich_m2,tu_ngay) VALUES (?,50,'2026-12-01')",apt);
            var repaired = run.call();
            assertThat(repaired.count("TAO_MOI")).isEqualTo(1);
            assertThat(repaired.count("DA_CO")).isEqualTo(1);
            assertThat(db.rows("SELECT so_tien_goc FROM phieu_thu ORDER BY id", r -> r.getLong(1)))
                    .containsExactly(525000L,400000L);
            assertThat(charges.generate(dec,"",actor).count("TAO_MOI")).isEqualTo(4);
            assertThat(charges.generate(dec,"",actor).count("DA_CO")).isEqualTo(6);
            assertThat(charges.generate(dec.plusMonths(1),"XE",actor).items()).isEmpty();
            db.execute("""
                    INSERT INTO dang_ky_gui_xe(phuong_tien_id,ho_khau_id,loai_xe_id,tu_ngay,den_ngay)
                    SELECT phuong_tien_id,ho_khau_id,loai_xe_id,'2027-01-01','2027-01-01' FROM dang_ky_gui_xe
                    """);
            db.execute("""
                    INSERT INTO dang_ky_gui_xe(phuong_tien_id,ho_khau_id,loai_xe_id,tu_ngay,den_ngay)
                    SELECT phuong_tien_id,ho_khau_id,loai_xe_id,'2027-01-31',NULL FROM dang_ky_gui_xe LIMIT 1
                    """);
            assertThat(charges.generate(dec.plusMonths(1),"XE",actor).count("TAO_MOI")).isEqualTo(1);
            assertThat(charges.generate(dec.plusMonths(2),"XE",actor).count("TAO_MOI")).isEqualTo(1);
            assertThat(charges.generate(dec.plusMonths(1),"QL",actor).count("TAO_MOI")).isEqualTo(1);
            assertThat(db.rows("SELECT gia_goc FROM chi_tiet_phi_gui_xe",r -> r.getLong(1)))
                    .containsExactly(70000L,70000L,70000L);
            assertThat(db.rows("SELECT so_tien_goc FROM phieu_thu WHERE dong_thong_bao_id IS NOT NULL AND han_nop='2027-01-05'",
                    r -> r.getLong(1))).containsExactly(450000L);
            assertThat(db.rows("SELECT COUNT(*) FROM phieu_thu p JOIN loai_khoan_thu f ON f.id=p.loai_khoan_thu_id WHERE f.nhom='TU_NGUYEN'",
                    r -> r.getInt(1))).containsExactly(0);

            // Scheduled monthly re-run reuses the same idempotent logic and creates no duplicates.
            var scheduledDec = charges.generateScheduled(dec);
            assertThat(scheduledDec.count("TAO_MOI")).isEqualTo(0);
            assertThat(scheduledDec.count("DA_CO")).isEqualTo(6);
            assertThat(db.rows("SELECT nguon FROM lan_sinh_phieu WHERE id=?", r -> r.getString(1), scheduledDec.run()))
                    .containsExactly("LICH");

            // Annual period with no configured annual fee creates 0 bills (TK-05).
            assertThat(charges.generateAnnual(2026, "", actor).items()).isEmpty();
            // Configure a fixed annual fee effective 2027-01-01 and verify manual + scheduled retry.
            long annualFeeId = db.insert("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES ('BTDK','Bảo trì định kỳ năm','BAT_BUOC','NAM','CO_DINH','2027-01-01')
                    """);
            db.execute("INSERT INTO don_gia_phi(loai_khoan_thu_id,don_gia,tu_ngay) VALUES (?,500000,'2027-01-01')", annualFeeId);
            var annualFirst = charges.generateAnnual(2027, "", actor);
            assertThat(annualFirst.count("TAO_MOI")).isEqualTo(1);
            var annualRetry = charges.generateAnnualScheduled(2027);
            assertThat(annualRetry.count("TAO_MOI")).isEqualTo(0);
            assertThat(annualRetry.count("DA_CO")).isEqualTo(1);
            assertThat(db.rows("SELECT so_tien_goc FROM phieu_thu WHERE loai_khoan_thu_id=? AND han_nop='2027-12-31'",
                    r -> r.getLong(1), annualFeeId)).containsExactly(500000L);
        }
    }
}
