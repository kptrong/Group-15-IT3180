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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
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

    @Test
    void detailPageRendersHistoryAtDateWithHouseholdCodeAndStay() throws Exception {
        var session = loginAsOperator();
        var asOf = LocalDate.of(2026, 12, 4);
        var resident = new ResidentService.Resident(
                4L, "Nguyen An B4", "990000009004", LocalDate.of(1990, 4, 12), "0900000004", null);
        var membership = new ResidentService.Membership(
                1L, "BM-B4-A", "CHU_HO", null, LocalDate.of(2026, 11, 20), null);
        var stay = new ResidentService.StayRecord(
                7L, 1L, "BM-B4-A", "TAM_VANG", LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 5), "Công tác");
        var residence = new ResidentService.ResidenceAtDate(
                1L, "BM-B4-A", "B4-402", LocalDate.of(2026, 11, 20), null);

        when(residents.find(4L)).thenReturn(resident);
        when(residents.stays(4L)).thenReturn(List.of(stay));
        when(residents.changes(4L)).thenReturn(List.of());
        when(residents.memberships(4L)).thenReturn(List.of(membership));
        when(residents.historyAt(4L, asOf)).thenReturn(new ResidentService.HistorySnapshot(
                asOf, List.of(membership), List.of(stay), List.of(residence)));

        mvc.perform(get("/cu-tru/nhan-khau/4").param("asOf", "2026-12-04").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hồ sơ #4")))
                .andExpect(content().string(containsString("BM-B4-A")))
                .andExpect(content().string(containsString("B4-402")))
                .andExpect(content().string(containsString("Hộ BM-B4-A")))
                .andExpect(content().string(containsString("Công tác")));
    }

    @Test
    void detailPageHandlesInvalidAsOfDateAndMissingResident() throws Exception {
        var session = loginAsOperator();
        var resident = new ResidentService.Resident(4L, "Nguyen An B4", "990000009004", null, null, null);
        when(residents.find(4L)).thenReturn(resident);
        when(residents.stays(4L)).thenReturn(List.of());
        when(residents.changes(4L)).thenReturn(List.of());
        when(residents.memberships(4L)).thenReturn(List.of());
        when(residents.historyAt(eq(4L), any(LocalDate.class))).thenAnswer(inv -> {
            LocalDate d = inv.getArgument(1);
            return new ResidentService.HistorySnapshot(d, List.of(), List.of(), List.of());
        });

        mvc.perform(get("/cu-tru/nhan-khau/4").param("asOf", "bad-date").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ngày tra cứu không đúng định dạng YYYY-MM-DD.")));

        when(residents.find(999L)).thenThrow(new IllegalArgumentException("Không tìm thấy nhân khẩu."));
        mvc.perform(get("/cu-tru/nhan-khau/999").session(session))
                .andExpect(status().isNotFound());
    }

    @Test
    void detailMutationsRedirectWithSuccessNoticeAndRenderErrors() throws Exception {
        var session = loginAsOperator();
        var resident = new ResidentService.Resident(4L, "Nguyen An B4", "990000009004", null, null, null);
        when(residents.find(4L)).thenReturn(resident);
        when(residents.stays(4L)).thenReturn(List.of());
        when(residents.changes(4L)).thenReturn(List.of());
        when(residents.memberships(4L)).thenReturn(List.of());
        when(residents.historyAt(eq(4L), any(LocalDate.class))).thenAnswer(inv -> {
            LocalDate d = inv.getArgument(1);
            return new ResidentService.HistorySnapshot(d, List.of(), List.of(), List.of());
        });

        mvc.perform(post("/cu-tru/nhan-khau/4").session(session).with(csrf())
                        .param("name", "Nguyen An B4")
                        .param("identityNumber", "990000009004")
                        .param("phone", "0900000004"))
                .andExpect(redirectedUrl("/cu-tru/nhan-khau/4?daCapNhat"));

        mvc.perform(post("/cu-tru/nhan-khau/4/ho-so-cu-tru").session(session).with(csrf())
                        .param("type", "TAM_VANG")
                        .param("householdId", "1")
                        .param("start", "2026-12-02")
                        .param("end", "2026-12-05")
                        .param("reason", "Ca Buổi 5"))
                .andExpect(redirectedUrl("/cu-tru/nhan-khau/4?daGhiHoSo"));
        verify(residents).addStay(4L, 1L, "TAM_VANG",
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 5), "Ca Buổi 5", 1L);

        mvc.perform(post("/cu-tru/nhan-khau/4/ho-so-cu-tru/7/ket-thuc").session(session).with(csrf())
                        .param("end", "2026-12-05"))
                .andExpect(redirectedUrl("/cu-tru/nhan-khau/4?daKetThucHoSo"));
        verify(residents).closeStay(4L, 7L, LocalDate.of(2026, 12, 5));

        mvc.perform(post("/cu-tru/nhan-khau/4/bien-dong").session(session).with(csrf())
                        .param("type", "CHUYEN_DEN")
                        .param("householdId", "1")
                        .param("effective", "2026-11-20")
                        .param("reason", "Nhập hộ"))
                .andExpect(redirectedUrl("/cu-tru/nhan-khau/4?daGhiBienDong"));

        doThrow(new IllegalArgumentException("Ngày kết thúc phải sau ngày bắt đầu."))
                .when(residents).addStay(4L, null, "TAM_VANG",
                        LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 5), "Sai ngày", 1L);
        mvc.perform(post("/cu-tru/nhan-khau/4/ho-so-cu-tru").session(session).with(csrf())
                        .param("type", "TAM_VANG")
                        .param("start", "2026-12-05")
                        .param("end", "2026-12-05")
                        .param("reason", "Sai ngày"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ngày kết thúc phải sau ngày bắt đầu.")));
    }

    @Test
    void dashboardSummaryApiReturnsCountsForDate() throws Exception {
        var session = loginAsOperator();
        var asOf = LocalDate.of(2026, 12, 4);
        when(residents.dashboardSummary(asOf)).thenReturn(
                new ResidentService.ResidentDashboardSummary(asOf, 4, 3, 1, 3, 0, 1, 1));

        mvc.perform(get("/api/cu-tru/tong-quan").param("asOf", "2026-12-04").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalResidentProfiles").value(4))
                .andExpect(jsonPath("$.activeHeads").value(1))
                .andExpect(jsonPath("$.activeTemporaryAbsenceRecords").value(1));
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
