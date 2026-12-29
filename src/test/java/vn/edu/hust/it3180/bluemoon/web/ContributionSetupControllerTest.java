package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.billing.ChargeSetup;
import vn.edu.hust.it3180.bluemoon.billing.ProviderNotices;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

@WebMvcTest({ChargeSetupController.class, ContributionSetupController.class})
@Import(SecurityConfiguration.class)
class ContributionSetupControllerTest {
    private static final String PAGE = "/dong-gop/thiet-lap";
    private static final AccountIdentity MANAGER = new AccountIdentity(7, "manager", "Ban quản lý", AccountIdentity.Role.NGHIEP_VU);
    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean ChargeSetup setup;
    @MockitoBean ProviderNotices notices;

    @BeforeEach
    void defaults() throws Exception {
        when(setup.funds()).thenReturn(List.of(new ChargeSetup.Fund("KH", "Khuyến học")));
        when(setup.campaigns()).thenReturn(List.of(new ChargeSetup.Campaign("KH-0127", "Khuyến học",
                "Hỗ trợ học sinh", null, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), new BigDecimal("50000"), true)));
    }

    @Test
    void feeSetupNoLongerLoadsOrRendersCampaigns() throws Exception {
        mvc.perform(manager(get("/khoan-thu/thiet-lap"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Đơn giá theo diện tích")))
                .andExpect(content().string(containsString("Kỳ thu tháng")))
                .andExpect(content().string(containsString("Nhập thông báo nhà cung cấp")))
                .andExpect(content().string(not(containsString("id=\"dot-dong-gop\""))))
                .andExpect(content().string(not(containsString("name=\"batchCode\""))));
        verify(setup, never()).funds();
        verify(setup, never()).campaigns();
    }

    @Test
    void managerSeesDedicatedSetupWithExistingFundsHistoryAndCsrf() throws Exception {
        mvc.perform(manager(get(PAGE).param("moDot", "true")))
                .andExpect(redirectedUrl(PAGE + "/them"));
        mvc.perform(manager(get(PAGE))).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"" + PAGE + "/them\"")))
                .andExpect(content().string(containsString("KH-0127")))
                .andExpect(content().string(containsString("50.000 đồng")))
                .andExpect(content().string(not(containsString("name=\"batchCode\""))));
        mvc.perform(manager(get(PAGE + "/them"))).andExpect(status().isOk())
                .andExpect(model().attribute("campaignCreating", true))
                .andExpect(content().string(containsString("href=\"/dong-gop\"")))
                .andExpect(content().string(containsString("action=\"" + PAGE + "/dot\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(containsString("name=\"fundChoice\"")))
                .andExpect(content().string(containsString("KH · Khuyến học")))
                .andExpect(content().string(not(containsString("Đơn giá theo diện tích"))));
    }

    @Test
    void existingFundUsesSelectionAndIgnoresHiddenNewFundFields() throws Exception {
        mvc.perform(manager(campaign().param("fundChoice", "KH").param("fundCode", "OTHER").param("fundName", "Khác")))
                .andExpect(redirectedUrl(PAGE)).andExpect(flash().attributeExists("campaignSuccess"));
        verify(setup).openCampaign("KH", null, "KH-0127", "Hỗ trợ học sinh", null,
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), new BigDecimal("50000"), 7);
    }

    @Test
    void newFundAndCampaignUseTheExistingTransactionalService() throws Exception {
        mvc.perform(manager(campaign().param("fundChoice", "__NEW__").param("fundCode", " new_fund ")
                        .param("fundName", "Quỹ mới")))
                .andExpect(redirectedUrl(PAGE)).andExpect(flash().attributeExists("campaignSuccess"));
        verify(setup).openCampaign("NEW_FUND", "Quỹ mới", "KH-0127", "Hỗ trợ học sinh", null,
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 31), new BigDecimal("50000"), 7);
    }

    @Test
    void invalidSelectionExistingCodeAsNewAndBadDateDoNotWrite() throws Exception {
        for (var request : List.of(campaign().param("fundChoice", "UNKNOWN"),
                campaign().param("fundChoice", "__NEW__").param("fundCode", "kh").param("fundName", "Trùng"),
                campaign("invalid").param("fundChoice", "KH"))) {
            mvc.perform(manager(request)).andExpect(redirectedUrl(PAGE + "/them"))
                    .andExpect(flash().attributeExists("campaignError", "campaignForm"));
        }
        verify(setup, never()).openCampaign(any(), any(), any(), any(), any(), any(), any(), any(), anyLong());
    }

    @Test
    void duplicateBatchAndInvalidRangeKeepInputAndReopenTheForm() throws Exception {
        for (String error : List.of("Mã đợt đã tồn tại.", "Ngày kết thúc phải từ ngày mở đợt trở đi.")) {
            doThrow(new IllegalArgumentException(error)).when(setup)
                    .openCampaign(eq("KH"), any(), any(), any(), any(), any(), any(), any(), anyLong());
            var result = mvc.perform(manager(campaign().param("fundChoice", "KH")))
                    .andExpect(redirectedUrl(PAGE + "/them")).andExpect(flash().attribute("campaignError", error))
                    .andReturn();
            mvc.perform(manager(get(PAGE + "/them").flashAttrs(result.getFlashMap()))).andExpect(status().isOk())
                    .andExpect(model().attribute("campaignCreating", true))
                    .andExpect(content().string(containsString(error)))
                    .andExpect(content().string(containsString("value=\"KH-0127\"")));
        }
    }

    @Test
    void setupIsManagerOnlyAndWritesRequireCsrf() throws Exception {
        mvc.perform(get(PAGE)).andExpect(redirectedUrlPattern("**/dang-nhap"));
        for (String role : List.of("CAP_TAI_KHOAN", "RESIDENT", "KY_THUAT_VIEN")) {
            mvc.perform(get(PAGE).with(user("other").roles(role))).andExpect(status().isForbidden());
            mvc.perform(campaign().with(user("other").roles(role))).andExpect(status().isForbidden());
        }
        mvc.perform(manager(post(PAGE + "/dot"))).andExpect(status().isForbidden());
        verify(setup, never()).openCampaign(any(), any(), any(), any(), any(), any(), any(), any(), anyLong());
    }

    private static MockHttpServletRequestBuilder campaign() {
        return campaign("2027-01-01");
    }

    private static MockHttpServletRequestBuilder campaign(String start) {
        return post(PAGE + "/dot").with(csrf()).param("batchCode", "KH-0127")
                .param("batchName", "Hỗ trợ học sinh").param("start", start)
                .param("end", "2027-01-31").param("suggested", "50000");
    }

    private static MockHttpServletRequestBuilder manager(MockHttpServletRequestBuilder request) {
        return request.with(authentication(UsernamePasswordAuthenticationToken.authenticated(MANAGER, null,
                List.of(new SimpleGrantedAuthority("ROLE_NGHIEP_VU")))));
    }
}
