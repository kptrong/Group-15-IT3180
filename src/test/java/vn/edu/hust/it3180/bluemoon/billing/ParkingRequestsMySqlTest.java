package vn.edu.hust.it3180.bluemoon.billing;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;
import vn.edu.hust.it3180.bluemoon.web.ParkingController;
import vn.edu.hust.it3180.bluemoon.web.ParkingRequestReviewController;
import vn.edu.hust.it3180.bluemoon.web.ResidentNavigation;
import vn.edu.hust.it3180.bluemoon.web.ResidentPortalController;
import vn.edu.hust.it3180.bluemoon.web.SecurityConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Uses a dedicated, disposable MySQL schema; never points at the application database. */
@EnabledIfEnvironmentVariable(named = "PARKING_REQUEST_TEST_DB_URL", matches = "jdbc:mysql:.*")
@SpringBootTest(classes = ParkingRequestsMySqlTest.TrialConfig.class)
@AutoConfigureMockMvc
@ActiveProfiles("parking-request-test")
class ParkingRequestsMySqlTest {
    private static final String PAGE = "/cu-dan/gui-xe";
    private static final String QUEUE = "/cu-tru/yeu-cau-gui-xe";
    @Autowired DataSource source;
    @Autowired MockMvc mvc;
    @Autowired ParkingRequests requests;
    @Autowired ParkingRegistrations parking;
    @Autowired HouseholdService households;
    LocalDate today;
    String suffix;
    long residentA, residentB, homeA, homeB, accountA, accountB, operator, otherManager, admin, type;

    @BeforeEach
    void fixture() throws Exception {
        today = HouseholdService.today();
        suffix = UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        long[] ids = write(db -> {
            long a = db.insert("INSERT INTO nhan_khau(ho_ten) VALUES (?)", "Người gửi A " + suffix);
            long b = db.insert("INSERT INTO nhan_khau(ho_ten) VALUES (?)", "Người gửi B " + suffix);
            long staff = account(db, "staff-" + suffix, "NGHIEP_VU", null);
            long manager = account(db, "manager-" + suffix, "NGHIEP_VU", null);
            long registrar = account(db, "admin-" + suffix, "CAP_TAI_KHOAN", null);
            long aa = account(db, "a-" + suffix, "RESIDENT", a);
            long ab = account(db, "b-" + suffix, "RESIDENT", b);
            long vehicleType = db.insert("INSERT INTO loai_xe(ma_loai,ten) VALUES (?, 'Xe máy')", "M-" + suffix);
            return new long[]{a, b, staff, manager, aa, ab, vehicleType, registrar};
        });
        residentA = ids[0]; residentB = ids[1]; operator = ids[2]; otherManager = ids[3]; admin = ids[7];
        accountA = ids[4]; accountB = ids[5]; type = ids[6];
        LocalDate since = today.minusMonths(3);
        long roomA = households.createApartment("A-" + suffix, null, null, BigDecimal.valueOf(50), since);
        long roomB = households.createApartment("B-" + suffix, null, null, BigDecimal.valueOf(50), since);
        homeA = households.createHousehold("A-" + suffix, roomA, residentA, since, null, otherManager);
        homeB = households.createHousehold("B-" + suffix, roomB, residentB, since, null, otherManager);
    }

    @Test
    void submissionUsesAuthenticatedIdentityAndHouseholdAndNeverCreatesARegistration() throws Exception {
        mvc.perform(post(PAGE).with(as(accountA, "RESIDENT")).with(csrf())
                        .param("plate", " 30a-" + suffix + " ").param("type", "" + type).param("start", today.toString())
                        .param("householdId", "" + homeB).param("residentId", "" + residentB).param("accountId", "" + accountB))
                .andExpect(redirectedUrl(PAGE)).andExpect(flash().attribute("success", containsString("Đã gửi yêu cầu GX-")));
        long id = requestId();
        assertThat(this.<List<String>>write(db -> db.rows("""
                SELECT CONCAT_WS(':',tai_khoan_id,ho_khau_id,nhan_khau_id,trang_thai)
                FROM yeu_cau_gui_xe WHERE id=?
                """, r -> r.getString(1), id)))
                .containsExactly(accountA + ":" + homeA + ":" + residentA + ":CHO_DUYET");
        assertThat(parking.search(suffix, null, null, null)).isEmpty();
        mvc.perform(get(PAGE).with(as(accountA, "RESIDENT")).param("id", "" + id))
                .andExpect(status().isOk()).andExpect(content().string(containsString("30A-" + suffix.toUpperCase())))
                .andExpect(content().string(containsString("Chờ duyệt")))
                .andExpect(content().string(containsString("name=\"_csrf\"")));
        mvc.perform(get(PAGE).with(as(accountB, "RESIDENT")).param("id", "" + id)).andExpect(status().isNotFound());
        mvc.perform(get(PAGE).with(as(accountB, "RESIDENT")).param("ho", "" + homeA))
                .andExpect(content().string(not(containsString("30A-" + suffix.toUpperCase()))));
        mvc.perform(get(QUEUE).with(as(operator, "NGHIEP_VU")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Người gửi A " + suffix)));
    }

    @Test
    void validatesInputsAndKeepsCsrfAndStaffAuthorization() throws Exception {
        for (String[] values : new String[][]{{"", "", ""}, {"30A-OK", "bad", today.toString()},
                {"30A-OK", "" + type, "2026-02-30"}, {"30A-OK", "" + type, ""},
                {"<bad>", "" + type, today.toString()}, {"30A-OK", "0", today.toString()}}) {
            mvc.perform(post(PAGE).with(as(accountA, "RESIDENT")).with(csrf())
                            .param("plate", values[0]).param("type", values[1]).param("start", values[2]))
                    .andExpect(redirectedUrl(PAGE)).andExpect(flash().attributeExists("error", "parkingForm"));
        }
        assertThat(requests.forResident(accountA, today, 100, null)).isEmpty();
        mvc.perform(post(PAGE).with(as(accountA, "RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(get(QUEUE)).andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(get(QUEUE).with(as(accountA, "RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(post(QUEUE + "/1/duyet").with(as(accountA, "RESIDENT")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(QUEUE + "/1/tu-choi").with(as(accountB, "RESIDENT")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(QUEUE + "/1/duyet").with(as(operator, "NGHIEP_VU"))).andExpect(status().isForbidden());
        mvc.perform(post(QUEUE + "/1/tu-choi").with(as(admin, "CAP_TAI_KHOAN"))).andExpect(status().isForbidden());
        mvc.perform(post(PAGE).with(as(operator, "NGHIEP_VU")).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(QUEUE + "/1/duyet").with(as(operator, "NGHIEP_VU")).with(csrf()).param("start", "bad"))
                .andExpect(redirectedUrl(QUEUE)).andExpect(flash().attribute("error", containsString("ngày bắt đầu thực tế")));
        mvc.perform(get(QUEUE).with(as(admin, "CAP_TAI_KHOAN"))).andExpect(status().isForbidden());
    }

    @Test
    void rejectsWithRequiredReasonAndShowsResultWithoutCreatingARegistration() throws Exception {
        long id = submit("DENIED");
        for (String reason : new String[]{"", "  ", "x".repeat(256)}) {
            mvc.perform(post(QUEUE + "/" + id + "/tu-choi").with(as(operator, "NGHIEP_VU")).with(csrf())
                            .param("reason", reason)).andExpect(flash().attributeExists("error"));
            assertPending(id);
        }
        mvc.perform(post(QUEUE + "/" + id + "/tu-choi").with(as(operator, "NGHIEP_VU")).with(csrf())
                        .param("reason", "  Thiếu giấy tờ <xe>  ")).andExpect(flash().attributeExists("success"));
        var item = requests.forResident(accountA, today, 1, id).get(0);
        assertThat(item.status()).isEqualTo("TU_CHOI");
        assertThat(item.reason()).isEqualTo("Thiếu giấy tờ <xe>");
        assertThat(item.start()).isNull();
        assertThat(item.reviewedAt()).isNotNull();
        mvc.perform(get(PAGE).with(as(accountA, "RESIDENT"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Thiếu giấy tờ &lt;xe&gt;")));
        assertThatThrownBy(() -> requests.review(id, otherManager, today, today, null)).isInstanceOf(IllegalStateException.class);
        assertThat(parking.search(plate("DENIED"), null, null, null)).isEmpty();
    }

    @Test
    void approvalRecordsActualDateAndAuditAndCannotBeRepeated() throws Exception {
        long id = submit("APPROVE");
        LocalDate actual = today.plusDays(8);
        mvc.perform(post(QUEUE + "/" + id + "/duyet").with(as(operator, "NGHIEP_VU")).with(csrf())
                        .param("start", actual.toString())).andExpect(flash().attributeExists("success"));
        var item = requests.forResident(accountA, today, 1, id).get(0);
        assertThat(item.status()).isEqualTo("DA_DUYET");
        assertThat(item.start()).isEqualTo(actual);
        assertThat(item.reviewedAt()).isNotNull();
        assertThat(this.<List<Long>>write(db -> db.rows("SELECT xu_ly_boi FROM yeu_cau_gui_xe WHERE id=? AND dang_ky_id IS NOT NULL",
                r -> r.getLong(1), id))).containsExactly(operator);
        assertThatThrownBy(() -> requests.review(id, otherManager, today, actual, null)).isInstanceOf(IllegalStateException.class);
        assertThat(parking.search(plate("APPROVE"), null, null, null)).hasSize(1);
        mvc.perform(get(PAGE).with(as(accountA, "RESIDENT")))
                .andExpect(content().string(containsString("Bắt đầu gửi " + actual.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")))));
    }

    @Test
    void departedResidentCannotReadSubmitOrBeApprovedAndRelinkedIdentityCannotApproveOldRequest() throws Exception {
        long id = submit("LEFT");
        long replacement = write(db -> db.insert("INSERT INTO nhan_khau(ho_ten) VALUES ('Nhân khẩu thay thế')"));
        households.addMember(homeA, replacement, "Thành viên", today.minusDays(2), otherManager);
        write(db -> { db.execute("UPDATE tai_khoan SET nhan_khau_id=? WHERE id=?", replacement, accountA); return null; });
        assertThatThrownBy(() -> requests.review(id, operator, today, today, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("liên kết nhân khẩu đã thay đổi");
        write(db -> {
            db.execute("UPDATE tai_khoan SET nhan_khau_id=? WHERE id=?", residentA, accountA);
            db.execute("UPDATE thanh_vien_ho SET den_ngay=? WHERE nhan_khau_id=?", today, residentA);
            return null;
        });
        mvc.perform(get(PAGE).with(as(accountA, "RESIDENT"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Vui lòng liên hệ Ban quản lý")))
                .andExpect(content().string(not(containsString(plate("LEFT")))));
        mvc.perform(get(PAGE).with(as(accountA, "RESIDENT")).param("id", "" + id)).andExpect(status().isNotFound());
        mvc.perform(post(PAGE).with(as(accountA, "RESIDENT")).with(csrf()).param("plate", plate("NEW"))
                        .param("type", "" + type).param("start", today.toString()))
                .andExpect(flash().attribute("error", containsString("Vui lòng liên hệ Ban quản lý")));
        assertThatThrownBy(() -> requests.review(id, operator, today, today, null))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("không còn thuộc hộ");
        assertPending(id);
        assertThat(parking.search(plate("LEFT"), null, null, null)).isEmpty();
    }

    @Test
    void failedRegistrationAndFailedStatusUpdateRollBackAllWritesAndAllowRetry() throws Exception {
        long id = submit("ROLLBACK");
        var failingParking = new ParkingRegistrations(source) {
            @Override
            long register(BillingSql db, String plate, Long home, Long vehicleType, LocalDate start, LocalDate end)
                    throws SQLException {
                super.register(db, plate, home, vehicleType, start, end);
                throw new SQLException("Injected registration failure after insert");
            }
        };
        var failingRequests = new ParkingRequests(source, failingParking);
        assertThatThrownBy(() -> failingRequests.review(id, operator, today, today, null))
                .isInstanceOf(SQLException.class).hasMessageContaining("Injected");
        assertPending(id);
        assertThat(this.<List<Long>>write(db -> db.rows("SELECT id FROM phuong_tien WHERE bien_so=?", r -> r.getLong(1), plate("ROLLBACK")))).isEmpty();
        assertThatThrownBy(() -> requests.review(id, Long.MAX_VALUE, today, today, null)).isInstanceOf(SQLException.class);
        assertPending(id);
        assertThat(parking.search(plate("ROLLBACK"), null, null, null)).isEmpty();
        assertThat(this.<List<Long>>write(db -> db.rows("SELECT id FROM thong_bao_cu_dan WHERE loai='GUI_XE' AND nguon_id=?",
                r -> r.getLong(1), id))).isEmpty();
        requests.review(id, operator, today, today, null);
        assertThat(parking.search(plate("ROLLBACK"), null, null, null)).hasSize(1);
    }

    @Test
    void concurrentStaffReviewCreatesExactlyOneRegistrationAndOneNotification() throws Exception {
        long id = submit("RACE");
        race(id, id, false);
        assertThat(parking.search(plate("RACE"), null, null, null)).hasSize(1);
        assertThat(this.<List<Long>>write(db -> db.rows("SELECT id FROM thong_bao_cu_dan WHERE loai='GUI_XE' AND nguon_id=?",
                r -> r.getLong(1), id))).hasSize(1);
    }

    @Test
    void concurrentConflictingRequestsAndDirectRegistrationKeepTheLosingRequestPending() throws Exception {
        long first = submit("CONFLICT");
        long second = requests.submit(accountB, today, plate("CONFLICT"), type, today);
        race(first, second, true);
        assertThat(parking.search(plate("CONFLICT"), null, null, null)).hasSize(1);
        assertThat(this.<List<String>>write(db -> db.rows("SELECT trang_thai FROM yeu_cau_gui_xe WHERE id IN (?,?) ORDER BY trang_thai",
                r -> r.getString(1), first, second))).containsExactly("CHO_DUYET", "DA_DUYET");
        long direct = submit("DIRECT");
        parking.register(plate("DIRECT"), homeB, type, today.minusDays(1), today);
        assertThatThrownBy(() -> requests.review(direct, operator, today, today, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("chồng");
        assertPending(direct);
        requests.review(direct, operator, today, today.plusDays(1), null);
        assertThat(parking.search(plate("DIRECT"), null, null, null)).hasSize(2);
        mvc.perform(post("/cu-tru/phuong-tien").with(as(operator, "NGHIEP_VU")).with(csrf())
                        .param("plate", plate("STAFF")).param("householdId", "" + homeA).param("typeId", "" + type)
                        .param("start", today.toString()).param("end", today.toString()))
                .andExpect(flash().attributeExists("success"));
        assertThat(parking.search(plate("STAFF"), null, null, null)).hasSize(1);
    }

    @Test
    void pendingAndRejectedRequestsNeverBillAndApprovedRegistrationUsesActualMonthAndKeepsExistingSlips() throws Exception {
        YearMonth month = YearMonth.from(today).plusMonths(2);
        LocalDate desired = month.minusMonths(1).atDay(5);
        LocalDate actual = month.atDay(7);
        write(db -> {
            db.execute("INSERT INTO don_gia_gui_xe(loai_xe_id,gia_thang,tu_ngay) VALUES (?,70000,?)", type, today.minusMonths(3));
            db.execute("""
                    INSERT INTO loai_khoan_thu(ma_loai,ten,nhom,chu_ky,cach_tinh,tu_ngay)
                    VALUES (?, 'Phí xe thử', 'BAT_BUOC','THANG','GUI_XE',?)
                    """, "XE-" + suffix.toUpperCase(java.util.Locale.ROOT), today.minusMonths(3));
            return null;
        });
        long id = requests.submit(accountA, today, plate("BILL"), type, desired);
        long rejected = submit("NOFEE");
        var charges = new MonthlyCharges(source, new ObjectMapper());
        String fee = "XE-" + suffix.toUpperCase(java.util.Locale.ROOT);
        assertThat(charges.generate(YearMonth.from(desired), fee, otherManager).items())
                .noneMatch(i -> i.household().equals("A-" + suffix));
        assertThat(charges.generate(month, fee, otherManager).items())
                .noneMatch(i -> i.household().equals("A-" + suffix));
        requests.review(rejected, operator, today, null, "Không đủ điều kiện");
        assertThat(parking.search(plate("NOFEE"), null, null, null)).isEmpty();
        requests.review(id, operator, today, actual, null);
        assertThat(charges.generate(YearMonth.from(desired), fee, otherManager).items())
                .noneMatch(i -> i.household().equals("A-" + suffix));
        var result = charges.generate(month, fee, otherManager);
        var bill = result.items().stream().filter(i -> i.household().equals("A-" + suffix)).findFirst().orElseThrow();
        assertThat(bill.amount()).isEqualByComparingTo("70000");
        assertThat(this.<List<String>>write(db -> db.rows("""
                SELECT CONCAT_WS(':',d.tu_ngay,c.bien_so_goc) FROM chi_tiet_phi_gui_xe c
                JOIN dang_ky_gui_xe d ON d.id=c.dang_ky_gui_xe_id
                JOIN yeu_cau_gui_xe q ON q.dang_ky_id=d.id WHERE q.id=? AND c.phieu_thu_id=?
                """, r -> r.getString(1), id, bill.id())))
                .containsExactly(actual + ":" + plate("BILL"));
        // A later approval in a period already billed must not rewrite the original slip.
        long late = submit("LATE");
        requests.review(late, otherManager, today, month.atDay(20), null);
        var rerun = charges.generate(month, fee, otherManager).items().stream()
                .filter(i -> i.household().equals("A-" + suffix)).findFirst().orElseThrow();
        assertThat(rerun.status()).isEqualTo("DA_CO");
        assertThat(rerun.id()).isEqualTo(bill.id());
        assertThat(rerun.amount()).isEqualByComparingTo("70000");
        assertThat(this.<List<Integer>>write(db -> db.rows("SELECT COUNT(*) FROM chi_tiet_phi_gui_xe WHERE phieu_thu_id=?",
                r -> r.getInt(1), bill.id()))).containsExactly(1);
        var next = charges.generate(month.plusMonths(1), fee, otherManager).items().stream()
                .filter(i -> i.household().equals("A-" + suffix)).findFirst().orElseThrow();
        assertThat(next.amount()).isEqualByComparingTo("140000");
    }

    private void race(long first, long second, boolean conflict) throws Exception {
        var start = new CountDownLatch(1);
        var ready = new CountDownLatch(2);
        var executor = Executors.newFixedThreadPool(2);
        try {
            var results = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 2; i++) {
                long id = i == 0 ? first : second;
                long actor = i == 0 ? operator : otherManager;
                results.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(15, TimeUnit.SECONDS)) throw new IllegalStateException("Timed out at barrier");
                    try {
                        requests.review(id, actor, today, today, null);
                        return true;
                    } catch (IllegalArgumentException | IllegalStateException expected) {
                        assertThat(expected).hasMessageContaining(conflict ? "chồng" : "đã xử lý");
                        return false;
                    }
                }));
            }
            assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(results.get(0).get(20, TimeUnit.SECONDS), results.get(1).get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
        } finally {
            start.countDown();
            executor.shutdownNow();
        }
    }


    @Test
    void cardsFollowTheApprovedRegistrationAndKeepLockedAndReplacedCards() throws Exception {
        long request = submit("CARD");
        requests.review(request, operator, today, today, null);
        var registration = parking.search(plate("CARD"), null, null, null).get(0);
        String path = "/cu-tru/phuong-tien/" + registration.id() + "/the";
        var staffUser = as(operator, "NGHIEP_VU");
        mvc.perform(get(path).with(staffUser)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Cấp thẻ")));
        mvc.perform(get(path).with(as(accountA, "RESIDENT"))).andExpect(status().isForbidden());
        mvc.perform(post(path).with(staffUser).param("cardId","0").param("action","CAP")).andExpect(status().isForbidden());
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId","0").param("action","CAP"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId","0").param("action","CAP"))
                .andExpect(flash().attributeExists("error"));
        long first = parking.history(registration.id()).latest().id();
        mvc.perform(get(path).with(staffUser)).andExpect(content().string(containsString("TX-" + first)));
        mvc.perform(get(PAGE).with(as(accountA,"RESIDENT"))).andExpect(content().string(containsString("TX-" + first)));
        mvc.perform(get(PAGE).with(as(accountB,"RESIDENT")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(plate("CARD")))));
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId",""+first).param("action","CAP_LAI"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId",""+first).param("action","KHOA")
                .param("reason","   ")).andExpect(flash().attributeExists("error"));
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId",""+first).param("action","KHOA")
                .param("reason","Mất thẻ")).andExpect(flash().attributeExists("success"));
        mvc.perform(get(path).with(staffUser)).andExpect(content().string(containsString("Cấp lại thẻ")));
        mvc.perform(get(PAGE).with(as(accountA,"RESIDENT"))).andExpect(content().string(containsString("Đã khóa")));
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId",""+first).param("action","CAP_LAI"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(path).with(staffUser).with(csrf()).param("cardId",""+first).param("action","KHOA")
                .param("reason","Form cũ")).andExpect(flash().attributeExists("error"));
        var cards = parking.history(registration.id()).cards();
        assertThat(cards).hasSize(2);
        assertThat(cards.get(1).replacedAt()).isNotNull();
        assertThat(cards.get(1).reason()).isEqualTo("Mất thẻ");
        assertThat(cards.get(0).lockedAt()).isNull();
        assertThat(parking.search(plate("CARD"),null,null,null)).singleElement().satisfies(r -> {
            assertThat(r.cardId()).isEqualTo(cards.get(0).id());
            assertThat(r.end()).isNull();
        });
        mvc.perform(get("/cu-tru/phuong-tien").with(staffUser).param("bienSo",plate("CARD")))
                .andExpect(content().string(containsString(path)));
        parking.stop(registration.id(),today);
        assertThat(parking.history(registration.id()).expired(today.plusDays(1))).isTrue();
    }

    private String plate(String label) { return (label + "-" + suffix).toUpperCase(java.util.Locale.ROOT); }
    private long submit(String label) throws SQLException { return requests.submit(accountA, today, plate(label), type, today); }
    private long requestId() throws SQLException {
        return write(db -> db.rows("SELECT id FROM yeu_cau_gui_xe WHERE tai_khoan_id=?", r -> r.getLong(1), accountA).get(0));
    }
    private void assertPending(long id) throws SQLException {
        assertThat(this.<List<String>>write(db -> db.rows("""
                SELECT trang_thai FROM yeu_cau_gui_xe WHERE id=? AND dang_ky_id IS NULL
                    AND xu_ly_boi IS NULL AND xu_ly_luc IS NULL AND ly_do IS NULL
                """, r -> r.getString(1), id))).containsExactly("CHO_DUYET");
    }
    private <T> T write(BillingSql.Work<T> work) throws SQLException { return BillingSql.transaction(source, work); }
    private static long account(BillingSql db, String name, String role, Long resident) throws SQLException {
        return db.insert("""
                INSERT INTO tai_khoan(ten_dang_nhap,mat_khau_bam,quyen,trang_thai,ho_ten,nhan_khau_id,tao_luc)
                VALUES (?, 'fixture', ?, 'HOAT_DONG', ?, ?, UTC_TIMESTAMP(3))
                """, name, role, name, resident);
    }
    private RequestPostProcessor as(long id, String role) {
        var identity = new AccountIdentity(id, "fixture", "Fixture", AccountIdentity.Role.valueOf(role));
        return authentication(UsernamePasswordAuthenticationToken.authenticated(identity, null,
                List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_" + role))));
    }

    @Configuration(proxyBeanMethods = false)
    @Profile("parking-request-test")
    @EnableAutoConfiguration
    @Import({SecurityConfiguration.class, ResidentPortalController.class, ResidentNavigation.class, ResidentPortal.class,
            ParkingRequests.class, ParkingRegistrations.class, ParkingRequestReviewController.class, ParkingController.class,
            HouseholdService.class, PaymentSlips.class, PaymentDeclarations.class, ResidentNotifications.class})
    static class TrialConfig {
        @Bean DataSource dataSource() {
            var flyway = Flyway.configure().dataSource(System.getenv("PARKING_REQUEST_TEST_DB_URL"),
                    System.getenv("PARKING_REQUEST_TEST_DB_USER"), System.getenv("PARKING_REQUEST_TEST_DB_PASSWORD")).load();
            flyway.migrate();
            return flyway.getConfiguration().getDataSource();
        }
        @Bean AccountService accountService(DataSource source) { return new AccountService(source); }
    }
}
