package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ChargeSetup;
import vn.edu.hust.it3180.bluemoon.billing.ProviderNotices;

@Controller
@RequestMapping("/khoan-thu/thiet-lap")
public class ChargeSetupController {
    private static final String REDIRECT = "redirect:/khoan-thu/thiet-lap";
    private final ChargeSetup setup;
    private final ProviderNotices notices;

    public ChargeSetupController(ChargeSetup setup, ProviderNotices notices) {
        this.setup = setup;
        this.notices = notices;
    }

    @GetMapping
    String page(@RequestParam(defaultValue = "") String periodMonth,
                @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("pageTitle", "Thiết lập khoản thu");
        model.addAttribute("section", "thiet-lap-khoan-thu");
        model.addAttribute("rateOptions", setup.rates());
        model.addAttribute("funds", setup.funds());
        model.addAttribute("campaigns", setup.campaigns());
        model.addAttribute("providerNotices", notices.listNotices());
        model.addAttribute("periodMonth", periodMonth);
        try {
            model.addAttribute("periods", setup.periods(periodMonth.isBlank() ? null : month(periodMonth)));
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("periodError", invalid.getMessage());
            model.addAttribute("periods", List.of());
        }
        return "workspace";
    }

    @PostMapping("/don-gia")
    String addRate(@ModelAttribute RateForm form, RedirectAttributes redirect) throws SQLException {
        try {
            setup.addRate(form.code, amount(form.amount, "Đơn giá", false), date(form.start, "ngày hiệu lực"));
            redirect.addFlashAttribute("rateSuccess", "Đã lưu đơn giá mới.");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("rateError", invalid.getMessage());
            redirect.addFlashAttribute("rateForm", form);
        }
        return REDIRECT + "#don-gia";
    }

    @PostMapping("/ky-thu")
    String ensurePeriod(@RequestParam(defaultValue = "") String periodMonth, RedirectAttributes redirect)
            throws SQLException {
        try {
            var period = setup.ensurePeriod(month(periodMonth));
            redirect.addAttribute("periodMonth", period.month().toString());
            redirect.addFlashAttribute("periodSuccess", "Kỳ " + period.month() + " đã sẵn sàng để chọn.");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("periodError", invalid.getMessage());
        }
        return REDIRECT + "#ky-thu";
    }

    @PostMapping("/dot-dong-gop")
    String openCampaign(@ModelAttribute CampaignForm form, @AuthenticationPrincipal AccountIdentity account,
                        RedirectAttributes redirect) throws SQLException {
        try {
            setup.openCampaign(form.fundCode, form.fundName, form.batchCode, form.batchName, form.purpose,
                    date(form.start, "ngày mở đợt"), date(form.end, "ngày kết thúc đợt"),
                    amount(form.suggested, "Mức gợi ý", true), account.id());
            redirect.addFlashAttribute("campaignSuccess", "Đã mở đợt đóng góp tự nguyện.");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("campaignError", invalid.getMessage());
            redirect.addFlashAttribute("campaignForm", form);
        }
        return REDIRECT + "#dot-dong-gop";
    }

    private static YearMonth month(String raw) {
        try {
            return YearMonth.parse(raw);
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Chọn kỳ thu tháng hợp lệ.");
        }
    }

    private static LocalDate date(String raw, String label) {
        try {
            return LocalDate.parse(raw == null ? "" : raw);
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Chọn " + label + " hợp lệ.");
        }
    }

    private static BigDecimal amount(String raw, String label, boolean optional) {
        String value = raw == null ? "" : raw.strip();
        if (optional && value.isEmpty()) return null;
        if (value.length() > 21 || !value.matches("[0-9]+([.,][0-9]+)?")) {
            throw new IllegalArgumentException(label + " phải là số, không có dấu phân cách hàng nghìn.");
        }
        return new BigDecimal(value.replace(',', '.'));
    }

    public record RateForm(String code, String amount, String start) { }

    public record CampaignForm(String fundCode, String fundName, String batchCode, String batchName,
                               String purpose, String start, String end, String suggested) { }
}
