package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ScheduleSettings;

@Controller
public class ScheduleController {
    private final ScheduleSettings settings;

    public ScheduleController(ScheduleSettings settings) {
        this.settings = settings;
    }

    @GetMapping("/cau-hinh")
    String page(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("pageTitle", "Cấu hình hệ thống");
        model.addAttribute("section", "cau-hinh");
        model.addAttribute("schedule", settings.current());
        return "workspace";
    }

    @PostMapping("/cau-hinh")
    String update(@AuthenticationPrincipal AccountIdentity account, @RequestParam ScheduleSettings.Mode monthly,
                  @RequestParam ScheduleSettings.Mode annual) throws SQLException {
        settings.save(account, monthly, annual);
        return "redirect:/cau-hinh?daLuu";
    }
}
