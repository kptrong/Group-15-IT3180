package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.billing.ParkingRegistrations;
import vn.edu.hust.it3180.bluemoon.billing.ParkingRequests;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.payment.ContributionRequests;
import vn.edu.hust.it3180.bluemoon.payment.PaymentActions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({ResidentPortalController.class, PaymentDeclarationReviewController.class})
@Import(SecurityConfiguration.class)
class ResidentPortalControllerTest {
    private static final AccountIdentity RESIDENT = new AccountIdentity(7, "resident", "Cư dân thử", AccountIdentity.Role.RESIDENT);
    private static final AccountIdentity MANAGER = new AccountIdentity(1, "manager", "Ban quản lý", AccountIdentity.Role.NGHIEP_VU);
    private static final String DETAIL = "/cu-dan/phieu-phi/25";
    private static final String REFERENCE = "BM0123456789ABCDEF0123";
    private static final BigDecimal AMOUNT = new BigDecimal("200000");
    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean ResidentPortal portal;
    @MockitoBean ParkingRequests parkingRequests;
    @MockitoBean ParkingRegistrations parking;
    @MockitoBean PaymentDeclarations declarations;
    @MockitoBean ContributionRequests contributions;
    @MockitoBean ResidentNotifications notifications;

    @BeforeEach
    void defaults() throws Exception {
        when(accounts.profile(RESIDENT)).thenReturn(new AccountService.Profile("resident", "Cư dân thử", null, null));
        when(portal.slip(eq(7L), any(LocalDate.class), eq(25L))).thenReturn(Optional.of(
                new ResidentPortal.SlipDetail(new PaymentSlips.ResidentSlip(25, "Phí quản lý", "BAT_BUOC", "12/2026",
                        new BigDecimal("525000"), BigDecimal.ZERO, LocalDate.of(2026, 12, 31),
                        PaymentSlips.Status.CHUA_THU, false), List.of(), "BM-H01")));
        when(declarations.transferDraft(eq(7L), any(LocalDate.class), eq(25L), eq(REFERENCE)))
                .thenReturn(new PaymentDeclarations.TransferDraft(REFERENCE, AMOUNT, "BlueMoon Bank", "BLUE-MOON", "Ban quản lý BlueMoon", false));
    }

    @Test
    void qrFormUsesReferenceAndOptionalNoteWithoutManualTransferContent() throws Exception {
        mvc.perform(get(DETAIL).param("qrDemo", REFERENCE).with(as(RESIDENT)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"reference\" value=\"" + REFERENCE + "\"")))
                .andExpect(content().string(containsString("name=\"note\"")))
                .andExpect(content().string(containsString("Gửi yêu cầu xác nhận")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(not(containsString("name=\"transferContent\""))))
                .andExpect(content().string(not(containsString("id=\"transfer-content\""))));
    }

    @Test
    void submittingWithoutContentCallsReferenceBasedFlowAndIgnoresOldFormField() throws Exception {
        when(declarations.submit(eq(7L), any(LocalDate.class), eq(25L), eq(AMOUNT), eq("CHUYEN_KHOAN"), eq("Ghi chú"), eq(REFERENCE)))
                .thenReturn(31L);
        for (boolean oldForm : List.of(false, true)) {
            var request = post(DETAIL + "/nop-tien").with(as(RESIDENT)).with(csrf())
                    .param("amount", "200000").param("method", "CHUYEN_KHOAN").param("reference", REFERENCE).param("note", "Ghi chú");
            if (oldForm) request.param("transferContent", "Nội dung từ form cũ");
            mvc.perform(request).andExpect(redirectedUrl(DETAIL))
                    .andExpect(flash().attribute("success", "Đã gửi yêu cầu NT-31 để chờ Ban quản lý xác nhận. Số dư chưa được cập nhật."));
        }
        verify(declarations, org.mockito.Mockito.times(2)).submit(eq(7L), any(LocalDate.class), eq(25L),
                eq(AMOUNT), eq("CHUYEN_KHOAN"), eq("Ghi chú"), eq(REFERENCE));
        verify(declarations, never()).review(anyLong(), anyLong(), any(), eq(true), any());
    }

    @Test
    void missingReferenceWrongHouseholdAndMissingCsrfRemainRejected() throws Exception {
        mvc.perform(post(DETAIL + "/nop-tien").with(as(RESIDENT)).with(csrf())
                        .param("method", "CHUYEN_KHOAN").param("amount", "200000"))
                .andExpect(redirectedUrl(DETAIL)).andExpect(flash().attributeExists("error"));
        verify(declarations, never()).submit(anyLong(), any(), anyLong(), any(), any(), any(), any());
        mvc.perform(post(DETAIL + "/nop-tien").with(as(RESIDENT)))
                .andExpect(status().isForbidden());
        when(declarations.submit(eq(7L), any(LocalDate.class), eq(25L), eq(AMOUNT), eq("CHUYEN_KHOAN"), eq(""), eq(REFERENCE)))
                .thenThrow(new PaymentActions.SlipNotFoundException(25));
        mvc.perform(post(DETAIL + "/nop-tien").with(as(RESIDENT)).with(csrf())
                        .param("method", "CHUYEN_KHOAN").param("amount", "200000").param("reference", REFERENCE))
                .andExpect(status().isNotFound());
        mvc.perform(post(DETAIL + "/nop-tien").with(as(MANAGER)).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void historicalTransferContentStillAppearsInResidentHistoryAndManagerReview() throws Exception {
        String oldContent = "BM-H01 nop phi quan ly thang 12";
        var entry = new PaymentDeclarations.Entry(31, 25, "BM-H01", "Phí quản lý", AMOUNT,
                PaymentDeclarations.Method.CHUYEN_KHOAN, null, PaymentDeclarations.Status.CHO_DUYET,
                LocalDateTime.of(2026, 12, 29, 9, 0), null, null, new BigDecimal("525000"),
                REFERENCE, true, oldContent, 7);
        var detail = portal.slip(7, LocalDate.now(), 25).orElseThrow();
        when(portal.slip(eq(7L), any(LocalDate.class), eq(25L))).thenReturn(Optional.of(
                new ResidentPortal.SlipDetail(detail.slip(), List.of(entry), "BM-H01")));
        when(declarations.reviewQueue()).thenReturn(List.of(entry));
        when(contributions.queue()).thenReturn(List.of());
        mvc.perform(get(DETAIL).with(as(RESIDENT))).andExpect(status().isOk())
                .andExpect(content().string(containsString(oldContent)));
        mvc.perform(get("/thu-phi/nop-tien").with(as(MANAGER))).andExpect(status().isOk())
                .andExpect(content().string(containsString(oldContent)))
                .andExpect(content().string(containsString(REFERENCE)));
    }

    private static RequestPostProcessor as(AccountIdentity account) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(account, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + account.role().name()))));
    }
}
