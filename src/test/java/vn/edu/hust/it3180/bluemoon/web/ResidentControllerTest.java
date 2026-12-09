package vn.edu.hust.it3180.bluemoon.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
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

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({PublicAccountController.class, ResidentController.class})
@Import(SecurityConfiguration.class)
class ResidentControllerTest {
    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService accounts;

    @MockitoBean
    ResidentService residents;

    @BeforeEach
    void defaults() throws Exception {
        when(residents.search(org.mockito.ArgumentMatchers.anyString())).thenReturn(List.of());
        when(residents.households()).thenReturn(List.of());
    }

    @Test
    void anonymousRequestsCannotAccessResidentRoutesOrApi() throws Exception {
        mvc.perform(get("/cu-tru/nhan-khau")).andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(get("/api/cu-tru/nhan-khau")).andExpect(redirectedUrlPattern("**/dang-nhap"));
    }

    @Test
    void createResidentRedirectsAndShowsUpdatedList() throws Exception {
        var session = loginAsOperator();
        var created = new ResidentService.Resident(
                10L, "Nguyễn Minh An", "990000000001", LocalDate.of(1990, 4, 12), "0900000001", "Dữ liệu mẫu");
        when(residents.createWithInitialChange(
                eq("Nguyễn Minh An"), eq("990000000001"), eq(LocalDate.of(1990, 4, 12)),
                eq("0900000001"), eq("Dữ liệu mẫu"), eq(1L)))
                .thenReturn(10L);
        when(residents.search("")).thenReturn(List.of(created));

        mvc.perform(post("/cu-tru/nhan-khau").session(session).with(csrf())
                        .param("name", "Nguyễn Minh An")
                        .param("identityNumber", "990000000001")
                        .param("birthDate", "1990-04-12")
                        .param("phone", "0900000001")
                        .param("note", "Dữ liệu mẫu"))
                .andExpect(redirectedUrl("/cu-tru/nhan-khau?daTao=10"));

        mvc.perform(get("/cu-tru/nhan-khau?daTao=10").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("#10")))
                .andExpect(content().string(containsString("Nguyễn Minh An")))
                .andExpect(content().string(containsString("990000000001")));
    }

    @Test
    void createResidentWithMissingNameRendersFieldErrorNearNameAndPreservesIdentity() throws Exception {
        var session = loginAsOperator();
        when(residents.createWithInitialChange(
                eq("   "), eq("990000000001"), isNull(), eq(""), eq(""), eq(1L)))
                .thenThrow(ResidentService.FieldValidationException.singleField("name", "Họ và tên là bắt buộc."));

        mvc.perform(post("/cu-tru/nhan-khau").session(session).with(csrf())
                        .param("name", "   ")
                        .param("identityNumber", "990000000001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"name-error\"")))
                .andExpect(content().string(containsString("Họ và tên là bắt buộc.")))
                .andExpect(content().string(containsString("value=\"990000000001\"")));
    }

    @Test
    void createResidentWithDuplicateIdentityRendersFieldErrorNearIdentity() throws Exception {
        var session = loginAsOperator();
        when(residents.createWithInitialChange(
                eq("Trần Thu Hà"), eq("990000000001"), isNull(), eq(""), eq(""), eq(1L)))
                .thenThrow(new ResidentService.FieldValidationException(
                        Map.of("identityNumber", "Số định danh đã được sử dụng trên một nhân khẩu khác.")));

        mvc.perform(post("/cu-tru/nhan-khau").session(session).with(csrf())
                        .param("name", "Trần Thu Hà")
                        .param("identityNumber", "990000000001"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"identity-error\"")))
                .andExpect(content().string(containsString("Số định danh đã được sử dụng trên một nhân khẩu khác.")))
                .andExpect(content().string(containsString("value=\"Trần Thu Hà\"")));
    }

    @Test
    void createResidentWithInvalidBirthDateRendersFieldError() throws Exception {
        var session = loginAsOperator();

        mvc.perform(post("/cu-tru/nhan-khau").session(session).with(csrf())
                        .param("name", "Nguyễn Văn B")
                        .param("birthDate", "not-a-date"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"birthDate-error\"")))
                .andExpect(content().string(containsString("Ngày sinh không đúng định dạng YYYY-MM-DD.")));
    }

    @Test
    void lookupApiReturnsIdDisplayNameAndEligibilityForHouseholdHeadSelection() throws Exception {
        var session = loginAsOperator();
        var resident = new ResidentService.Resident(
                1L, "Nguyễn Minh An", "990000000001", LocalDate.of(1990, 4, 12), "0900000001", null);
        when(residents.lookupForHousehold("An", null))
                .thenReturn(List.of(new ResidentService.ResidentCandidate(
                        resident, "#1 · Nguyễn Minh An · 990000000001", true)));

        mvc.perform(get("/api/cu-tru/nhan-khau").param("q", "An").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].displayName").value("Nguyễn Minh An"))
                .andExpect(jsonPath("$[0].label").value("#1 · Nguyễn Minh An · 990000000001"))
                .andExpect(jsonPath("$[0].identityNumber").value("990000000001"))
                .andExpect(jsonPath("$[0].eligibleForHousehold").value(true));
    }

    @Test
    void lookupResidentByIdReturns404WhenMissing() throws Exception {
        var session = loginAsOperator();
        when(residents.find(anyLong())).thenThrow(new IllegalArgumentException("Không tìm thấy nhân khẩu."));

        mvc.perform(get("/api/cu-tru/nhan-khau/999").session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void csrfProtectsResidentCreateForm() throws Exception {
        var session = loginAsOperator();
        mvc.perform(post("/cu-tru/nhan-khau").session(session)
                        .param("name", "Nguyễn Minh An"))
                .andExpect(status().isForbidden());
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
