package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ParkingRequests;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

@Controller
@RequestMapping("/cu-tru/yeu-cau-gui-xe")
public class ParkingRequestReviewController {
    private final ParkingRequests requests;

    public ParkingRequestReviewController(ParkingRequests requests) {
        this.requests = requests;
    }

    @GetMapping
    String queue(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("requests", requests.pending());
        return "parking-requests";
    }

    @PostMapping("/{id}/duyet")
    String approve(@PathVariable long id, @RequestParam(defaultValue = "") String start,
                   @AuthenticationPrincipal AccountIdentity account, RedirectAttributes redirect) throws SQLException {
        LocalDate actualStart;
        try {
            actualStart = LocalDate.parse(start);
        } catch (DateTimeParseException invalid) {
            redirect.addFlashAttribute("error", "Hãy nhập ngày bắt đầu thực tế hợp lệ.");
            return "redirect:/cu-tru/yeu-cau-gui-xe";
        }
        return review(id, account, actualStart, null, redirect);
    }

    @PostMapping("/{id}/tu-choi")
    String reject(@PathVariable long id, @RequestParam(defaultValue = "") String reason,
                  @AuthenticationPrincipal AccountIdentity account, RedirectAttributes redirect) throws SQLException {
        return review(id, account, null, reason, redirect);
    }

    private String review(long id, AccountIdentity account, LocalDate start, String reason,
                          RedirectAttributes redirect) throws SQLException {
        try {
            requests.review(id, account.id(), HouseholdService.today(), start, reason);
            redirect.addFlashAttribute("success", "Đã xử lý yêu cầu GX-" + id + ".");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/cu-tru/yeu-cau-gui-xe";
    }
}
