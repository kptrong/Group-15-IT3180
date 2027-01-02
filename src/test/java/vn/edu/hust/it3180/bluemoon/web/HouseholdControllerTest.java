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
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({HouseholdController.class, HouseholdLookupController.class})
@Import(SecurityConfiguration.class)
class HouseholdControllerTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);
    private static final BigDecimal AREA = new BigDecimal("75.00");
    private static final String HOUSEHOLDS = "/cu-tru/ho-khau";
    private static final String APARTMENTS = "/cu-tru/can-ho";

    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean HouseholdService service;

    @Test
    void rendersListsAndDatedDetailsWithResidentPickerAndLinks() throws Exception {
        var apartment = new HouseholdService.Apartment(2, "302", (short) 3, null);
        var household = new HouseholdService.Household(1, "BM-H01", null);
        var area = new HouseholdService.Area(AREA, DATE, null);
        var occupancy = new HouseholdService.Occupancy(3, 2, 1, "302", "BM-H01", DATE, null);
        var head = new HouseholdService.Member(4, 5, "Nguyễn Minh An", true, null, DATE, null);
        var member = new HouseholdService.Member(5, 6, "Trần Thu Hà", false, "Người thân", DATE, null);
        var billing = new HouseholdService.BillingResidence(1, "BM-H01", 2, "302", 3, DATE, null, AREA, 2);
        when(service.apartments()).thenReturn(List.of(apartment));
        when(service.households()).thenReturn(List.of(household));
        when(service.apartmentDetail(2)).thenReturn(new HouseholdService.ApartmentDetail(apartment, List.of(area),
                List.of(occupancy)));
        when(service.householdDetail(1, DATE)).thenReturn(new HouseholdService.HouseholdDetail(household,
                List.of(occupancy), List.of(head, member), billing));

        mvc.perform(get(HOUSEHOLDS).with(operator())).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/cu-tru/ho-khau/them\"")));
        mvc.perform(get(HOUSEHOLDS + "/them").with(operator())).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"headId\"")))
                .andExpect(content().string(containsString("data-url=\"/api/cu-tru/nhan-khau\"")));
        mvc.perform(get(APARTMENTS).with(operator())).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/cu-tru/can-ho/2\"")));
        mvc.perform(get(APARTMENTS + "/2").with(operator()).param("asOf", DATE.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("75.00 m²")))
                .andExpect(content().string(containsString("value=\"2026-12-01\"")))
                .andExpect(content().string(containsString("BM-H01")))
                .andExpect(content().string(containsString("action=\"/cu-tru/can-ho/2/doi-ma\"")));
        mvc.perform(get(HOUSEHOLDS + "/1").with(operator()).param("asOf", DATE.toString()))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Nguyễn Minh An")))
                .andExpect(content().string(containsString("75.00 m²")))
                .andExpect(content().string(containsString("data-household-id=\"1\"")))
                .andExpect(content().string(containsString("href=\"/thu-phi?ho=BM-H01\"")))
                .andExpect(content().string(containsString("action=\"/cu-tru/ho-khau/1/doi-ma\"")));
        mvc.perform(get(HOUSEHOLDS + "/1").with(operator()).param("asOf", DATE.toString())
                        .flashAttr("renameError", "Mã hộ đã tồn tại.").flashAttr("submittedCode", "BM-TRUNG"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("action=\"/cu-tru/ho-khau/1/doi-ma\"")))
                .andExpect(content().string(containsString("aria-invalid=\"true\"")))
                .andExpect(content().string(containsString("value=\"BM-TRUNG\"")));
    }

    @Test
    void onlyManagerCanRenameAndValidationReturnsToTheSameDatedDetail() throws Exception {
        String apartment = APARTMENTS + "/2";
        String household = HOUSEHOLDS + "/1";
        for (String page : List.of(apartment, household)) {
            mvc.perform(post(page + "/doi-ma").with(admin()).with(csrf()).param("code", "MOI"))
                    .andExpect(status().isForbidden());
            mvc.perform(post(page + "/doi-ma").with(operator()).param("code", "MOI"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(service);

        mvc.perform(post(apartment + "/doi-ma").with(operator()).with(csrf()).param("code", "302-A")
                        .param("asOf", DATE.toString()))
                .andExpect(redirectedUrl(apartment + "?asOf=" + DATE))
                .andExpect(flash().attribute("success", "Đã lưu thay đổi."));
        verify(service).renameApartment(2, "302-A");

        mvc.perform(post(household + "/doi-ma").with(operator()).with(csrf()).param("code", "BM-MOI")
                        .param("asOf", DATE.toString()))
                .andExpect(redirectedUrl(household + "?asOf=" + DATE))
                .andExpect(flash().attribute("success", "Đã lưu thay đổi."));
        verify(service).renameHousehold(1, "BM-MOI");

        doThrow(new IllegalArgumentException("Mã hộ đã tồn tại.")).when(service).renameHousehold(1, "BM-TRUNG");
        mvc.perform(post(household + "/doi-ma").with(operator()).with(csrf()).param("code", "BM-TRUNG")
                        .param("asOf", DATE.toString()))
                .andExpect(redirectedUrl(household + "?asOf=" + DATE))
                .andExpect(flash().attribute("renameError", "Mã hộ đã tồn tại."))
                .andExpect(flash().attribute("submittedCode", "BM-TRUNG"));
    }

    @Test
    void protectsWritesAndReturnsActionableValidation() throws Exception {
        when(service.createHousehold("BM-H01", 2, 5L, DATE, null, 10L)).thenReturn(1L);
        when(service.createHousehold("BM-H01", 2, null, DATE, null, 10L))
                .thenThrow(new IllegalArgumentException("Hãy chọn chủ hộ."));
        mvc.perform(get(HOUSEHOLDS)).andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(post(HOUSEHOLDS).with(operator())).andExpect(status().isForbidden());
        mvc.perform(post(HOUSEHOLDS).with(operator()).with(csrf()).param("code", "BM-H01")
                        .param("apartmentId", "2").param("start", DATE.toString()))
                .andExpect(redirectedUrl(HOUSEHOLDS + "/them")).andExpect(flash().attribute("error", "Hãy chọn chủ hộ."));
        mvc.perform(post(HOUSEHOLDS).with(operator()).with(csrf()).param("code", "BM-H01")
                        .param("apartmentId", "2").param("headId", "5").param("start", DATE.toString()))
                .andExpect(redirectedUrl(HOUSEHOLDS + "/1?asOf=2026-12-01"));
    }

    @Test
    void findsHouseholdByCodeEvenWhenItsPreviousResidenceIsClosed() throws Exception {
        String api = "/api/cu-tru/ho-khau";
        var occupied = new HouseholdService.BillingResidence(1, "BM-B4-B", 2, "B4-403", 3, DATE.minusDays(1),
                DATE.plusDays(1), AREA, 1);
        when(service.lookupByCode("BM-B4-B", DATE))
                .thenReturn(Optional.of(new HouseholdService.HouseholdAtDate(1, "BM-B4-B", DATE, occupied)));
        when(service.lookupByCode("BM-B4-B", DATE.plusDays(1)))
                .thenReturn(Optional.of(new HouseholdService.HouseholdAtDate(1, "BM-B4-B", DATE.plusDays(1), null)));
        when(service.lookupByCode("MISSING", DATE)).thenReturn(Optional.empty());
        when(service.lookupByCode(" ", DATE)).thenThrow(new IllegalArgumentException("Mã hộ không hợp lệ."));

        mvc.perform(get(api).param("maHo", "BM-B4-B").param("asOf", DATE.toString()))
                .andExpect(redirectedUrlPattern("**/dang-nhap"));
        mvc.perform(get(HOUSEHOLDS).with(operator()).param("maHo", "BM-B4-B").param("asOf", DATE.toString()))
                .andExpect(redirectedUrl(HOUSEHOLDS + "/1?asOf=2026-12-01"));
        mvc.perform(get(api).with(operator()).param("maHo", "BM-B4-B").param("asOf", DATE.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.householdId").value(1))
                .andExpect(jsonPath("$.residence.apartmentCode").value("B4-403"));
        mvc.perform(get(api).with(operator()).param("maHo", "BM-B4-B").param("asOf", DATE.plusDays(1).toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.householdId").value(1))
                .andExpect(jsonPath("$.residence").value(nullValue()));
        mvc.perform(get(api).with(operator()).param("maHo", "MISSING").param("asOf", DATE.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get(api).with(operator()).param("maHo", " ").param("asOf", DATE.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletesUnusedApartmentAndRejectsOccupiedApartment() throws Exception {
        String apartment = APARTMENTS + "/2";
        mvc.perform(post(apartment + "/xoa").with(operator()).param("asOf", DATE.toString()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(service);

        mvc.perform(post(apartment + "/xoa").with(operator()).with(csrf()).param("asOf", DATE.toString()))
                .andExpect(redirectedUrl(APARTMENTS))
                .andExpect(flash().attribute("success", "Đã xóa căn hộ."));
        verify(service).deleteApartment(2);

        doThrow(new IllegalArgumentException("Không thể xóa căn hộ đã có lịch sử cư trú."))
                .when(service).deleteApartment(2);
        mvc.perform(post(apartment + "/xoa").with(operator()).with(csrf()).param("asOf", DATE.toString()))
                .andExpect(redirectedUrl(apartment + "?asOf=" + DATE))
                .andExpect(flash().attribute("error", "Không thể xóa căn hộ đã có lịch sử cư trú."));
    }

    @Test
    void rejectsNonPositiveApartmentFloor() throws Exception {
        doThrow(new IllegalArgumentException("Số tầng phải lớn hơn 0."))
                .when(service).createApartment("302", (short) 0, null, AREA, DATE);
        mvc.perform(post(APARTMENTS).with(operator()).with(csrf())
                        .param("code", "302").param("floor", "0")
                        .param("area", "75.00").param("start", DATE.toString()))
                .andExpect(redirectedUrl(APARTMENTS + "/them"))
                .andExpect(flash().attribute("error", "Số tầng phải lớn hơn 0."));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor operator() {
        var account = new AccountIdentity(10L, "operator", "Nghiệp vụ", AccountIdentity.Role.NGHIEP_VU);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(account, null,
                List.of(new SimpleGrantedAuthority("ROLE_NGHIEP_VU"))));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        var account = new AccountIdentity(11L, "admin", "Quản trị viên", AccountIdentity.Role.CAP_TAI_KHOAN);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(account, null,
                List.of(new SimpleGrantedAuthority("ROLE_CAP_TAI_KHOAN"))));
    }
}
