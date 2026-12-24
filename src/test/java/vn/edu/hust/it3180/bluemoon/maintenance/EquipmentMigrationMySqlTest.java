package vn.edu.hust.it3180.bluemoon.maintenance;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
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
            assertThat(db.rows("SELECT COUNT(*) FROM thiet_bi",r->r.getInt(1))).containsExactly(0);
        }
    }
}
