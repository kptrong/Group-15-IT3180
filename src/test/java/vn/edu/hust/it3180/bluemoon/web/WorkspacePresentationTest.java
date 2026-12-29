package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;
import vn.edu.hust.it3180.bluemoon.billing.ParkingRegistrations;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.JobStatus;
import vn.edu.hust.it3180.bluemoon.notification.ManagerNotifications.Counts;
import vn.edu.hust.it3180.bluemoon.payment.Contributions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Visual fixtures are confined to this test application; never exposed by the production app. */
@SpringBootTest(classes = WorkspacePresentationTest.Fixtures.class)
@AutoConfigureMockMvc(addFilters = false)
class WorkspacePresentationTest {
    @Autowired MockMvc mvc;

    @Test
    void sharedShellRendersForAllFourActorsWithoutLeakingManagerMenus() throws Exception {
        for (var role : AccountIdentity.Role.values()) {
            String html = render(role, "home");
            assertThat(html).contains("/css/workspace.css", "/js/workspace.js", "/css/workspace-icons.svg#",
                    "sidebar-group-label", "action=\"/dang-xuat\"", "name=\"_csrf\"", "aria-label=\"Đăng xuất\"");
            if (role == AccountIdentity.Role.RESIDENT || role == AccountIdentity.Role.KY_THUAT_VIEN) {
                assertThat(html).doesNotContain("href=\"/thu-phi\"", "href=\"/khoan-thu\"", "href=\"/tai-khoan\"");
            }
            if (role != AccountIdentity.Role.NGHIEP_VU) assertThat(html).doesNotContain("id=\"overview-tasks\"");
            if (role == AccountIdentity.Role.RESIDENT) assertThat(html).contains("Cổng cư dân", "Phiếu phí của tôi");
            if (role == AccountIdentity.Role.KY_THUAT_VIEN) assertThat(html).contains("Công việc của tôi", "Lọc lịch");
            if (role == AccountIdentity.Role.NGHIEP_VU) assertThat(html).contains("Tổng đã thu", "3.820.000 đồng", "value=\"56\"");
            preview(role.name().toLowerCase(), html);
        }
    }

    @Test
    void sharedFormAndTableKeepTheExistingFilterAndBusinessDestinations() throws Exception {
        String html = render(AccountIdentity.Role.NGHIEP_VU, "funds");
        assertThat(html).contains("action=\"/dong-gop\"", "method=\"get\"", "name=\"quy\"", "name=\"dot\"",
                "name=\"tu\"", "name=\"den\"", "name=\"ho\"", "BM-H01", "50.000", "<table>",
                "href=\"/dong-gop/thiet-lap\"")
                .doesNotContain("Duyệt yêu cầu góp tiền", "href=\"/khoan-thu/thiet-lap#dot-dong-gop\"");
        preview("contributions", html);
    }

    @Test
    void managementListsAndCreateFormsRenderAsSeparateScreens() throws Exception {
        for (String module : List.of("residents", "parking")) {
            String list = render(AccountIdentity.Role.NGHIEP_VU, module + "-list");
            String form = render(AccountIdentity.Role.NGHIEP_VU, module + "-create");
            assertThat(list).contains("page-heading", "list-results", "table-wrap").doesNotContain("class=\"panel management-form\"");
            assertThat(form).contains("class=\"panel management-form\"", "name=\"_csrf\"", "Về danh sách")
                    .doesNotContain("class=\"panel list-results\"");
            preview(module + "-list", list);
            preview(module + "-create", form);
        }
    }

    @Test
    void overviewLinksEachPendingQueueWithItsActualCount() throws Exception {
        String tasks = overviewTasks(render(AccountIdentity.Role.NGHIEP_VU, "all-tasks"));
        assertThat(tasks).contains("Việc cần xử lý", "15 yêu cầu cần xử lý",
                "không phụ thuộc kỳ phí đang xem", "href=\"/cu-tru/yeu-cau-gui-xe\"",
                "href=\"/cu-tru/tai-khoan-cu-dan\"", "href=\"/thu-phi/nop-tien\"",
                "href=\"/thong-bao/ky-thuat-vien\"", "href=\"/cu-tru/phan-anh\"",
                "nộp phí và đóng góp tự nguyện");
        var counts = java.util.regex.Pattern.compile("class=\"overview-task-count\"[^>]*>([0-9]+)</span>")
                .matcher(tasks).results().map(match -> match.group(1)).toList();
        assertThat(counts).containsExactly("1", "2", "3", "4", "5");
    }

    @Test
    void overviewHidesEmptyQueuesInsteadOfShowingZero() throws Exception {
        String tasks = overviewTasks(render(AccountIdentity.Role.NGHIEP_VU, "home"));
        assertThat(tasks).contains("2 yêu cầu cần xử lý", "href=\"/cu-tru/yeu-cau-gui-xe\"",
                "href=\"/thu-phi/nop-tien\"")
                .doesNotContain("href=\"/cu-tru/tai-khoan-cu-dan\"", "href=\"/thong-bao/ky-thuat-vien\"",
                        "href=\"/cu-tru/phan-anh\"", ">0</span>", "Không có yêu cầu cần xử lý.");
    }

    @Test
    void overviewShowsEmptyStateWhenAllQueuesAreClear() throws Exception {
        String html = render(AccountIdentity.Role.NGHIEP_VU, "no-tasks");
        assertThat(html).contains("Tổng đã thu", "Tỷ lệ thu", "Còn phải thu", "Hộ gia đình");
        assertThat(overviewTasks(html)).contains("Không có yêu cầu cần xử lý.")
                .doesNotContain("class=\"overview-task\"", "class=\"overview-task-count\"", "0 yêu cầu");
    }

    private static String overviewTasks(String html) {
        int start = html.indexOf("<section class=\"panel overview-tasks\"");
        assertThat(start).isGreaterThanOrEqualTo(0);
        return html.substring(start, html.indexOf("</section>", start));
    }

    private String render(AccountIdentity.Role role, String screen) throws Exception {
        return mvc.perform(get("/appearance-fixture").param("role", role.name()).param("screen", screen).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static void preview(String name, String html) throws Exception {
        if (Boolean.getBoolean("bluemoon.ui.preview")) {
            var root = Path.of("target", "ui-preview");
            Files.createDirectories(root);
            Files.writeString(root.resolve(name + ".html"), html.replace("</body>",
                    "<p style=\"position:fixed;bottom:8px;right:8px;z-index:100;padding:6px 10px;background:#fff;border:1px solid #ddd;border-radius:8px;font:12px system-ui\">Xem trước · Dữ liệu kiểm thử</p></body>"));
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @Import(Pages.class)
    static class Fixtures { }

    @Controller
    static class Pages {
        @GetMapping("/appearance-fixture")
        String render(@RequestParam AccountIdentity.Role role, @RequestParam String screen, Model model) {
            var date = LocalDate.of(2026, 12, 29);
            model.addAttribute("account", new AccountIdentity(1, "fixture", "Tài khoản kiểm thử", role));
            model.addAttribute("managerNotificationCounts", switch (screen) {
                case "all-tasks" -> new Counts(1, 2, 3, 4, 5);
                case "no-tasks" -> Counts.EMPTY;
                default -> new Counts(1, 0, 1, 0, 0);
            });
            model.addAttribute("pageTitle", "Tổng quan");
            model.addAttribute("section", "tong-quan");
            model.addAttribute("reportMonth", "2026-12");
            model.addAttribute("reportTotals", new PaymentSlips.Reconciliation(YearMonth.of(2026, 12), 6,
                    new BigDecimal("3820000"), new BigDecimal("3060000"), BigDecimal.ZERO, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, 2, 4, 0, 0, 0, 0));
            model.addAttribute("population", new PaymentSlips.Population(5, 5));
            if (screen.startsWith("residents-")) {
                model.addAttribute("creating", screen.endsWith("create"));
                model.addAttribute("pageTitle", "Nhân khẩu");
                model.addAttribute("section", "cu-tru");
                model.addAttribute("fieldErrors", java.util.Map.of());
                model.addAttribute("query", "");
                model.addAttribute("residents", List.of(
                        new ResidentService.Resident(10, "Nguyễn Minh An", "990000000001", LocalDate.of(1990, 4, 12), "0900000001", null),
                        new ResidentService.Resident(11, "Trần Thu Hà", "990000000002", LocalDate.of(1993, 9, 25), null, null)));
                return "residents";
            }
            if (screen.startsWith("parking-")) {
                model.addAttribute("creating", screen.endsWith("create"));
                model.addAttribute("pageTitle", "Gửi xe");
                model.addAttribute("today", date);
                model.addAttribute("bienSo", ""); model.addAttribute("ky", "2026-12");
                model.addAttribute("households", List.of(new HouseholdService.Household(1, "BM-H01", null)));
                model.addAttribute("types", List.of(new ParkingRegistrations.VehicleType(1, "XM", "Xe máy"), new ParkingRegistrations.VehicleType(2, "OT", "Ô tô")));
                model.addAttribute("registrations", List.of(new ParkingRegistrations.Registration(1, "29A-12345", "BM-H01", "Ô tô", date.minusMonths(1), null, 1L, false)));
                return "parking";
            }
            if (role == AccountIdentity.Role.RESIDENT) {
                model.addAttribute("residentName", "Cư dân kiểm thử"); model.addAttribute("unreadCount", 2);
                model.addAttribute("section", "home"); model.addAttribute("pageTitle", "Trang chủ cư dân");
                model.addAttribute("hasHome", true); model.addAttribute("recentBills", List.of());
                model.addAttribute("parkingRequests", List.of());
                return "resident-portal";
            }
            if (role == AccountIdentity.Role.KY_THUAT_VIEN) {
                model.addAttribute("pageTitle", "Công việc của tôi"); model.addAttribute("section", "jobs");
                model.addAttribute("manager", false); model.addAttribute("from", ""); model.addAttribute("to", "");
                model.addAttribute("state", ""); model.addAttribute("jobStatuses", JobStatus.values());
                model.addAttribute("listPath", "/ky-thuat/cong-viec"); model.addAttribute("jobBase", "/ky-thuat/cong-viec");
                model.addAttribute("jobs", List.of()); model.addAttribute("now", LocalDateTime.of(2026, 12, 29, 9, 0));
                return "maintenance-jobs";
            }
            if (screen.equals("funds")) {
                model.addAttribute("pageTitle", "Đóng góp tự nguyện"); model.addAttribute("section", "dong-gop");
                model.addAttribute("funds", List.of(new Contributions.Fund("KH", "Khuyến học")));
                model.addAttribute("batches", List.of(new Contributions.Batch(5, "KH-1226", "Hỗ trợ học sinh", "Khuyến học",
                        date.withDayOfMonth(1), date.withDayOfMonth(31), new BigDecimal("50000"), true, 1, 1, new BigDecimal("50000"))));
                model.addAttribute("selectedBatches", List.of());
                model.addAttribute("dot", List.of()); model.addAttribute("quy", ""); model.addAttribute("ho", "");
                model.addAttribute("stats", new Contributions.Stats(new BigDecimal("50000"), 1, 1,
                        List.of(new Contributions.StatEntry("BM-H01", "KH-1226", "KH", new BigDecimal("50000"), date, "Quản lý kiểm thử")), List.of("BM-H02"), date));
                return "contributions";
            }
            return "workspace";
        }
    }
}
