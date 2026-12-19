package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.payment.Contributions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentActions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PaymentController.class)
@Import(SecurityConfiguration.class)
class PaymentControllerTest {
    private static final AccountIdentity OPERATOR =
            new AccountIdentity(7, "operator", "Thu ngân", AccountIdentity.Role.NGHIEP_VU);
    private static final AccountIdentity ADMIN =
            new AccountIdentity(1, "admin", "Trưởng ban", AccountIdentity.Role.CAP_TAI_KHOAN);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accounts;

    @MockitoBean
    PaymentSlips slips;

    @MockitoBean
    PaymentActions actions;

    @MockitoBean
    Contributions contributions;

    @BeforeEach
    void defaults() throws Exception {
        when(slips.search(any(), any(LocalDate.class))).thenReturn(List.of());
        when(slips.find(eq(1L), any(LocalDate.class))).thenReturn(Optional.of(openSlip()));
        when(slips.history(anyLong())).thenReturn(List.of());
        when(contributions.batches()).thenReturn(List.of());
    }

    // ---- Tuần 1 ----

    @Test
    void anonymousUserIsSentToLogin() throws Exception {
        for (String route : new String[] {"/thu-phi", "/thu-phi/1", "/thu-phi/dong-gop", "/thu-phi/doi-soat",
                "/thu-phi/dong-gop/thong-ke"}) {
            mvc.perform(get(route)).andExpect(redirectedUrlPattern("**/dang-nhap"));
        }
        mvc.perform(post("/thu-phi/1/thu").with(csrf()).param("ngayThu", "2026-12-05"))
                .andExpect(redirectedUrlPattern("**/dang-nhap"));
        verify(actions, never()).confirm(anyLong(), any(), anyLong());
    }

    @Test
    void operatorSeesFilterFormAndNormalizedFilter() throws Exception {
        mvc.perform(get("/thu-phi").param("ho", " tv06-h01 ").param("ky", "2026-12").param("trangThai", "QUA_HAN")
                        .with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tra cứu phiếu thu")))
                .andExpect(content().string(containsString("name=\"trangThai\"")));
        verify(slips).search(eq(PaymentSlips.Filter.parse("TV06-H01", "2026-12", "QUA_HAN")), any(LocalDate.class));
    }

    @Test
    void feeTypeFilterIsPassedToSearchAndListedInForm() throws Exception {
        when(slips.feeTypes()).thenReturn(List.of(new PaymentSlips.FeeType("QL", "Phí quản lý")));
        mvc.perform(get("/thu-phi").param("ky", "2026-12").param("loai", "ql").with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("QL · Phí quản lý")));
        verify(slips).search(eq(PaymentSlips.Filter.parse(null, "2026-12", null, "QL")), any(LocalDate.class));
    }

    @Test
    void contributionStatsShowTotalsAndRejectReversedRange() throws Exception {
        var stats = new Contributions.Stats(new BigDecimal("175000"), 3, 2, List.of(), List.of("H02"),
                LocalDate.of(2026, 12, 31));
        when(contributions.stats(any(), any(LocalDate.class))).thenReturn(stats);
        mvc.perform(get("/thu-phi/dong-gop/thong-ke").param("dot", "5", "7").with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("175.000 đồng")))
                .andExpect(content().string(containsString("H02")));
        verify(contributions).stats(eq(Contributions.StatsFilter.parse(null, List.of(5L, 7L), null, null, null)),
                any(LocalDate.class));

        mvc.perform(get("/thu-phi/dong-gop/thong-ke").param("tu", "2026-12-31").param("den", "2026-12-01")
                        .with(as(OPERATOR)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("Ngày bắt đầu phải trước")));
    }

    @Test
    void invalidMonthReturnsBadRequestWithoutQuery() throws Exception {
        mvc.perform(get("/thu-phi").param("ky", "12-2026").with(as(OPERATOR)))
                .andExpect(status().isBadRequest())
                .andExpect(content().string(containsString("YYYY-MM")));
        verify(slips, never()).search(any(), any());
    }

    // ---- Tuần 2 ----

    @Test
    void operatorConfirmsCollectionWithOwnAccount() throws Exception {
        when(actions.confirm(1L, LocalDate.of(2026, 12, 5), 7L)).thenReturn(PaymentActions.ConfirmResult.DA_GHI_NHAN);
        mvc.perform(post("/thu-phi/1/thu").with(csrf()).with(as(OPERATOR)).param("ngayThu", "2026-12-05"))
                .andExpect(redirectedUrl("/thu-phi/1?daThu"));
        verify(actions).confirm(1L, LocalDate.of(2026, 12, 5), 7L);
    }

    @Test
    void repeatedConfirmationIsReportedNotRecorded() throws Exception {
        when(actions.confirm(eq(1L), any(), eq(7L))).thenReturn(PaymentActions.ConfirmResult.DA_THU_TRUOC_DO);
        mvc.perform(post("/thu-phi/1/thu").with(csrf()).with(as(OPERATOR)).param("ngayThu", "2026-12-05"))
                .andExpect(redirectedUrl("/thu-phi/1?daThuTruoc"));
    }

    @Test
    void confirmationWithoutCsrfIsRejected() throws Exception {
        mvc.perform(post("/thu-phi/1/thu").with(as(OPERATOR)).param("ngayThu", "2026-12-05"))
                .andExpect(status().isForbidden());
        verify(actions, never()).confirm(anyLong(), any(), anyLong());
    }

    @Test
    void cancelledSlipCannotBeCollected() throws Exception {
        when(actions.confirm(eq(1L), any(), anyLong())).thenThrow(new IllegalStateException("Phiếu đã hủy, không thể thu."));
        mvc.perform(post("/thu-phi/1/thu").with(csrf()).with(as(OPERATOR)).param("ngayThu", "2026-12-05"))
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("Phiếu đã hủy, không thể thu.")));
    }

    @Test
    void contributionIsRecordedForSelectedBatch() throws Exception {
        when(contributions.record(eq("tv06-h01"), eq(5L), eq(new BigDecimal("100000")), any(), eq(7L)))
                .thenReturn(Contributions.RecordResult.DA_GHI_NHAN);
        mvc.perform(post("/thu-phi/dong-gop").with(csrf()).with(as(OPERATOR))
                        .param("dot", "5").param("ho", "tv06-h01").param("soTien", "100.000")
                        .param("ngayNhan", "2026-12-03"))
                .andExpect(redirectedUrl("/thu-phi/dong-gop?dot=5&daGhi"));
    }

    // ---- Tuần 3 ----

    @Test
    void operatorWithoutAdjustRightCannotEditCancelOrFlag() throws Exception {
        mvc.perform(post("/thu-phi/1/huy").with(csrf()).with(as(OPERATOR)).param("lyDo", "Lập nhầm"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/thu-phi/1/sua").with(csrf()).with(as(OPERATOR)).param("soTien", "1")
                        .param("hanNop", "2026-12-31").param("lyDo", "x"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/thu-phi/1/sai-lech").with(csrf()).with(as(OPERATOR)).param("lyDo", "x"))
                .andExpect(status().isForbidden());
        verify(actions, never()).cancel(anyLong(), anyString(), anyLong());
        verify(actions, never()).edit(anyLong(), any(), any(), any(), any(), anyLong());
        verify(actions, never()).flagDiscrepancy(anyLong(), anyString(), anyLong());
    }

    @Test
    void operatorDoesNotSeeAdjustmentForms() throws Exception {
        mvc.perform(get("/thu-phi/1").with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Xác nhận đã thu")))
                .andExpect(content().string(not(containsString("Hủy phiếu</button>"))));
    }

    @Test
    void adminCancelsAndEditsWithReason() throws Exception {
        mvc.perform(post("/thu-phi/1/huy").with(csrf()).with(as(ADMIN)).param("lyDo", "Lập nhầm hộ"))
                .andExpect(redirectedUrl("/thu-phi/1?daHuy"));
        verify(actions).cancel(1L, "Lập nhầm hộ", 1L);

        mvc.perform(post("/thu-phi/1/sua").with(csrf()).with(as(ADMIN)).param("soTien", "550.000")
                        .param("hanNop", "2026-12-25").param("ghiChu", "").param("lyDo", "Đính chính"))
                .andExpect(redirectedUrl("/thu-phi/1?daSua"));
        verify(actions).edit(1L, new BigDecimal("550000"), LocalDate.of(2026, 12, 25), "", "Đính chính", 1L);
    }

    @Test
    void paidSlipCannotBeCancelled() throws Exception {
        doThrow(new IllegalStateException("Phiếu đã thu, không thể hủy."))
                .when(actions).cancel(eq(1L), anyString(), anyLong());
        mvc.perform(post("/thu-phi/1/huy").with(csrf()).with(as(ADMIN)).param("lyDo", "x"))
                .andExpect(status().isConflict())
                .andExpect(content().string(containsString("Phiếu đã thu, không thể hủy.")));
    }

    @Test
    void unknownSlipIsNotFound() throws Exception {
        when(slips.find(eq(99L), any(LocalDate.class))).thenReturn(Optional.empty());
        mvc.perform(get("/thu-phi/99").with(as(OPERATOR))).andExpect(status().isNotFound());
    }

    // ---- Tuần 4 ----

    @Test
    void actionsAfterLogoutAreRejected() throws Exception {
        when(accounts.authenticate("operator", "fixture-password")).thenReturn(Optional.of(OPERATOR));
        var login = mvc.perform(post("/dang-nhap").with(csrf())
                        .param("username", "operator").param("password", "fixture-password"))
                .andExpect(redirectedUrl("/")).andReturn();
        var session = (MockHttpSession) login.getRequest().getSession(false);
        mvc.perform(get("/thu-phi").session(session)).andExpect(status().isOk());

        mvc.perform(post("/dang-xuat").session(session).with(csrf())).andExpect(redirectedUrl("/dang-nhap?daThoat"));
        assertThat(session.isInvalid()).isTrue();
        // Trình duyệt gửi lại cookie phiên cũ: phiên đã hủy nên yêu cầu được coi là chưa đăng nhập.
        var staleCookie = new jakarta.servlet.http.Cookie("JSESSIONID", session.getId());
        mvc.perform(post("/thu-phi/1/thu").cookie(staleCookie).with(csrf()).param("ngayThu", "2026-12-05"))
                .andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(post("/thu-phi/dong-gop").cookie(staleCookie).with(csrf()).param("dot", "5")
                        .param("ho", "TV06-H01").param("soTien", "1000").param("ngayNhan", "2026-12-03"))
                .andExpect(redirectedUrlPattern("**/dang-nhap"));
        verify(actions, never()).confirm(anyLong(), any(), anyLong());
        verify(contributions, never()).record(any(), anyLong(), any(), any(), anyLong());
    }

    @Test
    void reconciliationPageShowsMatchForExactlyFiveHundredSlips() throws Exception {
        var month = java.time.YearMonth.of(2026, 12);
        var totals = new PaymentSlips.Reconciliation(month, 500, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                0, 0, 0, 500, 0, 0);
        var listed = new PaymentSlips.Summary(500, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, 500);
        when(slips.compareMonth(eq(month), any(LocalDate.class)))
                .thenReturn(new PaymentSlips.MonthComparison(totals, listed));
        mvc.perform(get("/thu-phi/doi-soat").param("ky", "2026-12").with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Khớp:")));
    }

    @Test
    void reconciliationPageExplainsPartialListAndStillReportsPaymentDiscrepancies() throws Exception {
        var month = java.time.YearMonth.of(2026, 12);
        var totals = new PaymentSlips.Reconciliation(month, 501, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                0, 0, 0, 501, 0, 0);
        var inconsistent = new PaymentSlips.Reconciliation(month, 501, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                1, 0, 0, 500, 1, 0);
        when(slips.compareMonth(eq(month), any(LocalDate.class)))
                .thenReturn(new PaymentSlips.MonthComparison(totals, null),
                        new PaymentSlips.MonthComparison(inconsistent, null));
        mvc.perform(get("/thu-phi/doi-soat").param("ky", "2026-12").with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Chưa đủ dữ liệu danh sách")))
                .andExpect(content().string(not(containsString("Không khớp"))));
        mvc.perform(get("/thu-phi/doi-soat").param("ky", "2026-12").with(as(OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Không khớp")));
    }

    @Test
    void amountAcceptsThousandsSeparatorsOnly() {
        assertThat(PaymentController.parseAmount("1.200.000")).isEqualByComparingTo("1200000");
        assertThatThrownBy(() -> PaymentController.parseAmount("12a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentController.parseAmount("-5")).isInstanceOf(IllegalArgumentException.class);
    }

    private static PaymentSlips.Slip openSlip() {
        return new PaymentSlips.Slip(1, "TV06-H01", "TV06_QL", "Phí quản lý", "BAT_BUOC", "DIEN_TICH", "12/2026",
                new BigDecimal("525000"), new BigDecimal("525000"), LocalDate.of(2026, 12, 31),
                PaymentSlips.Status.CHUA_THU, null, null, null, null, null, "{\"nguon\": \"test\"}");
    }

    private static RequestPostProcessor as(AccountIdentity identity) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(identity, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + identity.role().name()))));
    }
}
