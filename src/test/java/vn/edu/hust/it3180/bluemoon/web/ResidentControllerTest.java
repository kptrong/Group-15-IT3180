package vn.edu.hust.it3180.bluemoon.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.hamcrest.Matcher;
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
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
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
    void listAndCreateAreSeparatePagesAndDatesUseVietnameseFormat() throws Exception {
        var session = loginAsOperator();
        when(residents.search("")).thenReturn(List.of(new ResidentService.Resident(10, "Nguyễn Minh An",
                "990000000001", LocalDate.of(1990, 4, 12), null, null)));
        mvc.perform(get("/cu-tru/nhan-khau").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/cu-tru/nhan-khau/them\"")))
                .andExpect(content().string(containsString("12/04/1990")))
                .andExpect(content().string(not(containsString("name=\"identityNumber\""))));
        mvc.perform(get("/cu-tru/nhan-khau/them").session(session)).andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/cu-tru/nhan-khau\"")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(not(containsString("class=\"resident-table\""))));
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
    void eachDetailPageShowsItsOwnSectionAndNavigationLink() throws Exception {
        var session = loginAsOperator();
        LocalDate date = LocalDate.of(2026, 12, 20);
        String path = "/cu-tru/nhan-khau/10";
        var resident = new ResidentService.Resident(10L, "Nguyễn Minh An", "990000000001",
                LocalDate.of(1990, 4, 12), "0900000001", null);
        var openStay = new ResidentService.StayRecord(
                3L, 1L, "BM-H01", "TAM_TRU", date.minusDays(1), null, "Ở với người thân");
        var closedStay = new ResidentService.StayRecord(
                4L, 0L, null, "TAM_VANG", date.minusDays(5), date, "Đi du lịch");
        var membership = new ResidentService.Membership(1L, "BM-H01", "CHU_HO", null, date.minusMonths(1), null);
        when(residents.find(10L)).thenReturn(resident);
        when(residents.stays(10L)).thenReturn(List.of(openStay, closedStay));
        when(residents.memberships(10L)).thenReturn(List.of(membership));
        when(residents.historyAt(10L, date)).thenReturn(new ResidentService.HistorySnapshot(date,
                List.of(membership), List.of(openStay),
                List.of(new ResidentService.ResidenceAtDate(1L, "BM-H01", "302", date.minusMonths(1), null))));
        when(residents.changes(10L)).thenReturn(List.of(
                new ResidentService.ChangeRecord(1L, 1L, "CHUYEN_CAN", date, null, "Cán bộ nghiệp vụ")));

        mvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("<h1>Nguyễn Minh An</h1>")))
                .andExpect(content().string(activeDetailLink(path)))
                .andExpect(content().string(containsString("action=\"" + path + "\"")))
                .andExpect(content().string(not(containsString("id=\"resident-stays-title\""))));
        mvc.perform(get(path + "/ho-so-cu-tru").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(activeDetailLink(path + "/ho-so-cu-tru")))
                .andExpect(content().string(containsString("action=\"" + path + "/ho-so-cu-tru\"")))
                .andExpect(content().string(containsString("Hộ BM-H01")))
                .andExpect(content().string(containsString("/ho-so-cu-tru/3/ket-thuc")))
                .andExpect(content().string(not(containsString("/ho-so-cu-tru/4/ket-thuc"))))
                .andExpect(content().string(not(containsString("id=\"resident-household-title\""))));
        mvc.perform(get(path + "/lich-su-ho").session(session).param("asOf", date.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(activeDetailLink(path + "/lich-su-ho")))
                .andExpect(content().string(containsString("action=\"" + path + "/lich-su-ho\"")))
                .andExpect(content().string(containsString("Tình trạng ngày 20/12/2026")))
                .andExpect(content().string(containsString("Hộ BM-H01 · Căn 302")))
                .andExpect(content().string(containsString("Hộ BM-H01")))
                .andExpect(content().string(not(containsString("id=\"resident-changes-title\""))));
        mvc.perform(get(path + "/bien-dong").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(activeDetailLink(path + "/bien-dong")))
                .andExpect(content().string(containsString("action=\"" + path + "/bien-dong\"")))
                .andExpect(content().string(containsString("Chuyển căn")))
                .andExpect(content().string(not(containsString("id=\"resident-info-title\""))));
        mvc.perform(get(path).session(session).param("asOf", date.toString()))
                .andExpect(redirectedUrl(path + "/lich-su-ho?asOf=" + date));
    }

    @Test
    void detailActionsReturnToTheirOwnPageAfterSuccessOrValidationError() throws Exception {
        var session = loginAsOperator();
        String path = "/cu-tru/nhan-khau/10";
        String stays = path + "/ho-so-cu-tru";
        String movements = path + "/bien-dong";
        var date = LocalDate.of(2026, 12, 20);
        when(residents.find(10L)).thenReturn(new ResidentService.Resident(10L, "Nguyễn Minh An", null, null, null, null));
        when(residents.stays(10L)).thenReturn(List.of());

        mvc.perform(post(path).session(session).with(csrf()).param("name", "Nguyễn Minh An"))
                .andExpect(redirectedUrl(path))
                .andExpect(flash().attributeExists("successMessage"));
        mvc.perform(post(stays).session(session).with(csrf())
                        .param("type", "TAM_TRU").param("start", date.toString()).param("reason", "Ở cùng hộ"))
                .andExpect(redirectedUrl(stays))
                .andExpect(flash().attributeExists("successMessage"));
        verify(residents).addStay(10L, null, "TAM_TRU", date, null, "Ở cùng hộ", 1L);

        mvc.perform(post(stays + "/3/ket-thuc").session(session).with(csrf()).param("end", date.toString()))
                .andExpect(redirectedUrl(stays))
                .andExpect(flash().attributeExists("successMessage"));
        verify(residents).closeStay(10L, 3L, date);

        mvc.perform(post(movements).session(session).with(csrf())
                        .param("type", "CHUYEN_CAN").param("effective", date.toString()))
                .andExpect(redirectedUrl(movements))
                .andExpect(flash().attributeExists("successMessage"));

        doThrow(new IllegalArgumentException("Hồ sơ đã kết thúc.")).when(residents).closeStay(10L, 4L, date);
        mvc.perform(post(stays + "/4/ket-thuc").session(session).with(csrf()).param("end", date.toString()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"resident-stays-title\"")))
                .andExpect(content().string(containsString("Hồ sơ đã kết thúc.")))
                .andExpect(content().string(not(containsString("id=\"resident-info-title\""))));
    }

    @Test
    void historyPageHandlesInvalidAsOfDateAndMissingResident() throws Exception {
        var session = loginAsOperator();
        var resident = new ResidentService.Resident(4L, "Nguyen An B4", "990000009004", null, null, null);
        when(residents.find(4L)).thenReturn(resident);
        when(residents.memberships(4L)).thenReturn(List.of());
        when(residents.historyAt(eq(4L), any(LocalDate.class))).thenAnswer(inv -> {
            LocalDate d = inv.getArgument(1);
            return new ResidentService.HistorySnapshot(d, List.of(), List.of(), List.of());
        });

        mvc.perform(get("/cu-tru/nhan-khau/4/lich-su-ho").param("asOf", "bad-date").session(session))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"resident-household-title\"")))
                .andExpect(content().string(containsString("Ngày tra cứu không đúng định dạng YYYY-MM-DD.")));

        when(residents.find(999L)).thenThrow(new IllegalArgumentException("Không tìm thấy nhân khẩu."));
        mvc.perform(get("/cu-tru/nhan-khau/999").session(session))
                .andExpect(status().isNotFound());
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

    private static Matcher<String> activeDetailLink(String href) {
        return matchesPattern("(?s).*href=\"" + href + "\"\\s+aria-current=\"page\".*");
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
