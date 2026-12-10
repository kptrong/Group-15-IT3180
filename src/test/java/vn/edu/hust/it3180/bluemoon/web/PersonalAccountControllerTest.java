package vn.edu.hust.it3180.bluemoon.web;

import java.util.List;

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

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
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

@WebMvcTest(PersonalAccountController.class)
@Import(SecurityConfiguration.class)
class PersonalAccountControllerTest {
    private static final AccountIdentity OPERATOR =
            new AccountIdentity(7, "operator", "Cán bộ nghiệp vụ", AccountIdentity.Role.NGHIEP_VU);
    private static final AccountIdentity ADMIN =
            new AccountIdentity(1, "admin", "Quản trị", AccountIdentity.Role.CAP_TAI_KHOAN);

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accounts;

    @Test
    void requiresAuthenticationAndCsrf() throws Exception {
        mvc.perform(get("/ca-nhan")).andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(post("/ca-nhan/thong-tin").with(as(OPERATOR))).andExpect(status().isForbidden());
        mvc.perform(post("/ca-nhan/doi-mat-khau").with(as(OPERATOR))).andExpect(status().isForbidden());
    }

    @Test
    void bothRolesReadTheirOwnProfileAndPostedAccountIdDoesNotChooseTheTarget() throws Exception {
        when(accounts.profile(OPERATOR))
                .thenReturn(new AccountService.Profile("operator", "Tên mới", "name@example.test", "0900000001"));
        when(accounts.profile(ADMIN)).thenReturn(new AccountService.Profile("admin", "Quản trị", null, null));

        mvc.perform(post("/ca-nhan/thong-tin").with(as(OPERATOR)).with(csrf())
                        .param("accountId", "1").param("displayName", "Tên mới")
                        .param("email", "name@example.test").param("phone", "0900000001"))
                .andExpect(redirectedUrl("/ca-nhan"));
        verify(accounts).updateProfile(OPERATOR, "Tên mới", "name@example.test", "0900000001");

        mvc.perform(get("/ca-nhan").with(as(OPERATOR))).andExpect(status().isOk())
                .andExpect(content().string(containsString("name@example.test")));
        mvc.perform(get("/ca-nhan").with(as(ADMIN))).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"admin\"")))
                .andExpect(content().string(not(containsString("name@example.test"))));
    }

    @Test
    void passwordValidationFailureDoesNotEchoSubmittedPasswords() throws Exception {
        String current = "fixture-current";
        String replacement = "fixture-new-password";
        when(accounts.profile(OPERATOR))
                .thenReturn(new AccountService.Profile("operator", "Cán bộ nghiệp vụ", null, null));
        doThrow(new IllegalArgumentException("Mật khẩu hiện tại không đúng."))
                .when(accounts).changePassword(OPERATOR, current, replacement, replacement);

        mvc.perform(post("/ca-nhan/doi-mat-khau").with(as(OPERATOR)).with(csrf())
                        .param("currentPassword", current).param("newPassword", replacement)
                        .param("confirmation", replacement))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mật khẩu hiện tại không đúng.")))
                .andExpect(content().string(not(containsString(current))))
                .andExpect(content().string(not(containsString(replacement))));
    }

    private static RequestPostProcessor as(AccountIdentity identity) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(identity, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + identity.role().name()))));
    }
}
