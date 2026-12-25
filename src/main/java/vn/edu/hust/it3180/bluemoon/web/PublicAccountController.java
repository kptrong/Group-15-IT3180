package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Controller
public class PublicAccountController {
    private final AccountService accounts;

    public PublicAccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/dang-nhap")
    String signIn(@AuthenticationPrincipal AccountIdentity identity) {
        return identity == null ? "login" : "redirect:" + SecurityConfiguration.homeFor(identity);
    }

    @GetMapping("/dang-ky")
    String registration() {
        return "register";
    }

    @PostMapping("/dang-ky")
    String requestAccount(@RequestParam(defaultValue = "") String identityNumber,
                          @RequestParam(defaultValue = "") String displayName,
                          @RequestParam(defaultValue = "") String email,
                          @RequestParam(defaultValue = "") String phone,
                          @RequestParam AccountService.RequestGroup group, Model model) throws SQLException {
        try {
            accounts.requestAccount(identityNumber, displayName, email, phone, group);
            return "redirect:/dang-ky?daGui";
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
            model.addAttribute("selectedGroup", group.name());
            model.addAttribute("identityNumber", identityNumber);
            model.addAttribute("displayName", displayName);
            model.addAttribute("email", email);
            model.addAttribute("phone", phone);
        }
        return "register";
    }

    @GetMapping("/kich-hoat")
    String activation() {
        return "activate";
    }

    @PostMapping("/kich-hoat")
    String activate(@RequestParam(defaultValue = "") String username,
                    @RequestParam(defaultValue = "") String code,
                    @RequestParam(defaultValue = "") String password,
                    @RequestParam(defaultValue = "") String confirmation, Model model) throws SQLException {
        if (!password.equals(confirmation)) {
            model.addAttribute("error", "Hai mật khẩu đã nhập chưa khớp.");
            return "activate";
        }
        try {
            if (accounts.activate(username, code.strip(), password)) {
                return "redirect:/dang-nhap?daKichHoat";
            }
            model.addAttribute("error", "Mã kích hoạt không hợp lệ hoặc đã hết hạn.");
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
        }
        return "activate";
    }
}
