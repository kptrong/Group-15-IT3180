package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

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
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Controller
public class WorkspaceController {
    private final AccountService accounts;

    public WorkspaceController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping({"/", "/{section:cu-tru|khoan-thu|thong-ke}"})
    String workspace(@PathVariable(required = false) String section,
                     @AuthenticationPrincipal AccountIdentity identity, Model model) {
        String current = section == null ? "tong-quan" : section;
        String title = switch (current) {
            case "cu-tru" -> "Cư trú";
            case "khoan-thu" -> "Khoản thu";
            case "thong-ke" -> "Thống kê";
            default -> "Tổng quan";
        };
        return view(model, identity, current, title);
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
