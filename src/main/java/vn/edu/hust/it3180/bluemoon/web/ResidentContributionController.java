package vn.edu.hust.it3180.bluemoon.web;

import java.io.IOException;
import java.sql.SQLException;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.payment.ContributionRequests;
import vn.edu.hust.it3180.bluemoon.payment.TransferDemoQr;
import static vn.edu.hust.it3180.bluemoon.household.HouseholdService.today;

@Controller
@RequestMapping("/cu-dan/dong-gop")
public class ResidentContributionController {
    private static final String BACK = "redirect:/cu-dan/dong-gop";
    private final ContributionRequests requests;

    public ResidentContributionController(ContributionRequests requests) { this.requests = requests; }

    @GetMapping
    String page(@AuthenticationPrincipal AccountIdentity actor, @RequestParam(required = false) Long draft,
                Model model) throws SQLException {
        try {
            model.addAttribute("funds", requests.page(actor.id(), today()));
            if (draft != null) model.addAttribute("draft", requests.draft(actor.id(), today(), draft).orElse(null));
        } catch (IllegalStateException ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return ResidentPortalController.view(model, "funds", "Góp quỹ tự nguyện");
    }

    @GetMapping(value="/{id}/qr.png", produces="image/png")
    ResponseEntity<byte[]> qr(@AuthenticationPrincipal AccountIdentity actor, @PathVariable long id)
            throws SQLException, IOException {
        try {
            var draft = requests.draft(actor.id(), today(), id);
            if (draft.isPresent()) return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(TransferDemoQr.png(draft.get().amount(), draft.get().reference()));
        } catch (IllegalStateException noHome) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.notFound().build();
    }

    @PostMapping("/{batch}/gui")
    String send(@AuthenticationPrincipal AccountIdentity actor, @PathVariable long batch,
                @RequestParam String amount, @RequestParam String method,
                @RequestParam(required=false) String reference, @RequestParam(required=false) String content,
                RedirectAttributes redirect) throws SQLException {
        try {
            var draft = requests.submit(actor.id(), today(), batch, ResidentPortalController.parseAmount(amount),
                    method, reference, content);
            if (draft.isPresent()) return BACK + "?draft=" + draft.get();
            redirect.addFlashAttribute("success", "Đã gửi yêu cầu góp quỹ cho Ban quản lý.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return BACK;
    }

    @PostMapping("/{id}/huy")
    String withdraw(@AuthenticationPrincipal AccountIdentity actor, @PathVariable long id,
                    RedirectAttributes redirect) throws SQLException {
        try {
            if (requests.withdraw(actor.id(), today(), id)) redirect.addFlashAttribute("success", "Đã hủy yêu cầu góp quỹ.");
            else redirect.addFlashAttribute("error", "Không có yêu cầu chờ duyệt phù hợp.");
        } catch (IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return BACK;
    }
}
