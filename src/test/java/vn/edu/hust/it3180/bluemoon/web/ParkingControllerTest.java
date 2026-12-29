package vn.edu.hust.it3180.bluemoon.web;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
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
import vn.edu.hust.it3180.bluemoon.billing.ParkingRegistrations;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ParkingController.class)
@Import(SecurityConfiguration.class)
class ParkingControllerTest {
    private static final String BASE = "/cu-tru/phuong-tien";
    @Autowired MockMvc mvc;
    @MockitoBean AccountService accounts;
    @MockitoBean ParkingRegistrations parking;
    @MockitoBean HouseholdService households;

    @BeforeEach
    void defaults() throws Exception {
        when(households.households()).thenReturn(List.of(new HouseholdService.Household(1, "BM-H01", null)));
        when(parking.types()).thenReturn(List.of(new ParkingRegistrations.VehicleType(2, "XM", "Xe máy")));
        when(parking.search(anyString(), any(), any(), any())).thenReturn(List.of());
    }

    @Test
    void registrationHasItsOwnPageWhileListKeepsItsFilters() throws Exception {
        mvc.perform(get(BASE).with(manager()).param("bienSo", "29A").param("ky", "2026-12"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("href=\"" + BASE + "/them\"")))
                .andExpect(content().string(not(containsString("name=\"plate\""))));
        verify(parking).search("29A", null, null, java.time.YearMonth.of(2026, 12));
        mvc.perform(get(BASE + "/them").with(manager())).andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"plate\"")))
                .andExpect(content().string(containsString("BM-H01")))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(content().string(not(containsString("id=\"bienSo\""))));
    }

    @Test
    void invalidRegistrationReturnsToTheFormWithSubmittedData() throws Exception {
        when(parking.register("29A-12345", 1L, 2L, LocalDate.of(2026, 12, 1), null))
                .thenThrow(new IllegalArgumentException("Khoảng đăng ký bị chồng lấn."));
        var result = mvc.perform(post(BASE).with(manager()).with(csrf()).param("plate", "29A-12345")
                        .param("householdId", "1").param("typeId", "2").param("start", "2026-12-01"))
                .andExpect(redirectedUrl(BASE + "/them")).andExpect(flash().attributeExists("form", "error")).andReturn();
        mvc.perform(get(BASE + "/them").with(manager()).flashAttrs(result.getFlashMap())).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"29A-12345\"")))
                .andExpect(content().string(containsString("Khoảng đăng ký bị chồng lấn.")));
    }

    @Test
    void savedRegistrationReturnsToFilteredListAndSecurityIsPreserved() throws Exception {
        when(parking.register("29A-12345", 1L, 2L, LocalDate.of(2026, 12, 1), null)).thenReturn("29A12345");
        mvc.perform(post(BASE).with(manager()).with(csrf()).param("plate", "29A-12345")
                        .param("householdId", "1").param("typeId", "2").param("start", "2026-12-01"))
                .andExpect(redirectedUrl(BASE + "?bienSo=29A12345"));
        mvc.perform(post(BASE).with(manager())).andExpect(status().isForbidden());
        for (String role : List.of("CAP_TAI_KHOAN", "RESIDENT", "KY_THUAT_VIEN")) {
            mvc.perform(get(BASE + "/them").with(user("other").roles(role))).andExpect(status().isForbidden());
        }
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor manager() {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                new AccountIdentity(7, "manager", "Ban quản lý", AccountIdentity.Role.NGHIEP_VU), null,
                List.of(new SimpleGrantedAuthority("ROLE_NGHIEP_VU"))));
    }
}
