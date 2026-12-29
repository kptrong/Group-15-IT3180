package vn.edu.hust.it3180.bluemoon.billing;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.sql.DataSource;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService;
import vn.edu.hust.it3180.bluemoon.payment.Contributions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentActions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.web.PaymentController;
import vn.edu.hust.it3180.bluemoon.web.MaintenanceController;
import vn.edu.hust.it3180.bluemoon.web.PaymentDeclarationReviewController;
import vn.edu.hust.it3180.bluemoon.web.PublicAccountController;
import vn.edu.hust.it3180.bluemoon.web.ParkingRequestReviewController;
import vn.edu.hust.it3180.bluemoon.web.PersonalAccountController;
import vn.edu.hust.it3180.bluemoon.web.ResidentNavigation;
import vn.edu.hust.it3180.bluemoon.web.ResidentSupportController;
import vn.edu.hust.it3180.bluemoon.resident.ResidentFeedback;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;
import vn.edu.hust.it3180.bluemoon.web.ResidentPortalController;
import vn.edu.hust.it3180.bluemoon.web.SecurityConfiguration;
import vn.edu.hust.it3180.bluemoon.web.WorkspaceController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named = "RESIDENT_PORTAL_TEST_DB_URL", matches = "jdbc:mysql:.*")
@SpringBootTest(classes = ResidentPortalMySqlTest.TrialConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("resident-portal-test")
class ResidentPortalMySqlTest {
    private static final String PASSWORD = "portal-fixture-password";
    private static final String HOME = "/cu-dan/ho-cua-toi";
    private static final String BILLS = "/cu-dan/phieu-phi";
    private static final String TRANSFER_CONTENT = "Nộp phí quản lý tháng 12";
    private static final Pattern ACTIVATION = Pattern.compile("<code class=\"activation-code\">([^<]+)</code>");

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;
    @Autowired HouseholdService households;

    @Test
    void issuesAndActivatesResidentAccountsAndAppliesCurrentHouseholdScope() throws Exception {
        LocalDate today = HouseholdService.today();
        LocalDate start = today.minusMonths(3);
        YearMonth firstPeriod = YearMonth.from(start);
        YearMonth secondPeriod = firstPeriod.plusMonths(1);
        try (var connection = dataSource.getConnection()) {
            var db = new BillingSql(connection);
            long adminId = staff(db, "portal-admin", "CAP_TAI_KHOAN");
            long operatorId = staff(db, "portal-operator", "NGHIEP_VU");
            long residentA = resident(db, "Cư dân Alpha", "TEST-A-SECRET");
            long residentB = resident(db, "Cư dân Beta", "TEST-B-SECRET");
            long dormant = resident(db, "Cư dân hết hiệu lực", "TEST-OLD-SECRET");
            long expired = resident(db, "Cư dân hết hạn kích hoạt", "TEST-EXPIRE-SECRET");
            long roomA = households.createApartment("AP-A", null, null, BigDecimal.valueOf(75), start);
            long roomB = households.createApartment("AP-B", null, null, BigDecimal.valueOf(50), start);
            long homeA = households.createHousehold("PORTAL-A", roomA, residentA, start, null, operatorId);
            long homeB = households.createHousehold("PORTAL-B", roomB, residentB, start, null, operatorId);
            households.addMember(homeA, dormant, "Thành viên thử", start, operatorId);
            long roomC = households.createApartment("AP-C", null, null, BigDecimal.valueOf(60), start);
            households.createHousehold("PORTAL-C", roomC, expired, start, null, operatorId);
            long membershipA = membership(db, residentA);
            long membershipB = membership(db, residentB);
            long dormantMembership = membership(db, dormant);
            long expiredMembership = membership(db, expired);

            long first = period(db, firstPeriod);
            long second = period(db, secondPeriod);
            long annualPeriod = db.insert("INSERT INTO ky_thu(loai_ky, nam, thang) VALUES ('NAM', ?, 0)",
                    firstPeriod.getYear());
            long management = fee(db, "PO-QL", "Quản lý Alpha", "THANG", start);
            long utilities = fee(db, "PO-DV", "Dịch vụ Alpha", "THANG", start);
            long parking = fee(db, "PO-XE", "Gửi xe Alpha", "THANG", start);
            long cancelled = fee(db, "PO-HUY", "Phiếu hủy Alpha", "THANG", start);
            long annual = fee(db, "PO-NAM", "Phí năm Alpha", "NAM", start);
            long beta = fee(db, "PO-B", "Chỉ hộ Beta", "THANG", start);
            long aLate = slip(db, homeA, first, management, 525000, "CHUA_THU", today.minusDays(1));
            long aPaid = slip(db, homeA, first, utilities, 750000, "DA_THU", today.minusDays(1));
            slip(db, homeA, second, parking, 70000, "CHUA_THU", today.plusDays(2));
            long aCancelled = slip(db, homeA, second, cancelled, 654321, "DA_HUY", today.minusDays(1));
            slip(db, homeA, annualPeriod, annual, 164000, "CHUA_THU", today.plusDays(2));
            long bBill = slip(db, homeB, first, beta, 822000, "CHUA_THU", today.plusDays(2));
            db.execute("""
                    INSERT INTO thanh_toan_phieu VALUES (?, 750000, ?, ?, UTC_TIMESTAMP(3))
                    """, aPaid, today, operatorId);

            var admin = login("portal-admin", "/");
            var operator = login("portal-operator", "/");
            mvc.perform(get("/dang-ky")).andExpect(content().string(not(containsString("name=\"username\""))));
            for (String group : java.util.List.of("CU_DAN","KY_THUAT_VIEN")) {
                mvc.perform(post("/dang-ky").with(csrf()).param("group", group).param("displayName", "Test")
                        .param("email", "test@example.test")).andExpect(status().isOk())
                        .andExpect(content().string(containsString("Số định danh phải có")));
            }
            long requestA = request(db, "resident-alpha", residentA);
            long requestB = request(db, "resident-beta", residentB);
            mvc.perform(get("/cu-tru/tai-khoan-cu-dan/" + requestA + "/duyet").session(operator).param("q", "TEST-A-SECRET"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Cư dân Alpha")))
                    .andExpect(content().string(containsString("PORTAL-A")))
                    .andExpect(content().string(containsString("name=\"membershipId\"")))
                    .andExpect(content().string(containsString("value=\"" + membershipA + "\"")))
                    .andExpect(content().string(not(containsString("Cư dân Beta"))));
            mvc.perform(post("/cu-tru/tai-khoan-cu-dan/" + requestA + "/duyet").session(admin).with(csrf())
                            .param("membershipId", Long.toString(membershipA))).andExpect(status().isForbidden());
            mvc.perform(post("/cu-tru/tai-khoan-cu-dan/" + requestA + "/duyet").session(operator)
                            .param("membershipId", Long.toString(membershipA))).andExpect(status().isForbidden());
            mvc.perform(post("/tai-khoan/" + requestA + "/duyet").session(admin).with(csrf()).param("username","aaa"))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/tai-khoan").session(admin)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("resident-alpha"))));
            mvc.perform(get("/cu-tru/tai-khoan-cu-dan").session(operator)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("resident-alpha")))
                    .andExpect(content().string(not(containsString("Duyệt vào Ban quản lý"))));
            invalidIssue(operator, requestA, membershipB, "Số định danh không khớp");
            String codeA = issue(operator, requestA, membershipA);
            String codeB = issue(operator, requestB, membershipB);
            long staffRequest = request(db, "pending-staff", residentB, "BAN_QUAN_LY");
            mvc.perform(post("/cu-tru/tai-khoan-cu-dan/" + staffRequest + "/tu-choi")
                    .session(operator).with(csrf()).param("reason", "Sai nhóm")).andExpect(status().isForbidden());
            mvc.perform(post("/tai-khoan/" + staffRequest + "/duyet").session(admin).with(csrf()).param("username","pending-staff"))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("activation-code")));
            assertThat(db.rows("SELECT quyen FROM tai_khoan WHERE yeu_cau_id=? AND nhan_khau_id IS NULL",
                    row -> row.getString(1), staffRequest)).containsExactly("NGHIEP_VU");
            assertThat(db.rows("SELECT quyen, trang_thai, nhan_khau_id FROM tai_khoan WHERE yeu_cau_id=?",
                    row -> row.getString(1) + ":" + row.getString(2) + ":" + row.getLong(3), requestA))
                    .containsExactly("RESIDENT:CHO_KICH_HOAT:" + residentA);
            invalidIssue(operator, requestA, membershipA, "Yêu cầu đã được xử lý");
            long duplicate = request(db, "duplicate-resident", residentA);
            invalidIssue(operator, duplicate, membershipA, "Nhân khẩu đã được cấp tài khoản");
            long duplicateName = request(db, "existing-login", dormant);
            staff(db, "existing-login", "NGHIEP_VU");
            invalidIssue(operator, duplicateName, dormantMembership, "Tên đăng nhập đã được sử dụng");

            long stale = request(db, "stale-resident", dormant);
            households.removeMember(homeA, dormantMembership, today, operatorId);
            invalidIssue(operator, stale, dormantMembership, "Liên kết hộ đã thay đổi hoặc hết hiệu lực");
            households.addMember(homeB, dormant, "Thành viên chuyển hộ", today, operatorId);
            invalidIssue(operator, stale, dormantMembership, "Liên kết hộ đã thay đổi hoặc hết hiệu lực");
            for (long failedRequest : new long[]{duplicate, duplicateName, stale}) {
                assertThat(db.rows("SELECT trang_thai FROM yeu_cau_dang_ky WHERE id=?",
                        row -> row.getString(1), failedRequest)).containsExactly("CHO_DUYET");
                assertThat(db.rows("SELECT id FROM tai_khoan WHERE yeu_cau_id=?", row -> row.getLong(1), failedRequest)).isEmpty();
            }

            long expiredRequest = request(db, "expired-resident", expired);
            String expiredCode = issue(operator, expiredRequest, expiredMembership);
            db.execute("UPDATE tai_khoan SET tao_luc = UTC_TIMESTAMP(3) - INTERVAL 25 HOUR WHERE yeu_cau_id=?",
                    expiredRequest);
            activation("expired-resident", expiredCode, false);
            activation("resident-alpha", codeA, true);
            activation("resident-beta", codeB, true);
            activation("resident-alpha", codeA, false);
            var sessionA = login("resident-alpha", "/cu-dan");
            var sessionB = login("resident-beta", "/cu-dan");
            mvc.perform(get(HOME)).andExpect(redirectedUrlPattern("**/dang-nhap"));
            mvc.perform(get(HOME).session(operator)).andExpect(status().isForbidden());
            mvc.perform(get(HOME).session(admin)).andExpect(status().isForbidden());
            mvc.perform(get("/dang-nhap").session(sessionA)).andExpect(redirectedUrl("/cu-dan"));
            verifyParking(db, sessionA, sessionB, operator, homeA, operatorId, today);
            verifySupport(db, sessionA, sessionB, operator);
            sessionA = verifyResidentProfile(db, sessionA, residentA);

            mvc.perform(get(HOME).session(sessionA).param("ho", "PORTAL-B"))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("AP-A")))
                    .andExpect(content().string(containsString("Cư dân Alpha")))
                    .andExpect(content().string(not(containsString("TEST-A-SECRET"))))
                    .andExpect(content().string(not(containsString("Cư dân hết hiệu lực"))));
            mvc.perform(get(HOME).session(sessionB)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("AP-B")))
                    .andExpect(content().string(not(containsString("Cư dân Alpha"))));

            mvc.perform(get(BILLS).session(sessionA).param("ho", "PORTAL-B"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Quá hạn")))
                    .andExpect(content().string(containsString("Đã thu")))
                    .andExpect(content().string(containsString("Đã hủy")))
                    .andExpect(content().string(containsString("Chưa thu")))
                    .andExpect(content().string(not(containsString("654.321"))))
                    .andExpect(content().string(not(containsString("Chỉ hộ Beta"))));
            mvc.perform(get(BILLS).session(sessionA).param("ky", firstPeriod.toString()).param("trangThai", "DA_THU"))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Dịch vụ Alpha")))
                    .andExpect(content().string(not(containsString("Quản lý Alpha"))));
            mvc.perform(get(BILLS).session(sessionA).param("ky", Integer.toString(firstPeriod.getYear())))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Phí năm Alpha")))
                    .andExpect(content().string(not(containsString("Dịch vụ Alpha"))));
            mvc.perform(get(BILLS).session(sessionA).param("ky", "2026-13")).andExpect(status().isBadRequest());
            mvc.perform(get(BILLS).session(sessionA).param("trangThai", "INVALID")).andExpect(status().isBadRequest());
            mvc.perform(get(BILLS).session(sessionB)).andExpect(content().string(containsString("Chỉ hộ Beta")))
                    .andExpect(content().string(not(containsString("Quản lý Alpha"))));
            mvc.perform(get(BILLS).session(sessionB).param("ky", secondPeriod.toString()))
                    .andExpect(content().string(containsString("Chưa có phiếu phù hợp")));
            mvc.perform(get(BILLS + "/" + aPaid).session(sessionA))
                    .andExpect(content().string(containsString("750.000")))
                    .andExpect(content().string(not(containsString("Nội bộ không hiển thị"))));
            mvc.perform(get(BILLS + "/" + aPaid + "/bien-lai/PT-" + aPaid).session(sessionA))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("750.000")));
            mvc.perform(get(BILLS + "/" + aCancelled).session(sessionA))
                    .andExpect(content().string(containsString("Đã hủy")))
                    .andExpect(content().string(not(containsString("654.321"))));
            mvc.perform(get(BILLS + "/" + bBill).session(sessionA)).andExpect(status().isNotFound());
            mvc.perform(get(BILLS + "/" + Long.MAX_VALUE).session(sessionA)).andExpect(status().isNotFound());
            mvc.perform(get(BILLS + "/" + aLate).session(sessionB)).andExpect(status().isNotFound());

            for (String internal : new String[]{"/", "/cu-tru", "/api/cu-tru/nhan-khau", "/api/cu-tru/ho-khau",
                    "/khoan-thu", "/khoan-thu/thiet-lap", "/thu-phi", "/thu-phi/" + aLate, "/thong-ke",
                    "/tai-khoan", "/ca-nhan", "/js/resident-picker.js"}) {
                mvc.perform(get(internal).session(sessionA)).andExpect(status().isForbidden());
            }
            for (String write : new String[]{"/khoan-thu/sinh-phieu", "/cu-tru/nhan-khau",
                    "/thu-phi/" + aLate + "/thu", "/thu-phi/" + aLate + "/sua",
                    "/thu-phi/" + aLate + "/huy", BILLS}) {
                mvc.perform(post(write).session(sessionA).with(csrf())).andExpect(status().isForbidden());
            }

            long partial = verifyPayment(db, sessionA, sessionB, operator, admin, homeA, operatorId, today);
            verifyFunds(db, sessionA, sessionB, operator, admin, homeA, operatorId, today);
            households.move(homeA, null, today, operatorId);
            households.move(homeB, roomA, today, operatorId);
            mvc.perform(get(HOME).session(sessionA)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("Vui lòng liên hệ Ban quản lý")))
                    .andExpect(content().string(not(containsString("PORTAL-A"))));
            mvc.perform(get(BILLS).session(sessionA)).andExpect(content().string(containsString("Vui lòng liên hệ Ban quản lý")))
                    .andExpect(content().string(not(containsString("Quản lý Alpha"))));
            mvc.perform(get(BILLS + "/" + aLate).session(sessionA)).andExpect(status().isNotFound());
            mvc.perform(declare(sessionA, partial, "1000")).andExpect(status().isNotFound());
            mvc.perform(get(HOME).session(sessionB)).andExpect(content().string(containsString("AP-A")));
            mvc.perform(get(BILLS + "/" + aLate).session(sessionB)).andExpect(status().isNotFound());
            mvc.perform(get(BILLS + "/" + bBill).session(sessionB)).andExpect(status().isOk());
            db.execute("""
                    INSERT INTO thanh_vien_ho(ho_khau_id, nhan_khau_id, vai_tro, tu_ngay)
                    VALUES (?, ?, 'THANH_VIEN', ?)
                    """, homeA, residentB, today);
            mvc.perform(get(BILLS).session(sessionB))
                    .andExpect(content().string(containsString("Vui lòng liên hệ Ban quản lý")))
                    .andExpect(content().string(not(containsString("Chỉ hộ Beta"))));
            mvc.perform(get(BILLS + "/" + bBill).session(sessionB)).andExpect(status().isNotFound());

            mvc.perform(post("/tai-khoan/" + adminId + "/khoa").session(admin).with(csrf()).param("locked", "true"))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attributeExists("error"));
            String lock = "/tai-khoan/" + operatorId + "/khoa";
            mvc.perform(post(lock).session(admin).with(csrf()).param("locked", "true"))
                    .andExpect(redirectedUrl("/tai-khoan"));
            mvc.perform(get("/").session(operator)).andExpect(redirectedUrl("/dang-nhap?daThoat"));
            mvc.perform(post(lock).session(admin).with(csrf()).param("locked", "false"))
                    .andExpect(redirectedUrl("/tai-khoan"));
            login("portal-operator", "/");
        }
    }

    private void verifyFunds(BillingSql db, MockHttpSession a, MockHttpSession b, MockHttpSession manager,
                             MockHttpSession admin, long home, long operator, LocalDate day) throws Exception {
        long fund = db.insert("""
                INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                VALUES ('PORTAL-QUY','Quỹ thử','TU_NGUYEN','DOT','THUC_GOP',?)
                """, day);
        long batch = db.insert("INSERT INTO ky_thu(loai_ky,ma_dot) VALUES ('DOT','TEST-GOP')");
        db.execute("""
                INSERT INTO dot_dong_gop(ky_thu_id,loai_khoan_thu_id,ten_dot,ngay_mo,ngay_ket_thuc,
                        muc_goi_y,trang_thai,tao_boi_id,tao_luc) VALUES (?,?,'Đợt thử',?,?,50000,'MO',?,UTC_TIMESTAMP(3))
                """, batch, fund, day, day, operator);
        String page = "/cu-dan/dong-gop";
        String send = page + "/" + batch + "/gui";
        String queue = "/thu-phi/nop-tien";
        mvc.perform(get(page).session(a)).andExpect(status().isOk()).andExpect(content().string(containsString("TEST-GOP")));
        mvc.perform(post(send).session(a).with(csrf()).param("method","CHUYEN_KHOAN").param("amount","50000"))
                .andExpect(redirectedUrlPattern(page + "?draft=*"));
        long id = db.rows("SELECT id FROM yeu_cau_gop_quy WHERE trang_thai='NHAP'", r -> r.getLong(1)).get(0);
        String ref = db.rows("SELECT ma_tham_chieu FROM yeu_cau_gop_quy WHERE id=?", r -> r.getString(1), id).get(0);
        mvc.perform(get(page).session(a).param("draft", Long.toString(id))).andExpect(content().string(containsString(ref)));
        mvc.perform(get(page + "/" + id + "/qr.png").session(b)).andExpect(status().isNotFound());
        mvc.perform(get(page + "/" + id + "/qr.png").session(a)).andExpect(status().isOk());
        mvc.perform(post(send).session(a).with(csrf()).param("method","CHUYEN_KHOAN").param("amount","50000")
                .param("reference",ref).param("content","Góp tự nguyện")).andExpect(redirectedUrl(page));
        mvc.perform(get(queue).session(manager)).andExpect(content().string(containsString("Góp tự nguyện")));
        mvc.perform(post(page + "/" + id + "/huy").session(b).with(csrf())).andExpect(redirectedUrl(page));
        mvc.perform(post(send).session(a).with(csrf()).param("method","TIEN_MAT").param("amount","50000"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attributeExists("error"));
        assertThat(db.rows("SELECT id FROM dong_gop WHERE dot_id=?", r -> r.getLong(1), batch)).isEmpty();
        String review = queue + "/dong-gop/" + id;
        mvc.perform(post(review).session(admin).with(csrf()).param("decision","approve")).andExpect(status().isForbidden());
        db.execute("UPDATE dot_dong_gop SET trang_thai='DONG' WHERE ky_thu_id=?", batch);
        mvc.perform(post(review).session(manager).with(csrf()).param("decision","approve"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash().attributeExists("error"));
        assertThat(db.rows("SELECT id FROM dong_gop WHERE dot_id=?", r -> r.getLong(1), batch)).isEmpty();
        db.execute("UPDATE dot_dong_gop SET trang_thai='MO' WHERE ky_thu_id=?", batch);
        for (int repeat=0; repeat<2; repeat++) {
            mvc.perform(post(review).session(manager).with(csrf()).param("decision","approve")).andExpect(redirectedUrl(queue));
        }
        assertThat(db.rows("SELECT so_tien FROM dong_gop WHERE dot_id=? AND ho_khau_id=?",
                r -> r.getLong(1), batch, home)).containsExactly(50000L);
        mvc.perform(get(page).session(a)).andExpect(content().string(containsString("Biên lai DG-")));
        mvc.perform(get("/cu-dan/thong-bao").session(a)).andExpect(content().string(containsString("Góp quỹ GQ-")));
    }

    private long verifyPayment(BillingSql db, MockHttpSession a, MockHttpSession b, MockHttpSession operator,
                               MockHttpSession admin, long home, long operatorId, LocalDate today) throws Exception {
        var month = YearMonth.from(today).minusMonths(8);
        long period = period(db, month);
        long fee = fee(db, "PO-PARTIAL", "Phí thử nộp một phần", "THANG", today.minusYears(1));
        long bill = slip(db, home, period, fee, 100000, "CHUA_THU", today.minusDays(1));
        long cancelled = slip(db, home, period,
                fee(db, "PO-PART-HUY", "Phí thử hủy", "THANG", today.minusYears(1)),
                80000, "DA_HUY", today.plusDays(2));
        long utilityFee = db.insert("""
                INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
                VALUES ('PO-PART-HO', 'Thu hộ thử', 'THU_HO', 'THANG', 'THONG_BAO', ?)
                """, today.minusYears(1));
        long utility = slip(db, home, period, utilityFee, 80000, "CHUA_THU", today.plusDays(2));
        var detail = BILLS + "/" + bill;
        var queue = "/thu-phi/nop-tien";

        mvc.perform(get(detail).session(a)).andExpect(content().string(containsString("Khai báo nộp tiền")));
        mvc.perform(post(detail + "/nop-tien").session(a).param("amount", "30000"))
                .andExpect(status().isForbidden());
        mvc.perform(declare(b, bill, "30000")).andExpect(status().isNotFound());
        mvc.perform(declare(a, bill, "0")).andExpect(redirectedUrl(detail));
        mvc.perform(declare(a, bill, "1.5")).andExpect(redirectedUrl(detail));
        mvc.perform(declare(a, bill, "100001")).andExpect(redirectedUrl(detail));
        mvc.perform(declare(a, cancelled, "30000")).andExpect(redirectedUrl(BILLS + "/" + cancelled));
        assertThat(db.rows("SELECT id FROM giao_dich_nop_tien", r -> r.getLong(1))).isEmpty();
        String reference = verifyTransferDraft(db, a, b, bill, utility, cancelled);
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(declareTransfer(a, bill, "30000", reference)).andExpect(redirectedUrl(detail));
        }
        assertThat(db.rows("SELECT ma_vietqr FROM giao_dich_nop_tien", r -> r.getString(1))).containsExactly(reference);
        long id = db.rows("SELECT id FROM giao_dich_nop_tien WHERE phieu_thu_id = ?", r -> r.getLong(1), bill).get(0);
        mvc.perform(get(detail).session(a)).andExpect(content().string(containsString("NT-" + id)))
                .andExpect(content().string(containsString(reference)))
                .andExpect(content().string(containsString("Chờ duyệt")));
        assertThat(db.rows("SELECT noi_dung_chuyen_khoan FROM giao_dich_nop_tien WHERE id=?",
                r -> r.getString(1), id)).containsExactly((String) null);
        mvc.perform(declare(a, utility, "30000")).andExpect(redirectedUrl(BILLS + "/" + utility));
        var slips = new PaymentSlips(dataSource);
        long utilityId = slips.paymentHistory(utility).get(0).id();
        assertThat(slips.find(utility,today).orElseThrow().pending()).isTrue();
        assertThat(slips.find(utility,today).orElseThrow().remainingAmount()).isEqualByComparingTo("80000");
        var lockedActions = new PaymentActions(dataSource);
        assertThatThrownBy(() -> lockedActions.cancel(utility, "Thử", operatorId)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> lockedActions.edit(utility, BigDecimal.TEN, today, null, "Thử", operatorId))
                .isInstanceOf(IllegalStateException.class);
        mvc.perform(post(BILLS + "/" + utility + "/nop-tien/" + utilityId + "/huy").session(a).with(csrf()))
                .andExpect(redirectedUrl(BILLS + "/" + utility));
        assertThat(slips.paymentHistory(utility).get(0).status()).isEqualTo(PaymentDeclarations.Status.DA_HUY);
        mvc.perform(get(queue).session(admin)).andExpect(status().isForbidden());
        mvc.perform(get(queue).session(a)).andExpect(status().isForbidden());
        mvc.perform(get(queue).session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("NT-" + id)))
                .andExpect(content().string(containsString("name=\"decision\" value=\"approve\">Duyệt</button>")))
                .andExpect(content().string(containsString("Mã tham chiếu <code>" + reference + "</code>")))
                .andExpect(content().string(not(containsString("Nội dung chuyển khoản"))));
        // Simulate content saved by the previous portal: it remains readable on both sides.
        db.execute("UPDATE giao_dich_nop_tien SET noi_dung_chuyen_khoan=? WHERE id=?", TRANSFER_CONTENT, id);
        mvc.perform(get(detail).session(a)).andExpect(status().isOk())
                .andExpect(content().string(containsString(TRANSFER_CONTENT)));
        mvc.perform(get(queue).session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Nội dung chuyển khoản <span class=\"portal-text\">"
                        + TRANSFER_CONTENT + "</span>")));
        mvc.perform(get(detail + "/qr-demo/" + reference + ".png").session(a)).andExpect(status().isNotFound());
        mvc.perform(post(queue + "/" + id).session(admin).with(csrf()).param("decision", "approve"))
                .andExpect(status().isForbidden());
        mvc.perform(post(queue + "/" + id).session(operator).param("decision", "approve"))
                .andExpect(status().isForbidden());
        String receipt = detail + "/bien-lai/NT-" + id;
        mvc.perform(get(receipt).session(a)).andExpect(status().isNotFound());
        assertPaymentTotals(slips, month, today, "0", "100000", "100000");
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(queue + "/" + id).session(operator).with(csrf()).param("decision", "approve"))
                    .andExpect(redirectedUrl(queue));
        }
        mvc.perform(get(receipt).session(a)).andExpect(status().isOk())
                .andExpect(content().string(containsString("30.000")))
                .andExpect(content().string(containsString("NT-" + id)));
        mvc.perform(get(receipt).session(b)).andExpect(status().isNotFound());
        mvc.perform(get(detail + "/bien-lai/PT-" + bill).session(a)).andExpect(status().isNotFound());
        mvc.perform(get("/thu-phi/" + bill + "/bien-lai/NT-" + id).session(operator)).andExpect(status().isOk());
        assertPaymentTotals(slips, month, today, "30000", "70000", "70000");
        assertThat(slips.households(month,"PORTAL-A")).singleElement().satisfies(total -> {
            assertThat(total.due()).isEqualByComparingTo("180000");
            assertThat(total.received()).isEqualByComparingTo("30000");
            assertThat(total.percent()).isEqualByComparingTo("16.67");
        });
        mvc.perform(get("/thu-phi").session(operator).param("ky",month.toString()))
                .andExpect(content().string(containsString("16,67%")));
        mvc.perform(get("/thu-phi").session(operator).param("ky",month.toString()).param("ho","PORTAL-A"))
                .andExpect(content().string(containsString("/thu-phi/" + bill + "#bien-lai")))
                .andExpect(content().string(not(containsString("Thu/xử lý"))));
        assertThat(slips.find(bill, today)).hasValueSatisfying(item -> {
            assertThat(item.status()).isEqualTo(PaymentSlips.Status.QUA_HAN);
            assertThat(item.paidAmount()).isEqualByComparingTo("30000");
            assertThat(item.remainingAmount()).isEqualByComparingTo("70000");
        });
        mvc.perform(get(detail).session(a)).andExpect(content().string(containsString(receipt)));
        mvc.perform(get(detail).session(a)).andExpect(content().string(containsString("70.000")))
                .andExpect(content().string(containsString("Đã thu")));
        mvc.perform(get("/thu-phi").session(operator).param("ky", month.toString()).param("trangThai", "CO_TIEN_THU"))
                .andExpect(content().string(containsString("Phí thử nộp một phần")));
        mvc.perform(get("/thu-phi/doi-soat").session(operator).param("ky", month.toString()))
                .andExpect(content().string(containsString("30.000")));
        mvc.perform(declare(a, bill, "70001")).andExpect(redirectedUrl(detail));
        var actions = new PaymentActions(dataSource);
        assertThatThrownBy(() -> actions.cancel(bill, "Đã thu", operatorId)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> actions.edit(bill, BigDecimal.valueOf(29000), today, null, "Đã thu", operatorId))
                .isInstanceOf(IllegalArgumentException.class);
        mvc.perform(post("/thu-phi/" + bill + "/thu").session(operator).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(declare(a, bill, "70000")).andExpect(redirectedUrl(detail));
        long balance = slips.paymentHistory(bill).get(0).id();
        mvc.perform(post(queue + "/" + balance).session(operator).with(csrf()).param("decision", "approve"))
                .andExpect(redirectedUrl(queue));
        assertPaymentTotals(slips, month, today, "100000", "0", "0");
        String balanceReference = slips.paymentHistory(bill).get(0).reference();
        assertThat(balanceReference).startsWith("NT-").isNotEqualTo("NT-" + id);
        mvc.perform(get(detail + "/bien-lai/" + balanceReference).session(a)).andExpect(status().isOk())
                .andExpect(content().string(containsString("70.000")));
        mvc.perform(get(receipt).session(a)).andExpect(content().string(containsString("30.000")));
        assertThat(slips.paymentHistory(bill)).extracting(PaymentDeclarations.Entry::amount)
                .containsExactly(BigDecimal.valueOf(70000), BigDecimal.valueOf(30000));
        mvc.perform(get("/thu-phi/" + bill).session(operator))
                .andExpect(content().string(containsString("70.000")));

        long otherPeriod = period(db, month.minusMonths(1));
        long raceBill = slip(db, home, otherPeriod, fee, 100000, "CHUA_THU", today.plusDays(1));
        long account = db.rows("SELECT id FROM tai_khoan WHERE ten_dang_nhap = 'resident-alpha'", r -> r.getLong(1)).get(0);
        var declarations = new PaymentDeclarations(dataSource);
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        java.util.concurrent.Callable<Boolean> submit = () -> {
            gate.await();
            try {
                declarations.submit(account, today, raceBill, BigDecimal.valueOf(70000), "TIEN_MAT", null);
                return true;
            } catch (IllegalStateException pending) {
                assertThat(pending).hasMessageContaining("chờ duyệt");
                return false;
            }
        };
        try {
            var firstTry = pool.submit(submit);
            var retry = pool.submit(submit);
            gate.countDown();
            assertThat(java.util.List.of(firstTry.get(15, TimeUnit.SECONDS), retry.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true,false);
        } finally {
            pool.shutdownNow();
        }
        assertThat(slips.paymentHistory(raceBill)).hasSize(1);
        long first = slips.paymentHistory(raceBill).get(0).id();
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var one = executor.submit(() -> tryReview(declarations, first, operatorId, today, start));
            var two = executor.submit(() -> tryReview(declarations, first, operatorId, today, start));
            start.countDown();
            assertThat(java.util.List.of(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        } finally {
            executor.shutdownNow();
        }
        declarations.submit(account, today, raceBill, BigDecimal.valueOf(10000), "TIEN_MAT", null);
        var entries = slips.paymentHistory(raceBill);
        assertThat(entries).extracting(PaymentDeclarations.Entry::status)
                .containsExactlyInAnyOrder(PaymentDeclarations.Status.DA_DUYET, PaymentDeclarations.Status.CHO_DUYET);
        long pending = entries.stream().filter(e -> e.status() == PaymentDeclarations.Status.CHO_DUYET).findFirst().orElseThrow().id();
        mvc.perform(post(queue + "/" + pending).session(operator).with(csrf()).param("decision", "reject"))
                .andExpect(redirectedUrl(queue));
        assertThat(slips.paymentHistory(raceBill)).anyMatch(e -> e.id() == pending
                && e.status() == PaymentDeclarations.Status.CHO_DUYET);
        mvc.perform(post(queue + "/" + pending).session(operator).with(csrf()).param("decision", "reject")
                        .param("reason", "Vượt số còn thiếu")).andExpect(redirectedUrl(queue));
        mvc.perform(get(BILLS + "/" + raceBill).session(a))
                .andExpect(content().string(containsString("Vượt số còn thiếu")));
        var remaining = slips.find(raceBill, today).orElseThrow().remainingAmount();
        long finalPayment = declarations.submit(account, today, raceBill, remaining, "TIEN_MAT", null);
        assertThat(declarations.review(finalPayment, operatorId, today, true, null)).isTrue();
        assertThat(slips.find(raceBill, today)).hasValueSatisfying(item -> {
            assertThat(item.status()).isEqualTo(PaymentSlips.Status.DA_THU);
            assertThat(item.paidAmount()).isEqualByComparingTo("100000");
        });
        return raceBill;
    }

    private String verifyTransferDraft(BillingSql db, MockHttpSession a, MockHttpSession b, long bill, long utility,
                                       long cancelled) throws Exception {
        String detail = BILLS + "/" + bill;
        mvc.perform(post(detail + "/qr-demo").session(a).param("amount", "30000").param("method", "CHUYEN_KHOAN"))
                .andExpect(status().isForbidden());
        mvc.perform(post(detail + "/nop-tien").session(a).with(csrf())
                        .param("amount", "30000").param("method", "CHUYEN_KHOAN"))
                .andExpect(redirectedUrl(detail));
        mvc.perform(prepareTransfer(b, bill, "30000")).andExpect(status().isNotFound());
        mvc.perform(prepareTransfer(a, bill, "100001")).andExpect(redirectedUrl(detail));
        mvc.perform(prepareTransfer(a, cancelled, "30000")).andExpect(redirectedUrl(BILLS + "/" + cancelled));
        assertThat(db.rows("SELECT ma_tham_chieu FROM yeu_cau_vietqr", r -> r.getString(1))).isEmpty();
        String location = mvc.perform(prepareTransfer(a, bill, "30000"))
                .andExpect(redirectedUrlPattern(detail + "?qrDemo=*")).andReturn().getResponse().getRedirectedUrl();
        String reference = location.substring(location.indexOf('=') + 1);
        assertThat(reference).matches("BM[0-9A-F]{20}");
        mvc.perform(prepareTransfer(a, bill, "40000"))
                .andExpect(redirectedUrlPattern(detail + "?qrDemo=*"));
        assertThat(db.rows("SELECT ma_tham_chieu FROM yeu_cau_vietqr", r -> r.getString(1)))
                .hasSize(2).contains(reference);
        assertThat(db.rows("SELECT id FROM giao_dich_nop_tien", r -> r.getLong(1))).isEmpty();
        mvc.perform(get(detail).session(a).param("qrDemo", reference))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BLUE-MOON")))
                .andExpect(content().string(not(containsString("name=\"transferContent\""))))
                .andExpect(content().string(containsString("Gửi yêu cầu xác nhận")))
                .andExpect(content().string(containsString("30.000 đ")))
                .andExpect(content().string(containsString(reference)));
        String imagePath = detail + "/qr-demo/" + reference + ".png";
        mvc.perform(get(imagePath).session(b)).andExpect(status().isNotFound());
        mvc.perform(get(BILLS + "/" + utility + "/qr-demo/" + reference + ".png").session(a))
                .andExpect(status().isNotFound());
        byte[] bytes = mvc.perform(get(imagePath).session(a)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andReturn().getResponse().getContentAsByteArray();
        var image = ImageIO.read(new ByteArrayInputStream(bytes));
        int width = image.getWidth(), height = image.getHeight();
        var pixels = new RGBLuminanceSource(width, height, image.getRGB(0, 0, width, height, null, 0, width));
        String payload = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(pixels))).getText();
        assertThat(payload).isEqualTo("BLUEMOON DEMO | KHONG THANH TOAN | " + reference + " | 30000 VND");
        db.execute("UPDATE yeu_cau_vietqr SET bin_ngan_hang = '123456' WHERE ma_tham_chieu = ?", reference);
        mvc.perform(get(imagePath).session(a)).andExpect(status().isNotFound());
        mvc.perform(declareTransfer(a, bill, "30000", reference)).andExpect(status().isNotFound());
        db.execute("UPDATE yeu_cau_vietqr SET bin_ngan_hang = '000000' WHERE ma_tham_chieu = ?", reference);
        mvc.perform(declareTransfer(a, bill, "29999", reference))
                .andExpect(redirectedUrl(location));
        mvc.perform(declareTransfer(b, bill, "30000", reference)).andExpect(status().isNotFound());
        assertThat(db.rows("SELECT id FROM giao_dich_nop_tien", r -> r.getLong(1))).isEmpty();
        return reference;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder prepareTransfer(
            MockHttpSession session, long slipId, String amount) {
        return post(BILLS + "/" + slipId + "/qr-demo").session(session).with(csrf())
                .param("method", "CHUYEN_KHOAN").param("amount", amount);
    }

    private static boolean tryReview(PaymentDeclarations declarations, long id, long operator, LocalDate today,
                                     CountDownLatch start) throws Exception {
        start.await();
        try {
            return declarations.review(id, operator, today, true, null);
        } catch (IllegalArgumentException overpayment) {
            assertThat(overpayment).hasMessage("Số tiền lớn hơn số còn phải thu.");
            return false;
        }
    }

    private static void assertPaymentTotals(PaymentSlips slips, YearMonth month, LocalDate today, String collected,
                                            String due, String overdue) throws Exception {
        var comparison = slips.compareMonth(month, today);
        var totals = comparison.totals();
        assertThat(totals.consistent() && totals.matches(comparison.listed())).isTrue();
        assertThat(totals.collected()).isEqualByComparingTo(collected);
        assertThat(totals.outstanding()).isEqualByComparingTo(due);
        assertThat(totals.overdue()).isEqualByComparingTo(overdue);
        assertThat(totals.onBehalfOutstanding()).isEqualByComparingTo("80000");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder declare(
            MockHttpSession session, long bill, String amount) {
        return post(BILLS + "/" + bill + "/nop-tien").session(session).with(csrf())
                .param("amount", amount).param("method", "TIEN_MAT");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder declareTransfer(
            MockHttpSession session, long bill, String amount, String reference) {
        return post(BILLS + "/" + bill + "/nop-tien").session(session).with(csrf())
                .param("amount", amount).param("method", "CHUYEN_KHOAN").param("reference", reference);
    }

    private MockHttpSession verifyResidentProfile(BillingSql db, MockHttpSession a, long resident) throws Exception {
        String profile = "/cu-dan/ho-so";
        String passwordPath = profile + "/doi-mat-khau";
        String replacement = "portal-updated-password";
        mvc.perform(get(profile).session(a)).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"" + passwordPath + "\"")));
        mvc.perform(post(profile + "/thong-tin").session(a).with(csrf())
                        .param("displayName", "Tên hiển thị mới").param("email", "updated@example.test")
                        .param("phone", "0900000000").param("quyen", "CAP_TAI_KHOAN").param("nhan_khau_id", "999"))
                .andExpect(redirectedUrl(profile));
        mvc.perform(get("/cu-dan").session(a)).andExpect(content().string(containsString("Tên hiển thị mới")));
        assertThat(db.rows("SELECT quyen,nhan_khau_id FROM tai_khoan WHERE ten_dang_nhap='resident-alpha'",
                r -> r.getString(1) + ":" + r.getLong(2))).containsExactly("RESIDENT:" + resident);
        assertThat(db.rows("SELECT ho_ten FROM nhan_khau WHERE id=?", r -> r.getString(1), resident))
                .containsExactly("Cư dân Alpha");
        assertThat(db.rows("SELECT email FROM tai_khoan WHERE ten_dang_nhap='resident-beta'", r -> r.getString(1)))
                .containsExactly("resident-beta@example.test");
        mvc.perform(post(passwordPath).session(a).with(csrf()).param("currentPassword", "incorrect-password")
                        .param("newPassword", replacement).param("confirmation", replacement))
                .andExpect(content().string(containsString("Mật khẩu hiện tại không đúng")));
        mvc.perform(post(passwordPath).session(a).with(csrf()).param("currentPassword", PASSWORD)
                        .param("newPassword", replacement).param("confirmation", PASSWORD))
                .andExpect(content().string(containsString("xác nhận chưa khớp")));
        mvc.perform(post(passwordPath).session(a).with(csrf()).param("currentPassword", PASSWORD)
                        .param("newPassword", replacement).param("confirmation", replacement))
                .andExpect(redirectedUrl(profile));
        mvc.perform(post("/dang-nhap").with(csrf()).param("username", "resident-alpha").param("password", PASSWORD))
                .andExpect(redirectedUrl("/dang-nhap?loi"));
        return (MockHttpSession) mvc.perform(post("/dang-nhap").with(csrf())
                        .param("username", "resident-alpha").param("password", replacement))
                .andExpect(redirectedUrl("/cu-dan")).andReturn().getRequest().getSession(false);
    }

    private void verifySupport(BillingSql db, MockHttpSession a, MockHttpSession b, MockHttpSession operator)
            throws Exception {
        String form = "/cu-dan/phan-anh";
        String inbox = "/cu-dan/thong-bao";
        long technician = staff(db, "test-technician", "KY_THUAT_VIEN");
        var techSession = login("test-technician", "/ky-thuat/cong-viec");
        mvc.perform(post(form).session(a).with(csrf()).param("kind", "KHAC").param("text", "Cửa <b>hỏng</b>"))
                .andExpect(redirectedUrl(form));
        long id = db.rows("SELECT id FROM phan_anh_cu_dan", r -> r.getLong(1)).get(0);
        mvc.perform(get("/cu-tru/phan-anh").session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("feedbackId=" + id)));
        mvc.perform(get(form).session(a)).andExpect(content().string(containsString("&lt;b&gt;")));
        mvc.perform(get(form).session(b).param("id", Long.toString(id))).andExpect(status().isNotFound());
        String review = "/cu-tru/phan-anh/" + id + "/xu-ly";
        mvc.perform(post(review).session(operator).with(csrf()).param("kind", "KY_THUAT").param("state", "DANG_XU_LY"))
                .andExpect(flash().attributeExists("success"));
        String jobs = "/thiet-bi/cong-viec";
        mvc.perform(get(jobs + "/them").session(operator).param("feedbackId", Long.toString(id)))
                .andExpect(content().string(containsString("Kỹ thuật / Dịch vụ")));
        var start = LocalDateTime.of(HouseholdService.today(), java.time.LocalTime.of(8, 0));
        mvc.perform(post(jobs).session(operator).with(csrf()).param("feedbackId", Long.toString(id))
                        .param("technicianId", Long.toString(technician)).param("description", "Kiểm tra cửa")
                        .param("start", start.toString()).param("end", start.plusHours(1).toString()))
                .andExpect(redirectedUrlPattern(jobs + "/*"));
        long jobId = db.rows("SELECT id FROM cong_viec_bao_tri WHERE phan_anh_id=?", row -> row.getLong(1), id).get(0);
        String task = "/ky-thuat/cong-viec/" + jobId;
        mvc.perform(get(task).session(a)).andExpect(status().isForbidden());
        mvc.perform(get(task).session(techSession)).andExpect(content().string(containsString("Kiểm tra cửa")));
        mvc.perform(post(task + "/bat-dau").session(techSession).with(csrf()).param("version", "0"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(task + "/hoan-thanh").session(techSession).with(csrf()).param("version", "1")
                        .param("result", "Đã thay bản lề"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(get(form).session(a).param("id", Long.toString(id)))
                .andExpect(content().string(containsString("chờ ban quản lý phản hồi")))
                .andExpect(content().string(not(containsString("Đã thay bản lề"))));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(review).session(operator).with(csrf())
                            .param("state", "DA_XU_LY").param("response", "Đã sửa cửa"))
                    .andExpect(redirectedUrl("/cu-tru/phan-anh"));
        }
        var notices = db.rows("SELECT id FROM thong_bao_cu_dan WHERE loai='PHAN_ANH'", r -> r.getLong(1));
        assertThat(notices).hasSize(1);
        assertThat(db.rows("SELECT COUNT(*) FROM thong_bao_cu_dan WHERE loai='GUI_XE'", r -> r.getInt(1)))
                .containsExactly(2);
        mvc.perform(get(inbox).session(a)).andExpect(content().string(containsString("/cu-dan/phan-anh?id=" + id)));
        mvc.perform(get(form).session(a).param("id", Long.toString(id)))
                .andExpect(content().string(containsString("Đã sửa cửa")));
        mvc.perform(get(inbox).session(b)).andExpect(content().string(containsString("Chưa có thông báo")));
        String mark = inbox + "/" + notices.get(0) + "/doc";
        mvc.perform(post(mark).session(b).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post(mark).session(a).with(csrf())).andExpect(redirectedUrl(inbox));
        assertThat(db.rows("SELECT COUNT(*) FROM thong_bao_cu_dan WHERE id=? AND da_doc_luc IS NOT NULL",
                r -> r.getInt(1), notices.get(0))).containsExactly(1);
    }

    private void verifyParking(BillingSql db, MockHttpSession a, MockHttpSession b, MockHttpSession operator,
                               long home, long operatorId, LocalDate today) throws Exception {
        long type = db.insert("INSERT INTO loai_xe(ma_loai,ten) VALUES ('MAY','Xe máy')");
        db.execute("INSERT INTO don_gia_gui_xe(loai_xe_id,gia_thang,tu_ngay) VALUES (?,70000,?)", type, today.minusMonths(1));
        db.execute("""
                INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                VALUES ('XE','Gửi xe','BAT_BUOC','THANG','GUI_XE',?)
                """, today.minusMonths(1));
        String page = "/cu-dan/gui-xe";
        String queue = "/cu-tru/yeu-cau-gui-xe";
        mvc.perform(post(page).session(a).param("plate", "30A-TEST")).andExpect(status().isForbidden());
        for (String plate : new String[]{"30A-TEST", "30A-TEST", "30B-DENY"}) {
            mvc.perform(post(page).session(a).with(csrf()).param("plate", plate).param("type", Long.toString(type))
                    .param("start", today.toString())).andExpect(redirectedUrl(page));
        }
        var ids = db.rows("SELECT id FROM yeu_cau_gui_xe ORDER BY id", r -> r.getLong(1));
        mvc.perform(get(page).session(b)).andExpect(content().string(not(containsString("30A-TEST"))));
        mvc.perform(get(queue).session(a)).andExpect(status().isForbidden());
        mvc.perform(get(queue).session(operator)).andExpect(status().isOk())
                .andExpect(content().string(containsString("30A-TEST")));
        var charges = new MonthlyCharges(dataSource, new ObjectMapper());
        assertThat(charges.previewMonthly(YearMonth.from(today), "XE")).isEmpty();
        var reviews = new ParkingRequests(dataSource, new ParkingRegistrations(dataSource));
        var start = new CountDownLatch(1);
        var executor = Executors.newFixedThreadPool(2);
        try {
            java.util.concurrent.Callable<Boolean> approve = () -> {
                start.await();
                try {
                    reviews.review(ids.get(0), operatorId, today, today, null);
                    return true;
                } catch (IllegalStateException duplicate) {
                    assertThat(duplicate).hasMessage("Yêu cầu đã xử lý hoặc không tồn tại.");
                    return false;
                }
            };
            var one = executor.submit(approve);
            var two = executor.submit(approve);
            start.countDown();
            assertThat(java.util.List.of(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        } finally {
            executor.shutdownNow();
        }
        for (long id : new long[]{ids.get(0), ids.get(0), ids.get(1)}) {
            mvc.perform(post(queue + "/" + id + "/duyet").session(operator).with(csrf())
                    .param("start", today.toString())).andExpect(redirectedUrl(queue));
        }
        mvc.perform(post(queue + "/" + ids.get(2) + "/tu-choi").session(operator).with(csrf())
                .param("reason", "Thiếu giấy tờ")).andExpect(redirectedUrl(queue));
        mvc.perform(get(page).session(a)).andExpect(content().string(containsString("Thiếu giấy tờ")));
        mvc.perform(get("/cu-dan").session(a)).andExpect(content().string(containsString("30A-TEST")));
        assertThat(db.rows("SELECT trang_thai FROM yeu_cau_gui_xe ORDER BY id", r -> r.getString(1)))
                .containsExactly("DA_DUYET", "CHO_DUYET", "TU_CHOI");
        assertThat(db.rows("SELECT ho_khau_id FROM dang_ky_gui_xe", r -> r.getLong(1))).containsExactly(home);
        assertThat(charges.generate(YearMonth.from(today), "XE", operatorId).items()).singleElement()
                .satisfies(item -> assertThat(item.amount()).isEqualByComparingTo("70000"));
    }

    private MockHttpSession login(String username, String target) throws Exception {
        return (MockHttpSession) mvc.perform(post("/dang-nhap").with(csrf())
                        .param("username", username).param("password", PASSWORD))
                .andExpect(redirectedUrl(target)).andReturn().getRequest().getSession(false);
    }

    private final java.util.Map<Long,String> logins = new java.util.HashMap<>();

    private long request(BillingSql db, String username, long residentId) throws Exception {
        return request(db, username, residentId, "CU_DAN");
    }

    private long request(BillingSql db, String username, long residentId, String group) throws Exception {
        String identity = group.equals("CU_DAN") ? db.rows("SELECT so_dinh_danh FROM nhan_khau WHERE id=?",
                r -> r.getString(1), residentId).get(0) : "";
        mvc.perform(post("/dang-ky").with(csrf()).param("group", group).param("identityNumber",identity)
                        .param("username", "ignored").param("displayName", username)
                        .param("email", username + "@example.test")
                        .param("role", "RESIDENT").param("residentId", Long.toString(residentId)))
                .andExpect(redirectedUrl("/dang-ky?daGui"));
        assertThat(db.rows("SELECT id FROM tai_khoan WHERE ten_dang_nhap=?", row -> row.getLong(1), username)).isEmpty();
        long request = db.rows("SELECT id FROM yeu_cau_dang_ky WHERE ho_ten=? AND ten_dang_nhap IS NULL",
                row -> row.getLong(1), username).get(0);
        logins.put(request, username);
        return request;
    }

    private String issue(MockHttpSession manager, long request, long membership) throws Exception {
        String view = approval(manager, request, membership).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        var matcher = ACTIVATION.matcher(view);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private void invalidIssue(MockHttpSession manager, long request, long membership, String message) throws Exception {
        approval(manager, request, membership).andExpect(content().string(containsString(message)))
                .andExpect(content().string(not(containsString("class=\"activation-code\""))));
    }

    private org.springframework.test.web.servlet.ResultActions approval(MockHttpSession manager, long request, long membership)
            throws Exception {
        return mvc.perform(post("/cu-tru/tai-khoan-cu-dan/" + request + "/duyet").session(manager).with(csrf())
                .param("username",logins.get(request)).param("membershipId", Long.toString(membership))).andExpect(status().isOk());
    }

    private void activation(String username, String code, boolean success) throws Exception {
        var result = mvc.perform(post("/kich-hoat").with(csrf()).param("username", username).param("code", code)
                .param("password", PASSWORD).param("confirmation", PASSWORD));
        if (success) result.andExpect(redirectedUrl("/dang-nhap?daKichHoat"));
        else result.andExpect(status().isOk()).andExpect(content().string(containsString("không hợp lệ hoặc đã hết hạn")));
    }

    private static long staff(BillingSql db, String name, String role) throws Exception {
        return db.insert("""
                INSERT INTO tai_khoan(ten_dang_nhap, mat_khau_bam, quyen, trang_thai, ho_ten, tao_luc)
                VALUES (?, ?, ?, 'HOAT_DONG', ?, UTC_TIMESTAMP(3))
                """, name, new BCryptPasswordEncoder(4).encode(PASSWORD), role, name);
    }

    private static long resident(BillingSql db, String name, String identity) throws Exception {
        return db.insert("INSERT INTO nhan_khau (ho_ten, so_dinh_danh, dien_thoai, ghi_chu) VALUES (?, ?, '0987650000', 'Nội bộ')",
                name, identity);
    }

    private static long period(BillingSql db, YearMonth month) throws Exception {
        return db.insert("INSERT INTO ky_thu(loai_ky, nam, thang) VALUES ('THANG', ?, ?)", month.getYear(), month.getMonthValue());
    }

    private static long membership(BillingSql db, long resident) throws Exception {
        return db.rows("SELECT id FROM thanh_vien_ho WHERE nhan_khau_id=?", row -> row.getLong(1), resident).get(0);
    }

    private static long fee(BillingSql db, String code, String name, String cycle, LocalDate start) throws Exception {
        return db.insert("""
                INSERT INTO loai_khoan_thu (ma_loai, ten, nhom, chu_ky, cach_tinh, tu_ngay)
                VALUES (?, ?, 'BAT_BUOC', ?, 'CO_DINH', ?)
                """, code, name, cycle, start);
    }

    private static long slip(BillingSql db, long home, long period, long fee, long amount, String state, LocalDate due)
            throws Exception {
        return db.insert("""
                INSERT INTO phieu_thu (ho_khau_id, loai_khoan_thu_id, ky_thu_id, so_tien_goc, so_tien_hien_hanh,
                                      can_cu_goc, han_nop, trang_thai, ghi_chu, tao_luc)
                VALUES (?, ?, ?, ?, ?, JSON_OBJECT('internal', 'Nội bộ không hiển thị'), ?, ?,
                        'Nội bộ không hiển thị', UTC_TIMESTAMP(3))
                """, home, fee, period, amount, amount, due, state);
    }

    @Configuration(proxyBeanMethods = false)
    @Profile("resident-portal-test")
    @EnableAutoConfiguration
    @Import({SecurityConfiguration.class, PublicAccountController.class, WorkspaceController.class,
            MaintenanceController.class, MaintenanceService.class,
            vn.edu.hust.it3180.bluemoon.web.ResidentContributionController.class,
            vn.edu.hust.it3180.bluemoon.payment.ContributionRequests.class, ResidentPortalController.class, ResidentPortal.class, HouseholdService.class, PaymentSlips.class,
            ParkingRegistrations.class, ParkingRequests.class, ParkingRequestReviewController.class,
            ResidentFeedback.class, ResidentNotifications.class, ResidentSupportController.class,
            PersonalAccountController.class, ResidentNavigation.class, PaymentDeclarations.class,
            PaymentDeclarationReviewController.class, PaymentController.class, PaymentActions.class, Contributions.class})
    static class TrialConfig {
        @Bean
        DataSource dataSource() {
            var flyway = Flyway.configure().dataSource(System.getenv("RESIDENT_PORTAL_TEST_DB_URL"),
                    System.getenv("RESIDENT_PORTAL_TEST_DB_USER"), System.getenv("RESIDENT_PORTAL_TEST_DB_PASSWORD")).load();
            flyway.migrate();
            return flyway.getConfiguration().getDataSource();
        }

        @Bean
        AccountService accountService(DataSource source) {
            return new AccountService(source);
        }
    }
}
