package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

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
import vn.edu.hust.it3180.bluemoon.billing.ProviderNotices;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ProviderNoticeController.class)
@Import(SecurityConfiguration.class)
class ProviderNoticeControllerTest {
    private static final String ROUTE = "/khoan-thu/thiet-lap/thong-bao/17/doi-chieu";
    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 12, 1);

    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean HouseholdService households;
    @MockitoBean ProviderNotices notices;

    @Test
    void requiresSetupRoleForBothRoutesAndCsrfForSelection() throws Exception {
        mvc.perform(get(ROUTE).with(as(AccountIdentity.Role.NGHIEP_VU))).andExpect(status().isForbidden());
        mvc.perform(post(ROUTE).with(as(AccountIdentity.Role.NGHIEP_VU)).with(csrf()).param("householdId", "5"))
                .andExpect(status().isForbidden());
        mvc.perform(post(ROUTE).with(as(AccountIdentity.Role.CAP_TAI_KHOAN)).param("householdId", "5"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(notices, households);
    }

    @Test
    void showsSourceAndSelectsTheHouseholdFromTheNoticeMonth() throws Exception {
        when(notices.findLine(17)).thenReturn(Optional.of(new ProviderNotices.NoticeRow(17, "B4-DIEN-1226", 1,
                "DIEN", "2026-12", "CT-CHUA-KHOP", null, BigDecimal.valueOf(450000), "CHO_DOI_CHIEU")));
        when(households.lookupByCode("BM-B4-A", FIRST_DAY))
                .thenReturn(Optional.of(new HouseholdService.HouseholdAtDate(5L, "BM-B4-A", FIRST_DAY, null)));
        when(notices.matchHousehold(17, 5)).thenReturn("BM-B4-A");

        mvc.perform(get(ROUTE).with(as(AccountIdentity.Role.CAP_TAI_KHOAN)).param("maHo", "BM-B4-A"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("CT-CHUA-KHOP")))
                .andExpect(content().string(containsString("B4-DIEN-1226")))
                .andExpect(content().string(containsString("2026-12")))
                .andExpect(content().string(containsString("450.000")))
                .andExpect(content().string(containsString("name=\"householdId\" value=\"5\"")));

        mvc.perform(post(ROUTE).with(as(AccountIdentity.Role.CAP_TAI_KHOAN)).with(csrf()).param("householdId", "5"))
                .andExpect(redirectedUrl("/khoan-thu/thiet-lap#thong-bao"))
                .andExpect(flash().attribute("providerNoticeSuccess", containsString("BM-B4-A")));
        verify(notices).matchHousehold(17, 5);
    }

    private static RequestPostProcessor as(AccountIdentity.Role role) {
        var principal = new AccountIdentity(1, "test-user", "Kiểm thử", role);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(principal, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
    }
}
