package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.ContributionRequests;

@Controller
@RequestMapping("/thu-phi/nop-tien")
public class PaymentDeclarationReviewController {
    private final PaymentDeclarations declarations;

    private final ContributionRequests funds;

    public PaymentDeclarationReviewController(PaymentDeclarations declarations, ContributionRequests funds) {
        this.funds = funds;
        this.declarations = declarations;
    }

    @GetMapping
    String queue(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("section", "thu-phi");
        model.addAttribute("pageTitle", "Duyệt khai báo nộp tiền");
        model.addAttribute("fundEntries", funds.queue());
        model.addAttribute("entries", declarations.reviewQueue());
        return "payment-declaration-review";
    }

    @PostMapping("/dong-gop/{id}")
    String reviewFund(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                      @RequestParam String decision, @RequestParam(required = false) String reason,
                      RedirectAttributes redirect) throws SQLException {
        try {
            if (!"approve".equals(decision) && !"reject".equals(decision)) {
                throw new IllegalArgumentException("Chọn duyệt hoặc từ chối.");
            }
            boolean changed = funds.review(id, account.id(), HouseholdService.today(), "approve".equals(decision), reason);
            redirect.addFlashAttribute("success", changed ? "Đã xử lý góp quỹ GQ-" + id + "." : "Yêu cầu đã được xử lý.");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/thu-phi/nop-tien";
    }

    @PostMapping("/{id}")
    String review(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                  @RequestParam String decision, @RequestParam(required = false) String reason,
                  RedirectAttributes redirect) throws SQLException {
        try {
            boolean approve = switch (decision) {
                case "approve" -> true;
                case "reject" -> false;
                default -> throw new IllegalArgumentException("Chọn duyệt hoặc từ chối.");
            };
            boolean changed = declarations.review(id, account.id(), HouseholdService.today(), approve, reason);
            redirect.addFlashAttribute("success", changed ? "Đã xử lý khai báo NT-" + id + "."
                    : "Khai báo NT-" + id + " đã được xử lý trước đó.");
        } catch (PaymentDeclarations.DeclarationNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage());
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:/thu-phi/nop-tien";
    }
}
