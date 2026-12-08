package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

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
        model.addAttribute("section", "khoan-thu");
        model.addAttribute("pageTitle", "Khoản thu");
        model.addAttribute("account", identity);
        model.addAttribute("month", month);
        model.addAttribute("feeCode", feeCode);
        model.addAttribute("periodLabel", month);
        try {
            model.addAttribute("result", charges.generate(YearMonth.parse(month), feeCode.strip(), identity.id()));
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
        model.addAttribute("section", "khoan-thu");
        model.addAttribute("pageTitle", "Khoản thu");
        model.addAttribute("account", identity);
        model.addAttribute("year", year);
        model.addAttribute("annualFeeCode", annualFeeCode);
        model.addAttribute("periodLabel", "năm " + year.strip());
        try {
            int parsedYear = Integer.parseInt(year.strip());
            model.addAttribute("result", charges.generateAnnual(parsedYear, annualFeeCode.strip(), identity.id()));
        } catch (NumberFormatException invalid) {
            model.addAttribute("error", "Nhập năm hợp lệ (1000–9999).");
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("error", invalid.getMessage());
        }
        return "workspace";
    }
}
