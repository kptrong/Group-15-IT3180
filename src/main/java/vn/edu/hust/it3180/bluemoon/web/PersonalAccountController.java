package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Controller
@RequestMapping({"/ca-nhan", "/cu-dan/ho-so"})
public class PersonalAccountController {
    private final AccountService accounts;

    public PersonalAccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    String profile(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("section", "ca-nhan");
        model.addAttribute("pageTitle", "Hồ sơ cá nhân");
        model.addAttribute("profile", accounts.profile(account));
        model.addAttribute("profilePath", profilePath(account));
        if (account.role() == AccountIdentity.Role.RESIDENT)
            return ResidentPortalController.view(model, "profile", "Hồ sơ cá nhân");
        return "workspace";
    }

    @PostMapping("/thong-tin")
    String updateProfile(@RequestParam(defaultValue = "") String displayName,
                         @RequestParam(defaultValue = "") String email,
                         @RequestParam(defaultValue = "") String phone,
                         @AuthenticationPrincipal AccountIdentity account, Model model,
                         RedirectAttributes redirect) throws SQLException {
        try {
            accounts.updateProfile(account, displayName, email, phone);
            redirect.addFlashAttribute("profileSuccess", "Đã lưu hồ sơ cá nhân.");
            return "redirect:" + profilePath(account);
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("profileError", invalid.getMessage());
            model.addAttribute("profileForm", new ProfileForm(displayName, email, phone));
            return profile(account, model);
        }
    }

    @PostMapping("/doi-mat-khau")
    String changePassword(@RequestParam(defaultValue = "") String currentPassword,
                          @RequestParam(defaultValue = "") String newPassword,
                          @RequestParam(defaultValue = "") String confirmation,
                          @AuthenticationPrincipal AccountIdentity account, Model model,
                          RedirectAttributes redirect) throws SQLException {
        try {
            accounts.changePassword(account, currentPassword, newPassword, confirmation);
            redirect.addFlashAttribute("passwordSuccess", "Đã đổi mật khẩu.");
            return "redirect:" + profilePath(account);
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("passwordError", invalid.getMessage());
            return profile(account, model);
        }
    }

    private static String profilePath(AccountIdentity account) {
        return account.role() == AccountIdentity.Role.RESIDENT ? "/cu-dan/ho-so" : "/ca-nhan";
    }

    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ResponseBody
    String inactiveAccount() {
        return "Tài khoản không còn hoạt động.";
    }

    public record ProfileForm(String displayName, String email, String phone) { }
}
