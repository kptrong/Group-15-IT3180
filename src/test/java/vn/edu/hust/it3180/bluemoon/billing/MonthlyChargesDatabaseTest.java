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

            // H01 đã có một xe máy gửi liên tục từ 31/01. Thử hai hộ và hai loại xe cùng kỳ.
            long carType = db.insert("INSERT INTO loai_xe(ma_loai,ten) VALUES ('OTO','Ô tô')");
            long car = db.insert("INSERT INTO phuong_tien(bien_so) VALUES ('29A-050.00')");
            long motorbike = db.insert("INSERT INTO phuong_tien(bien_so) VALUES ('29B-050.01')");
            db.execute("""
                    INSERT INTO dang_ky_gui_xe(phuong_tien_id,ho_khau_id,loai_xe_id,tu_ngay,den_ngay)
                    VALUES (?,@house,?,'2027-03-31','2027-03-31'),(?,?,@type,'2027-03-01','2027-03-01')
                    """, car,carType,motorbike,second);
            var march = YearMonth.of(2027,3);
            var missingPrice = charges.generate(march,"XE",actor);
            assertThat(missingPrice.count("THIEU_DU_LIEU")).isEqualTo(1);
            assertThat(missingPrice.count("TAO_MOI")).isEqualTo(1);
            db.execute("INSERT INTO don_gia_gui_xe(loai_xe_id,gia_thang,tu_ngay) VALUES (?,1200000,'2027-03-01')",carType);
            var restored = charges.generate(march,"XE",actor);
            assertThat(restored.count("TAO_MOI")).isEqualTo(1);
            assertThat(restored.count("DA_CO")).isEqualTo(1);
            assertThat(db.rows("""
                    SELECT p.so_tien_goc FROM phieu_thu p JOIN ky_thu k ON k.id=p.ky_thu_id
                    JOIN ho_khau h ON h.id=p.ho_khau_id WHERE k.nam=2027 AND k.thang=3 ORDER BY h.ma_ho
                    """,r -> r.getLong(1))).containsExactly(1270000L,70000L);
            assertThat(charges.generate(march,"XE",actor).count("DA_CO")).isEqualTo(2);
            db.execute("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES ('XE_2','Phí gửi xe bổ sung','BAT_BUOC','THANG','GUI_XE','2027-03-01')
                    """);
            assertThat(charges.generate(march,"XE_2",actor).count("DA_CO")).isEqualTo(2);

            var april = march.plusMonths(1);
            var workers = Executors.newFixedThreadPool(2);
            try {
                var requests = java.util.List.<Callable<MonthlyCharges.Result>>of(
                        () -> charges.generate(april,"XE",actor), () -> charges.generate(april,"XE_2",actor));
                var results = workers.invokeAll(requests);
                var first = results.get(0).get().items().get(0);
                var other = results.get(1).get().items().get(0);
                assertThat(first.id()).isEqualTo(other.id());
                assertThat(java.util.List.of(first.status(), other.status())).containsExactlyInAnyOrder("TAO_MOI","DA_CO");
            } finally {
                workers.shutdownNow();
            }
            var may = april.plusMonths(1);
            var bulk = charges.generateScheduled(may);
            assertThat(bulk.items().stream().filter(i -> i.fee().equals("XE") || i.fee().equals("XE_2")))
                    .singleElement().satisfies(i -> assertThat(i.amount()).isEqualByComparingTo("70000"));
            assertThat(charges.generate(may,"XE_2",actor).count("DA_CO")).isEqualTo(1);
            assertThat(db.rows("""
                    SELECT p.so_tien_goc FROM phieu_thu p JOIN ky_thu k ON k.id=p.ky_thu_id
                    JOIN chi_tiet_phi_gui_xe x ON x.phieu_thu_id=p.id
                    WHERE k.nam=2027 AND k.thang IN (4,5) ORDER BY k.thang
                    """, r -> r.getLong(1))).containsExactly(70000L,70000L);

            assertThat(charges.history("2027-03")).hasSize(4)
                    .allSatisfy(runSummary -> assertThat(runSummary.period()).isEqualTo("2027-03"));
            var archived = charges.historyDetails(missingPrice.run()).orElseThrow();
            assertThat(archived.run().needsAttention()).isEqualTo(1);
            assertThat(archived.run().created()).isEqualTo(1);
            assertThat(archived.issues()).singleElement().satisfies(issue -> {
                assertThat(issue.household()).isEqualTo("BM-H01");
                assertThat(issue.detail()).contains("Thiếu đơn giá xe", "29A-050.00");
            });
            assertThat(charges.history("2027")).extracting(MonthlyCharges.RunSummary::id)
                    .containsExactly(annualRetry.run(), annualFirst.run());
            assertThat(charges.history("2027-05")).extracting(MonthlyCharges.RunSummary::source)
                    .containsExactly("THU_CONG", "LICH");
            assertThat(charges.history("2028-01")).isEmpty();
            assertThat(charges.historyDetails(Long.MAX_VALUE)).isEmpty();

            long unmatched = db.insert("""
                    INSERT INTO dong_thong_bao_thu_ho(thong_bao_id,so_dong,ma_doi_chieu,trang_thai)
                    SELECT id,2,'CT-02','CHO_DOI_CHIEU' FROM thong_bao_thu_ho WHERE ma_thong_bao='TB-12'
                    """);
            var noticeRun = charges.generate(dec,"DIEN",actor);
            assertThat(noticeRun.needsAttention()).isEqualTo(1);
            db.execute("DELETE FROM dong_thong_bao_thu_ho WHERE id=?", unmatched);
            var noticeHistory = charges.historyDetails(noticeRun.run()).orElseThrow();
            assertThat(noticeHistory.run().needsAttention()).isEqualTo(1);
            assertThat(noticeHistory.issues()).singleElement().satisfies(issue -> {
                assertThat(issue.household()).isEqualTo("Chưa đối chiếu");
                assertThat(issue.detail()).contains("CT-02");
            });

            db.execute("""
                    INSERT INTO dong_thong_bao_thu_ho(thong_bao_id,so_dong,ma_doi_chieu,trang_thai)
                    SELECT id,3,'CT-03','CHO_DOI_CHIEU' FROM thong_bao_thu_ho WHERE ma_thong_bao='TB-12'
                    """);
            var beforePreview = writtenRowCounts(db);
            assertThat(charges.previewMonthly(dec, "DIEN")).extracting(MonthlyCharges.Item::status)
                    .containsExactlyInAnyOrder("THIEU_DU_LIEU", "DA_CO");
            var june = YearMonth.of(2027, 6);
            var preview = charges.previewMonthly(june, "XE_2");
            assertThat(preview).singleElement().satisfies(item -> {
                assertThat(item.status()).isEqualTo("DU_KIEN");
                assertThat(item.id()).isNull();
                assertThat(item.amount()).isEqualByComparingTo("70000");
                assertThat(item.dueDate()).isEqualTo(june.atEndOfMonth());
                assertThat(item.detail()).contains("29B1-000.05");
            });
            assertThat(writtenRowCounts(db)).isEqualTo(beforePreview);
            assertThat(charges.history("2027-06")).isEmpty();
            var official = charges.generate(june, "XE", actor);
            assertThat(official.count("TAO_MOI")).isEqualTo(1);
            assertThat(charges.previewMonthly(june, "XE_2")).singleElement().satisfies(item -> {
                assertThat(item.status()).isEqualTo("DA_CO");
                assertThat(item.id()).isEqualTo(official.items().get(0).id());
                assertThat(item.amount()).isEqualByComparingTo(preview.get(0).amount());
            });

            assertNoticeBackfill(charges, db, second, actor);
        }
    }

    private static void assertNoticeBackfill(MonthlyCharges charges, BillingSql db, long secondHousehold, long actor)
            throws java.sql.SQLException {
        var month = YearMonth.of(2027, 7);
        long period = db.insert("INSERT INTO ky_thu(loai_ky,nam,thang) VALUES ('THANG',?,?)",
                month.getYear(), month.getMonthValue());
        long notice = db.insert("""
                INSERT INTO thong_bao_thu_ho(nha_cung_cap_id,loai_khoan_thu_id,ky_thu_id,ma_thong_bao,phien_ban,nhan_luc)
                SELECT nha_cung_cap_id,loai_khoan_thu_id,?,'TB-07',1,UTC_TIMESTAMP(3)
                FROM thong_bao_thu_ho WHERE ma_thong_bao='TB-12'
                """, period);
        db.execute("""
                INSERT INTO dong_thong_bao_thu_ho(thong_bao_id,so_dong,ho_khau_id,ma_doi_chieu,so_tien_nguon,trang_thai)
                VALUES (?,1,@house,'CT-07-01',125000,'DA_CHON'),(?,2,NULL,'CT-07-02',150000,'CHO_DOI_CHIEU')
                """, notice, notice);

        String beforePreview = writtenRowCounts(db);
        assertThat(charges.previewMonthly(month, "DIEN")).extracting(MonthlyCharges.Item::status)
                .containsExactlyInAnyOrder("DU_KIEN", "THIEU_DU_LIEU");
        assertThat(writtenRowCounts(db)).isEqualTo(beforePreview);

        var first = charges.generate(month, "DIEN", actor);
        assertThat(first.count("TAO_MOI")).isEqualTo(1);
        assertThat(first.count("THIEU_DU_LIEU")).isEqualTo(1);
        var original = first.items().stream().filter(item -> item.status().equals("TAO_MOI")).findFirst().orElseThrow();
        assertThat(original.amount()).isEqualByComparingTo("125000");

        db.execute("""
                UPDATE dong_thong_bao_thu_ho SET ho_khau_id=?,trang_thai='DA_CHON'
                WHERE thong_bao_id=? AND so_dong=2
                """, secondHousehold, notice);
        var retry = charges.generate(month, "DIEN", actor);
        assertThat(retry.items()).extracting(MonthlyCharges.Item::status).containsExactly("DA_CO", "TAO_MOI");
        assertThat(retry.items().get(0).id()).isEqualTo(original.id());
        assertThat(retry.items().get(0).amount()).isEqualByComparingTo(original.amount());
        assertThat(retry.items().get(1).amount()).isEqualByComparingTo("150000");
        assertThat(db.rows("SELECT id FROM phieu_thu WHERE ky_thu_id=? ORDER BY id", row -> row.getLong(1), period))
                .containsExactly(original.id(), retry.items().get(1).id());
        assertThat(charges.historyDetails(first.run()).orElseThrow().issues()).singleElement()
                .satisfies(issue -> assertThat(issue.detail()).contains("TB-07", "CT-07-02"));
    }

    private static String writtenRowCounts(BillingSql db) throws java.sql.SQLException {
        return db.rows("""
                SELECT CONCAT_WS(',', (SELECT COUNT(*) FROM ky_thu), (SELECT COUNT(*) FROM phieu_thu),
                    (SELECT COUNT(*) FROM chi_tiet_phi_gui_xe), (SELECT COUNT(*) FROM lan_sinh_phieu),
                    (SELECT COUNT(*) FROM ket_qua_sinh_phieu), (SELECT COUNT(*) FROM loi_thong_bao_lan_sinh))
                """, row -> row.getString(1)).get(0);
    }
}
