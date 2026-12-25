package vn.edu.hust.it3180.bluemoon.maintenance;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ScheduleSettings;
import vn.edu.hust.it3180.bluemoon.billing.BillingSql;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="EQUIPMENT_UPGRADE_TEST_DB_URL",matches="jdbc:mysql:.*")
class EquipmentMigrationMySqlTest {
    @Test
    void upgradesV10WithoutChangingExistingAccountRolesOrResidents() throws Exception {
        var config=Flyway.configure().dataSource(System.getenv("EQUIPMENT_UPGRADE_TEST_DB_URL"),
                System.getenv("EQUIPMENT_UPGRADE_TEST_DB_USER"),System.getenv("EQUIPMENT_UPGRADE_TEST_DB_PASSWORD"));
        var old=config.target("10").load();old.migrate();
        try(var connection=old.getConfiguration().getDataSource().getConnection()){
            var db=new BillingSql(connection);
            long resident=db.rows("SELECT id FROM nhan_khau ORDER BY id LIMIT 1",r->r.getLong(1)).get(0);
            db.execute("""
                    INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,nhan_khau_id,tao_luc)
                    VALUES ('old-admin','fixture','CAP_TAI_KHOAN','HOAT_DONG','Quản trị',NULL,UTC_TIMESTAMP(3)),
                           ('old-staff','fixture','NGHIEP_VU','KHOA','Nghiệp vụ',NULL,UTC_TIMESTAMP(3)),
                           ('old-resident','fixture','RESIDENT','HOAT_DONG','Cư dân',?,UTC_TIMESTAMP(3))
                    """,resident);
            var upgraded=config.target("11").load();assertThat(upgraded.migrate().migrationsExecuted).isEqualTo(1);
            assertThat(upgraded.migrate().migrationsExecuted).isZero();
            assertThat(db.rows("SELECT CONCAT(quyen,':',trang_thai) FROM tai_khoan ORDER BY id",r->r.getString(1)))
                    .containsExactly("CAP_TAI_KHOAN:HOAT_DONG","NGHIEP_VU:KHOA","RESIDENT:HOAT_DONG");
            db.execute("INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,tao_luc) VALUES ('kt01','fixture','KY_THUAT_VIEN','HOAT_DONG','KT01',UTC_TIMESTAMP(3))");
            assertThatThrownBy(()->db.execute("UPDATE tai_khoan SET nhan_khau_id=? WHERE ten_dang_nhap='kt01'",resident))
                    .isInstanceOf(java.sql.SQLException.class);
            long device = db.insert("""
                    INSERT INTO thiet_bi(ma_thiet_bi,ten,loai,vi_tri,ngay_su_dung)
                    VALUES ('TB-V11','Thang máy','Thang máy','Sảnh A','2026-01-01')
                    """);
            long job = db.insert("""
                    INSERT INTO cong_viec_bao_tri(thiet_bi_id,noi_dung,bat_dau_du_kien,ket_thuc_du_kien,
                        trang_thai,tao_boi,tao_luc)
                    SELECT ?,'Kiểm tra cửa','2026-12-25 08:00','2026-12-25 09:00',
                        'CHO_PHAN_CONG',id,UTC_TIMESTAMP(3) FROM tai_khoan WHERE ten_dang_nhap='old-admin'
                    """, device);
            var latest = config.target("12").load();
            assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);
            assertThat(latest.migrate().migrationsExecuted).isZero();
            assertThat(db.rows("SELECT thiet_bi_id FROM cong_viec_bao_tri WHERE id=? AND phan_anh_id IS NULL",
                    r -> r.getLong(1), job)).containsExactly(device);
            assertThat(db.rows("SELECT COUNT(*) FROM the_gui_xe", r -> r.getInt(1))).containsExactly(0);
            long pending = db.insert("""
                    INSERT INTO yeu_cau_dang_ky(ten_dang_nhap, ho_ten, email, trang_thai, gui_luc)
                    VALUES ('old-request','Đơn cũ','test@example.test','CHO_DUYET', UTC_TIMESTAMP(3))
                    """);
            var roles = config.target("13").load();
            assertThat(roles.migrate().migrationsExecuted).isEqualTo(1);
            assertThat(roles.migrate().migrationsExecuted).isZero();
            assertThat(config.target("15").load().migrate().migrationsExecuted).isEqualTo(2);
            var source = roles.getConfiguration().getDataSource();
            var accounts = new AccountService(source);
            var admin = new AccountIdentity(
                    db.rows("SELECT id FROM tai_khoan WHERE ten_dang_nhap='old-admin'", r -> r.getLong(1)).get(0),
                    "old-admin", "Quản trị", AccountIdentity.Role.CAP_TAI_KHOAN);
            assertThat(accounts.pendingRequests(admin)).singleElement().satisfies(item -> assertThat(item.group()).isNull());
            accounts.classify(admin, pending, AccountService.RequestGroup.CU_DAN);
            assertThat(accounts.pendingRequests(admin)).isEmpty();
            var settings = new ScheduleSettings(source, false, true);
            assertThat(settings.current().monthlyEnabled()).isFalse();
            assertThat(settings.current().annualEnabled()).isTrue();
            settings.save(admin, ScheduleSettings.Mode.ON,
                    ScheduleSettings.Mode.OFF);
            assertThat(settings.current().monthlyEnabled()).isTrue();
            assertThat(settings.current().annualEnabled()).isFalse();
        }
    }
}
