package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService;
import vn.edu.hust.it3180.bluemoon.notification.ManagerNotifications;

@Controller
public class ManagerNotificationController {
    private final MaintenanceService maintenance;
    private final ManagerNotifications notifications;

    public ManagerNotificationController(MaintenanceService maintenance, ManagerNotifications notifications) {
        this.maintenance = maintenance;
        this.notifications = notifications;
    }

    @GetMapping("/thong-bao")
    String overview(@AuthenticationPrincipal AccountIdentity account, Model model) {
        prepare(account, model, false);
        return "redirect:/cu-tru/yeu-cau-gui-xe";
    }

    @GetMapping("/thong-bao/ky-thuat-vien")
    String technicianResponses(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        prepare(account, model, true);
        try {
            model.addAttribute("responses", maintenance.technicianResponses(account));
            model.addAttribute("readResponseIds", notifications.readResponseIds(account));
        } catch (SecurityException forbidden) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        return "manager-notifications";
    }

    @PostMapping("/thong-bao/ky-thuat-vien/{eventId}/da-doc")
    String markRead(@AuthenticationPrincipal AccountIdentity account, @PathVariable long eventId) throws SQLException {
        try {
            notifications.markResponseRead(account, eventId);
        } catch (SecurityException forbidden) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        } catch (IllegalArgumentException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage());
        }
        return "redirect:/thong-bao/ky-thuat-vien";
    }

    private static void prepare(AccountIdentity account, Model model, boolean responses) {
        if (account == null || !MaintenanceService.manager(account)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        model.addAttribute("account", account);
        model.addAttribute("technicianResponses", responses);
    }
}
