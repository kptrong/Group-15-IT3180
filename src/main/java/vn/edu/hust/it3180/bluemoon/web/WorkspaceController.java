package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

@Controller
public class WorkspaceController {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final AccountService accounts;
    private final PaymentSlips slips;

    private final SessionRegistry sessions;
    private static final String RESIDENT_REQUESTS = "/cu-tru/tai-khoan-cu-dan";

    public WorkspaceController(AccountService accounts, PaymentSlips slips, SessionRegistry sessions) {
        this.sessions = sessions;
        this.accounts = accounts;
        this.slips = slips;
    }

    @GetMapping("/")
    String workspace(@RequestParam(required = false) String ky,
                     @AuthenticationPrincipal AccountIdentity identity, Model model,
                     HttpServletResponse response) throws SQLException {
        loadReport(ky, model, response);
        return view(model, identity, "tong-quan", "Tổng quan");
    }

    @GetMapping("/thong-ke")
    String reporting(@RequestParam(required = false) String ky,
                     @AuthenticationPrincipal AccountIdentity identity,
                     Model model, HttpServletResponse response) throws SQLException {
        loadReport(ky, model, response);
        return view(model, identity, "thong-ke", "Thống kê");
    }

    private void loadReport(String ky, Model model, HttpServletResponse response) throws SQLException {
        try {
            LocalDate today = LocalDate.now(VIETNAM);
            YearMonth month = ky == null ? YearMonth.from(today) : YearMonth.parse(ky);
            if (ky != null && (month.getYear() < 1000 || month.getYear() > 9999 || !month.toString().equals(ky))) {
                throw new DateTimeParseException("Kỳ phí không hợp lệ", ky, 0);
            }
            model.addAttribute("reportMonth", month.toString());
            model.addAttribute("reportTotals", slips.reconcile(month, today));
            model.addAttribute("population", slips.populationAt(month.atDay(1)));
        } catch (DateTimeParseException invalidMonth) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("reportError", "Chọn kỳ phí theo định dạng YYYY-MM.");
        }
    }

    @GetMapping({"/tai-khoan", RESIDENT_REQUESTS})
    String requests(@AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        model.addAttribute("requests", accounts.pendingRequests(identity));
        boolean admin = identity.role() == AccountIdentity.Role.CAP_TAI_KHOAN;
        if (admin) model.addAttribute("employees", accounts.employees(identity));
        return view(model, identity, "tai-khoan", admin ? "Quản lý tài khoản" : "Duyệt cư dân và kỹ thuật viên");
    }

    @PostMapping("/tai-khoan/{requestId}/phan-loai")
    String classify(@PathVariable long requestId, @RequestParam AccountService.RequestGroup group,
                    @AuthenticationPrincipal AccountIdentity identity, RedirectAttributes redirect) throws SQLException {
        try {
            accounts.classify(identity, requestId, group);
            redirect.addFlashAttribute("success", "Đã chuyển yêu cầu đến đúng nhóm duyệt.");
        } catch (IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/tai-khoan";
    }

    @PostMapping("/tai-khoan/{employeeId}/khoa")
    String lock(@PathVariable long employeeId, @RequestParam boolean locked,
                @AuthenticationPrincipal AccountIdentity identity, RedirectAttributes redirect) throws SQLException {
        try {
            accounts.setLocked(identity, employeeId, locked);
            if (locked) {
                for (Object principal : sessions.getAllPrincipals()) {
                    if (principal instanceof AccountIdentity user && user.id() == employeeId) {
                        sessions.getAllSessions(user, false).forEach(session -> session.expireNow());
                    }
                }
            }
            redirect.addFlashAttribute("success", locked ? "Đã khóa tài khoản." : "Đã mở khóa tài khoản.");
        } catch (IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/tai-khoan";
    }

    @PostMapping("/tai-khoan/{requestId}/duyet")
    String approve(@PathVariable long requestId, @RequestParam String username, @AuthenticationPrincipal AccountIdentity identity,
                   Model model) throws SQLException {
        try {
            model.addAttribute("issuedLogin", username.strip().toLowerCase(java.util.Locale.ROOT));
            model.addAttribute("activationCode", accounts.approve(identity, requestId, username));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return requests(identity, model);
    }

    @GetMapping(RESIDENT_REQUESTS + "/{requestId}/duyet")
    String chooseResident(@PathVariable long requestId,
                          @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        var request = accounts.pendingRequests(identity).stream().filter(item -> item.id() == requestId && "CU_DAN".equals(item.group()))
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Yêu cầu đã được xử lý hoặc không tồn tại."));
        model.addAttribute("pendingRequest", request);
        model.addAttribute("candidates", accounts.residentCandidates(identity, request.identityNumber(), HouseholdService.today()));
        return view(model, identity, "duyet-cu-dan", "Duyệt làm tài khoản cư dân");
    }

    @PostMapping(RESIDENT_REQUESTS + "/{requestId}/duyet-ky-thuat-vien")
    String approveTechnician(@PathVariable long requestId, @RequestParam String username, @AuthenticationPrincipal AccountIdentity identity,
                             Model model) throws SQLException {
        try {
            model.addAttribute("issuedLogin", username.strip().toLowerCase(java.util.Locale.ROOT));
            model.addAttribute("activationCode", accounts.approveTechnician(identity, requestId, username));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return requests(identity, model);
    }

    @PostMapping(RESIDENT_REQUESTS + "/{requestId}/duyet")
    String approveResident(@PathVariable long requestId, @RequestParam String username, @RequestParam(required = false) Long membershipId,
                           @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        try {
            if (membershipId == null) throw new IllegalArgumentException("Hãy chọn nhân khẩu.");
            model.addAttribute("issuedLogin", username.strip().toLowerCase(java.util.Locale.ROOT));
            model.addAttribute("activationCode",
                    accounts.approveResident(identity, requestId, username, membershipId, HouseholdService.today()));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return requests(identity, model);
    }

    @PostMapping({"/tai-khoan/{requestId}/tu-choi", RESIDENT_REQUESTS + "/{requestId}/tu-choi"})
    String reject(@PathVariable long requestId, @RequestParam(defaultValue = "") String reason,
                  @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        try {
            accounts.reject(identity, requestId, reason);
            return "redirect:" + (identity.role() == AccountIdentity.Role.CAP_TAI_KHOAN
                    ? "/tai-khoan" : RESIDENT_REQUESTS) + "?daTuChoi";
        } catch (IllegalArgumentException | IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
            return requests(identity, model);
        }
    }

    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ResponseBody
    String forbidden() {
        return "Tài khoản không có quyền thực hiện thao tác này.";
    }

    private static String view(Model model, AccountIdentity identity, String section, String title) {
        model.addAttribute("account", identity);
        model.addAttribute("section", section);
        model.addAttribute("pageTitle", title);
        return "workspace";
    }
}
