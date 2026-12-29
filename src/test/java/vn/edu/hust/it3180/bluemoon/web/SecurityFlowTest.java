package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.billing.MonthlyCharges;
import vn.edu.hust.it3180.bluemoon.billing.ScheduleSettings;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PublicAccountController.class, WorkspaceController.class, ResidentController.class, MonthlyChargeController.class, ScheduleController.class})
@Import(SecurityConfiguration.class)
class SecurityFlowTest {
    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accounts;

    @MockitoBean
    PaymentSlips slips;

    @MockitoBean
    ResidentService residents;

    @MockitoBean
    MonthlyCharges charges;

    @MockitoBean
    ScheduleSettings settings;

    @org.junit.jupiter.api.BeforeEach
    void residentPageDefaults() throws Exception {
        when(residents.search(org.mockito.ArgumentMatchers.anyString())).thenReturn(List.of());
        when(residents.households()).thenReturn(List.of());
    }

    @Test
    void operatorPreviewsMonthlyChargesBeforeGeneration() throws Exception {
        var session = loginAsOperator();
        String route = "/khoan-thu/sinh-phieu/xem-truoc";
        mvc.perform(get("/khoan-thu").session(session)).andExpect(content().string(containsString(route)));
        mvc.perform(post(route).session(session)).andExpect(status().isForbidden());
        when(charges.previewMonthly(YearMonth.of(2026, 12), "XE")).thenReturn(List.of(
                new MonthlyCharges.Item("BM-H01", "XE", null, "DU_KIEN", "29B1-000.05",
                        new BigDecimal("70000"), LocalDate.of(2026, 12, 31), null),
                new MonthlyCharges.Item("BM-H02", "XE", 15L, "DA_CO", "{}",
                        new BigDecimal("70000"), LocalDate.of(2026, 12, 31), "CHUA_THU"),
                new MonthlyCharges.Item("BM-H03", "XE", null, "THIEU_DU_LIEU", "Thiếu đơn giá xe")));
        mvc.perform(post(route).session(session).with(csrf()).param("month", "2026-12").param("feeCode", "xe"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Dự kiến tạo (1)")))
                .andExpect(content().string(containsString("70.000 đồng")))
                .andExpect(content().string(containsString("/thu-phi/15")))
                .andExpect(content().string(containsString("Thiếu đơn giá xe")))
                .andExpect(content().string(containsString("/khoan-thu?month=2026-12&amp;feeCode=XE")))
                .andExpect(content().string(containsString("action=\"/khoan-thu/sinh-phieu\"")));
    }

    @Test
    void operatorFiltersGenerationHistoryAndReopensIssues() throws Exception {
        String route = "/khoan-thu/lich-su-sinh-phieu";
        mvc.perform(get(route)).andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(get(route + "/42")).andExpect(redirectedUrlPattern("**/dang-nhap"));
        var session = loginAsOperator();
        var run = new MonthlyCharges.RunSummary(42, "2026-12",
                LocalDate.of(2026, 12, 10).atTime(9, 30), "LICH", "CO_LOI", 2, 1, 1);
        when(charges.history("2026-12")).thenReturn(List.of(run));
        when(charges.historyDetails(42)).thenReturn(Optional.of(new MonthlyCharges.RunIssues(run,
                List.of(new MonthlyCharges.Item("BM-H02", "XE", null, "LOI", "Cần đối soát hai phiếu.")))));
        mvc.perform(get(route).param("ky", "2026-12").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(route + "/42")))
                .andExpect(content().string(containsString("Theo lịch")))
                .andExpect(content().string(containsString("Cần xử lý 1")));
        mvc.perform(get(route + "/42").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("BM-H02")))
                .andExpect(content().string(containsString("Cần đối soát hai phiếu.")));
        mvc.perform(get(route + "/999").session(session)).andExpect(status().isNotFound());
    }

    @Test
    void operatorGeneratesMonthlyBillFromWorkspace() throws Exception {
        var session = loginAsOperator();
        String route = "/khoan-thu/sinh-phieu";
        when(charges.generationFeeChoices(false)).thenReturn(List.of(new MonthlyCharges.FeeChoice("QL", "Phí quản lý")));
        mvc.perform(get("/khoan-thu").session(session).param("month", "2026-12").param("feeCode", "QL"))
                .andExpect(content().string(containsString("class=\"workspace charge-workspace\"")))
                .andExpect(content().string(containsString("action=\"" + route + "\"")))
                .andExpect(content().string(containsString("id=\"charge-month\"")))
                .andExpect(content().string(containsString("label=\"Phí quản lý\"")))
                .andExpect(content().string(not(containsString("id=\"charge-year\""))))
                .andExpect(content().string(containsString("href=\"/khoan-thu/thiet-lap\"")));
        mvc.perform(post(route).session(session)).andExpect(status().isForbidden());
        var firstItem = new MonthlyCharges.Item("BM-H01", "QL", 1L, "TAO_MOI",
                "{\"ma_can\":\"302\",\"dien_tich_m2\":75.00,\"don_gia_vnd_m2\":7000,\"so_tien\":525000}",
                new BigDecimal("525000"), LocalDate.of(2026, 12, 31), "CHUA_THU");
        when(charges.generate(YearMonth.of(2026, 12), "QL", 1))
                .thenReturn(new MonthlyCharges.Result(1, List.of(firstItem)))
                .thenReturn(new MonthlyCharges.Result(2, List.of(new MonthlyCharges.Item("BM-H01", "QL", 1L, "DA_CO",
                        firstItem.detail(), new BigDecimal("525000"), LocalDate.of(2026, 12, 31), "CHUA_THU"))));
        mvc.perform(post(route).session(session).with(csrf()).param("month", "2026-12").param("feeCode", " ql "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tạo mới 1")))
                .andExpect(content().string(containsString("BM-H01")))
                .andExpect(content().string(containsString("525.000 đồng")))
                .andExpect(content().string(containsString("Hạn 2026-12-31")))
                .andExpect(content().string(containsString("Chưa thu")))
                .andExpect(content().string(containsString("/thu-phi/1")))
                .andExpect(content().string(containsString("/thu-phi?ky=2026-12")));
        mvc.perform(post(route).session(session).with(csrf()).param("month", "2026-12").param("feeCode", "QL"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã có 1")))
                .andExpect(content().string(containsString("Phiếu #1")));
    }

    @Test
    void operatorGeneratesAnnualBillFromWorkspace() throws Exception {
        var session = loginAsOperator();
        String route = "/khoan-thu/sinh-phieu-nam";
        when(charges.generationFeeChoices(true)).thenReturn(List.of(new MonthlyCharges.FeeChoice("PN", "Phí năm")));
        mvc.perform(get(route).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"" + route + "\"")))
                .andExpect(content().string(containsString("id=\"charge-year\"")))
                .andExpect(content().string(containsString("label=\"Phí năm\"")))
                .andExpect(content().string(not(containsString("id=\"charge-month\""))));
        mvc.perform(post(route).session(session)).andExpect(status().isForbidden());
        when(charges.generateAnnual(2026, "", 1)).thenReturn(new MonthlyCharges.Result(2, List.of()));
        mvc.perform(post(route).session(session).with(csrf()).param("year", "2026").param("annualFeeCode", ""))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Kết quả kỳ năm 2026")))
                .andExpect(content().string(containsString("Tạo mới 0")));
        mvc.perform(post(route).session(session).with(csrf()).param("year", "abc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Nhập năm hợp lệ")))
                .andExpect(content().string(containsString("id=\"charge-year\"")));
    }

    @Test
    void loginRendersWithCsrfToken() throws Exception {
        mvc.perform(get("/dang-nhap")).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\"")));
    }

    @Test
    void anonymousRequestsCannotOpenWorkspace() throws Exception {
        for (String route : new String[] {"/", "/cu-tru", "/khoan-thu", "/thong-ke", "/tai-khoan"}) {
            mvc.perform(get(route)).andExpect(redirectedUrlPattern("**/dang-nhap"));
        }
    }

    @Test
    void successfulLoginOpensAllWorkspaceSections() throws Exception {
        var session = loginAsOperator();

        for (String route : new String[] {"/", "/cu-tru", "/khoan-thu", "/thong-ke"}) {
            mvc.perform(get(route).session(session)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("action=\"/dang-xuat\"")));
        }
        mvc.perform(get("/tai-khoan").session(session)).andExpect(status().isForbidden());
    }

    @Test
    void adminConfiguresSchedulesAndReadsReportsWithoutOperationalAccess() throws Exception {
        var admin = new AccountIdentity(2, "admin", "Quản trị viên", AccountIdentity.Role.CAP_TAI_KHOAN);
        when(accounts.authenticate("admin", "fixture-password")).thenReturn(Optional.of(admin));
        var session = (MockHttpSession) mvc.perform(post("/dang-nhap").with(csrf())
                .param("username", "admin").param("password", "fixture-password"))
                .andExpect(redirectedUrl("/")).andReturn().getRequest().getSession(false);
        mvc.perform(get("/").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Quản lý tài khoản")))
                .andExpect(content().string(not(containsString("href=\"/cu-tru"))))
                .andExpect(content().string(not(containsString("href=\"/khoan-thu\""))));
        mvc.perform(get("/thong-ke").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đóng góp tự nguyện")));
        for (String path : List.of("/cu-tru", "/api/cu-tru/nhan-khau", "/cu-tru/tai-khoan-cu-dan",
                "/khoan-thu", "/khoan-thu/thiet-lap", "/thu-phi/nop-tien", "/thu-phi/dong-gop")) {
            mvc.perform(get(path).session(session)).andExpect(status().isForbidden());
        }
        for (String path : List.of("/cu-tru/ho-khau", "/cu-tru/phuong-tien", "/khoan-thu/sinh-phieu",
                "/thu-phi/1/thu", "/thu-phi/nop-tien/1", "/thu-phi/dong-gop", "/khoan-thu/thiet-lap/don-gia")) {
            mvc.perform(post(path).session(session).with(csrf())).andExpect(status().isForbidden());
        }
        when(settings.current()).thenReturn(new ScheduleSettings.Schedule(ScheduleSettings.Mode.DEFAULT,
                ScheduleSettings.Mode.OFF, true, false));
        mvc.perform(get("/cau-hinh").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"monthly\"")))
                .andExpect(content().string(containsString("name=\"annual\"")));
        mvc.perform(post("/cau-hinh").session(session)).andExpect(status().isForbidden());
        mvc.perform(post("/cau-hinh").session(session).with(csrf()).param("monthly", "ON").param("annual", "OFF"))
                .andExpect(redirectedUrl("/cau-hinh?daLuu"));
        verify(settings).save(admin, ScheduleSettings.Mode.ON, ScheduleSettings.Mode.OFF);
        verifyNoInteractions(charges);
    }

    @Test
    void managerCannotManageStaffOrSchedules() throws Exception {
        var session = loginAsOperator();
        mvc.perform(get("/cu-tru/tai-khoan-cu-dan").session(session)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Quản lý tài khoản"))));
        for (String path : List.of("/tai-khoan/3/duyet", "/tai-khoan/3/khoa", "/tai-khoan/3/phan-loai", "/cau-hinh")) {
            mvc.perform(post(path).session(session).with(csrf())).andExpect(status().isForbidden());
        }
        verifyNoInteractions(settings);
    }

    @Test
    void registrarCanOpenTheRejectionFormAndSubmitAReason() throws Exception {
        var registrar = new AccountIdentity(2, "admin", "Quản trị viên", AccountIdentity.Role.CAP_TAI_KHOAN);
        when(accounts.authenticate("admin", "fixture-password")).thenReturn(Optional.of(registrar));
        when(accounts.pendingRequests(registrar)).thenReturn(List.of(
                new AccountService.PendingRequest(42, "resident-test", "Người dùng thử", "test@example.test", null, "BAN_QUAN_LY")));
        var login = mvc.perform(post("/dang-nhap").with(csrf())
                        .param("username", "admin").param("password", "fixture-password"))
                .andExpect(redirectedUrl("/")).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);

        mvc.perform(get("/tai-khoan").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<details class=\"account-rejection\">")))
                .andExpect(content().string(containsString("action=\"/tai-khoan/42/duyet\"")))
                .andExpect(content().string(containsString("action=\"/tai-khoan/42/tu-choi\"")))
                .andExpect(content().string(containsString("for=\"reason-42\"")));
        mvc.perform(post("/tai-khoan/42/tu-choi").session(session).with(csrf()).param("reason", "Thiếu thông tin"))
                .andExpect(redirectedUrl("/tai-khoan?daTuChoi"));
        verify(accounts).reject(registrar, 42, "Thiếu thông tin");
    }

    @Test
    void overviewRendersSelectedMonthAndTotalsWithoutModuleCards() throws Exception {
        var session = loginAsOperator();
        var month = YearMonth.of(2026, 12);
        when(slips.populationAt(month.atDay(1))).thenReturn(new PaymentSlips.Population(8, 13));
        when(slips.reconcile(eq(month), any(LocalDate.class)))
                .thenReturn(new PaymentSlips.Reconciliation(month, 3,
                        new BigDecimal("525000"), new BigDecimal("750000"), BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO,
                        1, 1, 0, 1, 0, 0));

        mvc.perform(get("/").session(session).param("ky", "2026-12")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("class=\"report-toolbar\""))))
                .andExpect(content().string(not(containsString("Xem tổng quan"))))
                .andExpect(content().string(not(containsString("class=\"overview-grid\""))))
                .andExpect(content().string(not(containsString("id=\"report-month\""))))
                .andExpect(content().string(containsString("Tổng đã thu")))
                .andExpect(content().string(containsString("1 phiếu chưa thu đủ")))
                .andExpect(content().string(containsString("41%")))
                .andExpect(content().string(containsString("1.275.000 đồng phải thu")))
                .andExpect(content().string(containsString("Hộ gia đình")))
                .andExpect(content().string(containsString("<strong>8</strong>")))
                .andExpect(content().string(containsString("13 nhân khẩu đầu kỳ")))
                .andExpect(content().string(containsString("525.000 đồng")))
                .andExpect(content().string(containsString("750.000 đồng")))
                .andExpect(content().string(containsString("/thu-phi?ky=2026-12&amp;trangThai=CO_TIEN_THU")))
                .andExpect(content().string(containsString("/thu-phi?ky=2026-12&amp;trangThai=CON_PHAI_THU")));
    }

    @Test
    void reportIncludesUtilitiesAndHandlesEmptyMonths() throws Exception {
        var session = loginAsOperator();
        var month = YearMonth.of(2026, 12);
        var zero = BigDecimal.ZERO;
        when(slips.populationAt(any(LocalDate.class))).thenReturn(new PaymentSlips.Population(0, 0));
        when(slips.reconcile(eq(month), any(LocalDate.class))).thenReturn(new PaymentSlips.Reconciliation(month,
                4, new BigDecimal("450000"), new BigDecimal("1340000"), zero, new BigDecimal("320000"),
                new BigDecimal("450000"), new BigDecimal("1340000"), 1, 3, 0, 0, 0, 0));
        mvc.perform(get("/").session(session).param("ky", "2026-12")).andExpect(status().isOk())
                .andExpect(content().string(containsString("21%")))
                .andExpect(content().string(containsString("2.110.000 đồng phải thu")))
                .andExpect(content().string(containsString("1.660.000 đồng")))
                .andExpect(content().string(containsString("Gồm 320.000 đồng thu hộ")))
                .andExpect(content().string(containsString("/thu-phi?ky=2026-12&amp;trangThai=TONG_CON_PHAI_THU")));
        var empty = month.plusMonths(1);
        when(slips.reconcile(eq(empty), any(LocalDate.class))).thenReturn(new PaymentSlips.Reconciliation(empty,
                0, zero, zero, zero, zero, zero, zero, 0, 0, 0, 0, 0, 0));
        mvc.perform(get("/").session(session).param("ky", "2027-01")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Chưa phát sinh phí")));
    }

    @Test
    void reportingRejectsInvalidMonthsWithoutQueryingData() throws Exception {
        var session = loginAsOperator();
        for (String route : new String[] {"/", "/thong-ke"}) {
            for (String month : new String[] {"", "2026-13", "0999-12", "+02026-12"}) {
                mvc.perform(get(route).session(session).param("ky", month)).andExpect(status().isBadRequest())
                    .andExpect(content().string(containsString("Chọn kỳ phí theo định dạng YYYY-MM.")));
            }
        }
        verifyNoInteractions(slips);
    }

    @Test
    void overviewDefaultsToCurrentMonthAndStatisticsRetainsDetailedReport() throws Exception {
        var session = loginAsOperator();
        var month = YearMonth.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        var zero = BigDecimal.ZERO;
        when(slips.reconcile(eq(month), any(LocalDate.class))).thenReturn(new PaymentSlips.Reconciliation(month,
                2, new BigDecimal("525000"), new BigDecimal("750000"), zero, zero, zero, zero, 1, 1, 0, 0, 0, 0));
        when(slips.populationAt(month.atDay(1))).thenReturn(new PaymentSlips.Population(1, 3));
        mvc.perform(get("/").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("/thu-phi?ky=" + month + "&amp;trangThai=CO_TIEN_THU")))
                .andExpect(content().string(containsString("class=\"report-metrics\"")))
                .andExpect(content().string(containsString("525.000 đồng")));
        mvc.perform(get("/thong-ke").session(session).param("ky", month.toString())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Báo cáo thu phí theo kỳ")))
                .andExpect(content().string(containsString("525.000 đồng")))
                .andExpect(content().string(containsString("750.000 đồng")))
                .andExpect(content().string(containsString("/?ky=" + month)))
                .andExpect(content().string(not(containsString("aria-label=\"Báo cáo\""))))
                .andExpect(content().string(not(containsString("class=\"report-metrics\""))));
    }

    @Test
    void invalidCredentialsReturnToLogin() throws Exception {
        when(accounts.authenticate("operator", "incorrect")).thenReturn(Optional.empty());
        mvc.perform(post("/dang-nhap").with(csrf()).param("username", "operator").param("password", "incorrect"))
                .andExpect(redirectedUrl("/dang-nhap?loi"));
        mvc.perform(get("/")).andExpect(redirectedUrlPattern("**/dang-nhap"));
    }

    @Test
    void csrfProtectsPublicFormsAndLogout() throws Exception {
        for (String route : new String[] {"/dang-nhap", "/dang-ky", "/kich-hoat"}) {
            mvc.perform(post(route)).andExpect(status().isForbidden());
        }
        var session = loginAsOperator();
        mvc.perform(post("/dang-xuat").session(session)).andExpect(status().isForbidden());
        mvc.perform(get("/").session(session)).andExpect(status().isOk());
    }

    @Test
    void logoutInvalidatesSessionAndRedirectsToLogin() throws Exception {
        var session = loginAsOperator();
        mvc.perform(post("/dang-xuat").session(session).with(csrf()))
                .andExpect(redirectedUrl("/dang-nhap?daThoat"));
        assertThat(session.isInvalid()).isTrue();
        mvc.perform(get("/")).andExpect(redirectedUrlPattern("**/dang-nhap"));
    }

    private MockHttpSession loginAsOperator() throws Exception {
        var identity = new AccountIdentity(1, "operator", "Cán bộ nghiệp vụ", AccountIdentity.Role.NGHIEP_VU);
        when(accounts.authenticate("operator", "fixture-password")).thenReturn(Optional.of(identity));
        var result = mvc.perform(post("/dang-nhap").with(csrf())
                        .param("username", "operator").param("password", "fixture-password"))
                .andExpect(redirectedUrl("/")).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
