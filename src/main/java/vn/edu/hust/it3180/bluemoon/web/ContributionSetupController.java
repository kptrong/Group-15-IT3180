package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ChargeSetup;

@Controller
public class ContributionSetupController {
    private static final String PAGE = "/dong-gop/thiet-lap";
    private final ChargeSetup setup;

    public ContributionSetupController(ChargeSetup setup) { this.setup = setup; }

    @GetMapping(PAGE)
    String page(@RequestParam(defaultValue = "false") boolean moDot,
                @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        if (moDot) return "redirect:" + PAGE + "/them";
        return render(account, model, false);
    }

    @GetMapping(PAGE + "/them")
    String createForm(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        return render(account, model, true);
    }

    private String render(AccountIdentity account, Model model, boolean creating) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("pageTitle", creating ? "Mở đợt đóng góp" : "Quỹ & đợt đóng góp");
        model.addAttribute("section", "thiet-lap-dong-gop");
        model.addAttribute("campaignCreating", creating);
        model.addAttribute("primaryAction", PAGE + (creating ? "" : "/them"));
        model.addAttribute("primaryActionLabel", creating ? "Về danh sách" : "+ Mở đợt đóng góp");
        model.addAttribute("primaryActionSecondary", creating);
        model.addAttribute("funds", setup.funds());
        if (!creating) model.addAttribute("campaigns", setup.campaigns());
        return "workspace";
    }

    @PostMapping(PAGE + "/dot")
    String openCampaign(@ModelAttribute CampaignForm form, @AuthenticationPrincipal AccountIdentity account,
                        RedirectAttributes redirect) throws SQLException {
        try {
            String choice = form.fundChoice == null ? "" : form.fundChoice.strip().toUpperCase(Locale.ROOT);
            var funds = setup.funds();
            String code;
            String name;
            if ("__NEW__".equals(choice)) {
                code = form.fundCode == null ? "" : form.fundCode.strip().toUpperCase(Locale.ROOT);
                name = form.fundName;
                if (funds.stream().anyMatch(fund -> fund.code().equalsIgnoreCase(code))) {
                    throw new IllegalArgumentException("Mã quỹ đã tồn tại. Hãy chọn quỹ đã có.");
                }
            } else {
                code = choice;
                name = null;
                if (funds.stream().noneMatch(fund -> fund.code().equalsIgnoreCase(choice))) {
                    throw new IllegalArgumentException("Chọn quỹ đã có hoặc Tạo quỹ mới.");
                }
            }
            setup.openCampaign(code, name, form.batchCode, form.batchName, form.purpose,
                    date(form.start, "ngày mở đợt"), date(form.end, "ngày kết thúc đợt"),
                    suggested(form.suggested), account.id());
            redirect.addFlashAttribute("campaignSuccess", "Đã mở đợt đóng góp tự nguyện.");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("campaignError", invalid.getMessage());
            redirect.addFlashAttribute("campaignForm", form);
            return "redirect:" + PAGE + "/them";
        }
        return "redirect:" + PAGE;
    }

    private static LocalDate date(String raw, String label) {
        try {
            return LocalDate.parse(raw == null ? "" : raw);
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Chọn " + label + " hợp lệ.");
        }
    }

    private static BigDecimal suggested(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) return null;
        if (value.length() > 21 || !value.matches("[0-9]+([.,][0-9]+)?")) {
            throw new IllegalArgumentException("Mức gợi ý phải là số, không có dấu phân cách hàng nghìn.");
        }
        return new BigDecimal(value.replace(',', '.'));
    }

    public record CampaignForm(String fundChoice, String fundCode, String fundName, String batchCode,
                               String batchName, String purpose, String start, String end, String suggested) { }
}
