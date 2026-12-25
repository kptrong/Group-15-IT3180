package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.resident.ResidentFeedback;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;

@Controller
public class ResidentSupportController {
    private static final String FEEDBACK = "/cu-dan/phan-anh";
    private static final String NOTICE = "/cu-dan/thong-bao";
    private static final String QUEUE = "/cu-tru/phan-anh";
    private final ResidentFeedback feedback;
    private final ResidentNotifications notifications;
    private final ResidentPortal portal;

    public ResidentSupportController(ResidentFeedback feedback, ResidentNotifications notifications, ResidentPortal portal) {
        this.feedback = feedback;
        this.notifications = notifications;
        this.portal = portal;
    }

    @GetMapping(FEEDBACK)
    String feedback(@AuthenticationPrincipal AccountIdentity account, @RequestParam(required = false) Long id,
                    Model model) throws SQLException {
        var day = HouseholdService.today();
        var items = feedback.forResident(account.id(), day, id);
        if (id != null && items.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("hasHome", portal.household(account.id(), day).isPresent());
        model.addAttribute("feedback", items);
        model.addAttribute("kinds", ResidentFeedback.Kind.values());
        return ResidentPortalController.view(model, "feedback", "Phản ánh");
    }

    @PostMapping(FEEDBACK)
    String submit(@AuthenticationPrincipal AccountIdentity account, @RequestParam ResidentFeedback.Kind kind,
                  @RequestParam String text, RedirectAttributes redirect) throws SQLException {
        try {
            long id = feedback.submit(account.id(), HouseholdService.today(), kind, text);
            redirect.addFlashAttribute("success", "Đã gửi phản ánh PA-" + id + ".");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:" + FEEDBACK;
    }

    @GetMapping(NOTICE)
    String notices(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("notifications", notifications.list(account.id(), HouseholdService.today()));
        return ResidentPortalController.view(model, "notifications", "Thông báo");
    }

    @PostMapping(NOTICE + "/{id}/doc")
    String markRead(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id) throws SQLException {
        if (!notifications.markRead(account.id(), HouseholdService.today(), id))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return "redirect:" + NOTICE;
    }

    @GetMapping(QUEUE)
    String queue(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("feedback", feedback.queue());
        model.addAttribute("kinds", ResidentFeedback.Kind.values());
        return "feedback-queue";
    }

    @PostMapping(QUEUE + "/{id}/xu-ly")
    String respond(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                   @RequestParam(required = false) ResidentFeedback.Kind kind,
                   @RequestParam ResidentFeedback.State state, @RequestParam(defaultValue = "") String response,
                   RedirectAttributes redirect) throws SQLException {
        try {
            feedback.respond(id, account.id(), state, response, kind);
            redirect.addFlashAttribute("success", "Đã cập nhật phản ánh PA-" + id + ".");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return "redirect:" + QUEUE;
    }
}
