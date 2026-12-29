package vn.edu.hust.it3180.bluemoon.web;

import java.time.LocalDateTime;
import java.util.List;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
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
import vn.edu.hust.it3180.bluemoon.billing.ParkingRequests;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.JobStatus;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.TechnicianResponse;
import vn.edu.hust.it3180.bluemoon.payment.ContributionRequests;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.resident.ResidentFeedback;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;
import vn.edu.hust.it3180.bluemoon.notification.ManagerNotifications;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({ManagerNotificationController.class, WorkspaceController.class,
        ParkingRequestReviewController.class, PaymentDeclarationReviewController.class, ResidentSupportController.class})
@Import(SecurityConfiguration.class)
class ManagerNotificationControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean MaintenanceService maintenance;
    @MockitoBean AccountService accounts;
    @MockitoBean PaymentSlips slips;
    @MockitoBean ParkingRequests parking;
    @MockitoBean PaymentDeclarations declarations;
    @MockitoBean ContributionRequests funds;
    @MockitoBean ResidentFeedback feedback;
    @MockitoBean ResidentNotifications notifications;
    @MockitoBean ResidentPortal portal;
    @MockitoBean ManagerNotifications managerNotifications;

    private static final AccountIdentity MANAGER = new AccountIdentity(2, "manager", "Ban quản lý", AccountIdentity.Role.NGHIEP_VU);

    @BeforeEach
    void counts() throws Exception {
        when(managerNotifications.counts(MANAGER)).thenReturn(new ManagerNotifications.Counts(2, 3, 4, 5, 6));
    }

    @Test
    void hubLinksToAllFiveQueuesAndOldQueuesUseTheNotificationNavigation() throws Exception {
        mvc.perform(get("/thong-bao").with(as(MANAGER)))
                .andExpect(redirectedUrl("/cu-tru/yeu-cau-gui-xe"));
        var routes = List.of("/cu-tru/yeu-cau-gui-xe", "/cu-tru/tai-khoan-cu-dan", "/thu-phi/nop-tien",
                "/thong-bao/ky-thuat-vien", "/cu-tru/phan-anh");
        for (var route : routes) {
            var html = mvc.perform(get(route).with(as(MANAGER)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
            var tabs = navigation(html, "Điều hướng thông báo");
            var sidebar = navigation(html, "Điều hướng chính");
            assertThat(sidebar).containsPattern("<a[^>]*href=\"/thong-bao\"[^>]*aria-current=\"page\"")
                    .doesNotContain("href=\"/cu-tru/tai-khoan-cu-dan\"")
                    .contains("aria-label=\"Tổng thông báo cần xử lý\">20</span>");
            assertThat(html).doesNotContain("Nhóm thông báo cần xử lý");
            for (int i = 2; i <= 6; i++) {
                assertThat(tabs).containsPattern("class=\"notification-count\"[^>]*>" + i + "</span>");
            }
            for (var destination : routes) {
                assertThat(tabs).containsOnlyOnce("href=\"" + destination + "\"");
            }
        }
        verify(accounts).pendingRequests(MANAGER);
        verify(parking).pending();
        verify(declarations).reviewQueue();
        verify(funds).queue();
        verify(feedback).queue();
    }

    @Test
    void readFeedbackUsesSessionAccountAndRequiresCsrf() throws Exception {
        String path = "/thong-bao/ky-thuat-vien/8/da-doc";
        mvc.perform(post(path).with(as(MANAGER))).andExpect(status().isForbidden());
        verify(managerNotifications, never()).markResponseRead(any(), anyLong());
        mvc.perform(post(path).with(as(MANAGER)).with(csrf()).param("accountId", "999"))
                .andExpect(redirectedUrl("/thong-bao/ky-thuat-vien"));
        verify(managerNotifications).markResponseRead(MANAGER, 8);
        doThrow(new IllegalArgumentException("Không tìm thấy phản hồi."))
                .when(managerNotifications).markResponseRead(MANAGER, 99);
        mvc.perform(post("/thong-bao/ky-thuat-vien/99/da-doc").with(as(MANAGER)).with(csrf()))
                .andExpect(status().isNotFound());
        for (var role : List.of(AccountIdentity.Role.RESIDENT, AccountIdentity.Role.KY_THUAT_VIEN,
                AccountIdentity.Role.CAP_TAI_KHOAN)) {
            mvc.perform(post(path).with(as(new AccountIdentity(9, "other", "Khác", role))).with(csrf()))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void readFeedbackKeepsHistoryAndHidesZeroCounts() throws Exception {
        when(managerNotifications.counts(MANAGER)).thenReturn(ManagerNotifications.Counts.EMPTY);
        when(managerNotifications.readResponseIds(MANAGER)).thenReturn(java.util.Set.of(8L));
        when(maintenance.technicianResponses(MANAGER)).thenReturn(List.of(
                new TechnicianResponse(8, 5, "KT01", "Kiểm tra máy bơm", "HOAN_THANH", "Đã sửa xong",
                        LocalDateTime.of(2026, 12, 28, 10, 30), JobStatus.HOAN_THANH)));
        mvc.perform(get("/thong-bao/ky-thuat-vien").with(as(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Đã sửa xong")))
                .andExpect(content().string(containsString("Đã đọc")))
                .andExpect(content().string(not(containsString("action=\"/thong-bao/ky-thuat-vien/8/da-doc\""))))
                .andExpect(content().string(not(containsString("class=\"notification-count\""))))
                .andExpect(content().string(containsString("Duyệt gửi xe")))
                .andExpect(content().string(containsString("Thông báo")));
    }

    @Test
    void technicianUpdatesShowOriginalMessageTimeStatusAndLinkWithEscapedText() throws Exception {
        var time = LocalDateTime.of(2026, 12, 28, 10, 30);
        when(maintenance.technicianResponses(MANAGER)).thenReturn(List.of(
                new TechnicianResponse(8, 5, "KT01", "Kiểm tra máy bơm", "HOAN_THANH",
                        "Đã thay van <script>alert(1)</script>", time, JobStatus.HOAN_THANH),
                new TechnicianResponse(7, 5, "KT01", "Kiểm tra máy bơm", "BAT_DAU",
                        "Bắt đầu thực hiện bảo trì.", time.minusHours(1), JobStatus.HOAN_THANH)));
        mvc.perform(get("/thong-bao/ky-thuat-vien").with(as(MANAGER)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Báo hoàn thành")))
                .andExpect(content().string(containsString("Xác nhận đang làm việc")))
                .andExpect(content().string(containsString("28/12/2026 10:30:00")))
                .andExpect(content().string(containsString("href=\"/thiet-bi/cong-viec/5\"")))
                .andExpect(content().string(containsString("Đã thay van &lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>alert(1)</script>"))));
        verify(maintenance).technicianResponses(MANAGER);
    }

    @Test
    void notificationRoutesAreOnlyForManagersAndHandleEmptyResponses() throws Exception {
        mvc.perform(get("/thong-bao/ky-thuat-vien").with(as(MANAGER)))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chưa có phản hồi")));
        clearInvocations(maintenance);
        for (var route : List.of("/thong-bao", "/thong-bao/ky-thuat-vien")) {
            mvc.perform(get(route)).andExpect(redirectedUrlPattern("**/dang-nhap"));
            for (var role : List.of(AccountIdentity.Role.RESIDENT, AccountIdentity.Role.KY_THUAT_VIEN, AccountIdentity.Role.CAP_TAI_KHOAN)) {
                mvc.perform(get(route).with(as(new AccountIdentity(9, "other", "Khác", role))))
                        .andExpect(status().isForbidden());
            }
        }
        verifyNoInteractions(maintenance);
        mvc.perform(get("/tai-khoan").with(as(new AccountIdentity(1, "admin", "Quản trị viên", AccountIdentity.Role.CAP_TAI_KHOAN))))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("aria-label=\"Điều hướng thông báo\""))));
    }

    private static String navigation(String html, String label) {
        var match = Pattern.compile("<nav[^>]*aria-label=\"" + label + "\"[^>]*>(.*?)</nav>", Pattern.DOTALL).matcher(html);
        assertThat(match.find()).as(label).isTrue();
        return match.group(1);
    }

    private static RequestPostProcessor as(AccountIdentity actor) {
        return authentication(UsernamePasswordAuthenticationToken.authenticated(actor, null,
                List.of(new SimpleGrantedAuthority("ROLE_" + actor.role().name()))));
    }
}
