package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.MonthlyCharges;

@Controller
public class MonthlyChargeController {
    private final MonthlyCharges charges;

    public MonthlyChargeController(MonthlyCharges charges) {
        this.charges = charges;
    }

    @PostMapping("/khoan-thu/sinh-phieu")
    String generate(@RequestParam String month, @RequestParam(defaultValue = "") String feeCode,
                    @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        String cleanedMonth = month == null ? "" : month.strip();
        String cleanedFeeCode = feeCode == null ? "" : feeCode.strip().toUpperCase(Locale.ROOT);
        model.addAttribute("section", "khoan-thu");
        model.addAttribute("pageTitle", "Khoản thu");
        model.addAttribute("account", identity);
        model.addAttribute("month", cleanedMonth);
        model.addAttribute("feeCode", cleanedFeeCode);
        model.addAttribute("periodLabel", cleanedMonth);
        try {
            YearMonth parsedMonth = YearMonth.parse(cleanedMonth);
            model.addAttribute("month", parsedMonth.toString());
            model.addAttribute("periodLabel", parsedMonth.toString());
            model.addAttribute("result", charges.generate(parsedMonth, cleanedFeeCode, identity.id()));
        } catch (DateTimeParseException invalid) {
            model.addAttribute("error", "Chọn kỳ tháng hợp lệ.");
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("error", invalid.getMessage());
        }
        return "workspace";
    }

    @PostMapping("/khoan-thu/sinh-phieu-nam")
    String generateAnnual(@RequestParam String year, @RequestParam(defaultValue = "") String annualFeeCode,
                          @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        String cleanedYear = year == null ? "" : year.strip();
        String cleanedFeeCode = annualFeeCode == null ? "" : annualFeeCode.strip().toUpperCase(Locale.ROOT);
        model.addAttribute("section", "khoan-thu");
        model.addAttribute("pageTitle", "Khoản thu");
        model.addAttribute("account", identity);
        model.addAttribute("year", cleanedYear);
        model.addAttribute("annualFeeCode", cleanedFeeCode);
        model.addAttribute("periodLabel", "năm " + cleanedYear);
        try {
            int parsedYear = Integer.parseInt(cleanedYear);
            model.addAttribute("result", charges.generateAnnual(parsedYear, cleanedFeeCode, identity.id()));
        } catch (NumberFormatException invalid) {
            model.addAttribute("error", "Nhập năm hợp lệ (1000–9999).");
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("error", invalid.getMessage());
        }
        return "workspace";
    }
}
