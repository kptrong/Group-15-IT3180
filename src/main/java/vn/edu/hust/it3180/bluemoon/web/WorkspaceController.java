package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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

    public WorkspaceController(AccountService accounts, PaymentSlips slips) {
        this.accounts = accounts;
        this.slips = slips;
    }

    @GetMapping("/")
    String workspace(@AuthenticationPrincipal AccountIdentity identity, Model model) {
        return view(model, identity, "tong-quan", "Tổng quan");
    }

    @GetMapping("/thong-ke")
    String reporting(@RequestParam(required = false) String ky,
                     @AuthenticationPrincipal AccountIdentity identity,
                     Model model, HttpServletResponse response) throws SQLException {
        try {
            LocalDate today = LocalDate.now(VIETNAM);
            YearMonth month = ky == null ? YearMonth.from(today) : YearMonth.parse(ky);
            if (ky != null && (month.getYear() < 1000 || month.getYear() > 9999 || !month.toString().equals(ky))) {
                throw new DateTimeParseException("Kỳ phí không hợp lệ", ky, 0);
            }
            model.addAttribute("reportMonth", month.toString());
            model.addAttribute("reportTotals", slips.reconcile(month, today));
        } catch (DateTimeParseException invalidMonth) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("reportError", "Chọn kỳ phí theo định dạng YYYY-MM.");
        }
        return view(model, identity, "thong-ke", "Thống kê");
    }

    @GetMapping("/tai-khoan")
    String requests(@AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        model.addAttribute("requests", accounts.pendingRequests(identity));
        return view(model, identity, "tai-khoan", "Cấp tài khoản");
    }

    @PostMapping("/tai-khoan/{requestId}/duyet")
    String approve(@PathVariable long requestId, @AuthenticationPrincipal AccountIdentity identity,
                   Model model) throws SQLException {
        try {
            model.addAttribute("activationCode", accounts.approve(identity, requestId));
        } catch (IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return requests(identity, model);
    }

    @GetMapping("/tai-khoan/{requestId}/duyet-cu-dan")
    String chooseResident(@PathVariable long requestId, @RequestParam(defaultValue = "") String q,
                          @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        var request = accounts.pendingRequests(identity).stream().filter(item -> item.id() == requestId)
                .findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Yêu cầu đã được xử lý hoặc không tồn tại."));
        model.addAttribute("pendingRequest", request);
        model.addAttribute("q", q);
        try {
            model.addAttribute("candidates", accounts.residentCandidates(identity, q, HouseholdService.today()));
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("error", invalid.getMessage());
        }
        return view(model, identity, "duyet-cu-dan", "Duyệt làm tài khoản cư dân");
    }

    @PostMapping("/tai-khoan/{requestId}/duyet-ky-thuat-vien")
    String approveTechnician(@PathVariable long requestId, @AuthenticationPrincipal AccountIdentity identity,
                             Model model) throws SQLException {
        try {
            model.addAttribute("activationCode", accounts.approveTechnician(identity, requestId));
        } catch (IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return requests(identity, model);
    }

    @PostMapping("/tai-khoan/{requestId}/duyet-cu-dan")
    String approveResident(@PathVariable long requestId, @RequestParam(required = false) Long membershipId,
                           @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        try {
            if (membershipId == null) throw new IllegalArgumentException("Hãy chọn nhân khẩu.");
            model.addAttribute("activationCode",
                    accounts.approveResident(identity, requestId, membershipId, HouseholdService.today()));
        } catch (IllegalArgumentException | IllegalStateException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return requests(identity, model);
    }

    @PostMapping("/tai-khoan/{requestId}/tu-choi")
    String reject(@PathVariable long requestId, @RequestParam(defaultValue = "") String reason,
                  @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        try {
            accounts.reject(identity, requestId, reason);
            return "redirect:/tai-khoan?daTuChoi";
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
