package vn.edu.hust.it3180.bluemoon.web;

import java.util.Optional;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PublicAccountController.class, WorkspaceController.class, ResidentController.class})
@Import(SecurityConfiguration.class)
class SecurityFlowTest {
    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accounts;

    @MockitoBean
    ResidentService residents;

    @org.junit.jupiter.api.BeforeEach
    void residentPageDefaults() throws Exception {
        when(residents.search(org.mockito.ArgumentMatchers.anyString())).thenReturn(List.of());
        when(residents.households()).thenReturn(List.of());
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
