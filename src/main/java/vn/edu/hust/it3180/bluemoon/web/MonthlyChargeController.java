package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Locale;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.MonthlyCharges;

@Controller
public class MonthlyChargeController {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private final MonthlyCharges charges;

    public MonthlyChargeController(MonthlyCharges charges) {
        this.charges = charges;
    }

    @GetMapping("/khoan-thu")
    String monthlyPage(@RequestParam(required = false) String month,
                       @RequestParam(defaultValue = "") String feeCode,
                       @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        generationPage(identity, model, false, normalize(feeCode));
        model.addAttribute("month", month == null ? YearMonth.now(VIETNAM).toString() : month);
        return "workspace";
    }

    @GetMapping("/khoan-thu/sinh-phieu-nam")
    String annualPage(@AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        generationPage(identity, model, true, "");
        model.addAttribute("year", YearMonth.now(VIETNAM).getYear());
        return "workspace";
    }

    @GetMapping("/khoan-thu/lich-su-sinh-phieu")
    String history(@RequestParam(defaultValue = "") String ky,
                   @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        historyPage(identity, model);
        String period = ky.strip();
        model.addAttribute("historyPeriod", period);
        try {
            model.addAttribute("historyRuns", charges.history(period));
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("historyError", invalid.getMessage());
        }
        return "workspace";
    }

    @GetMapping("/khoan-thu/lich-su-sinh-phieu/{id}")
    String historyDetails(@PathVariable long id,
                          @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        var details = charges.historyDetails(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy lần sinh phiếu."));
        historyPage(identity, model);
        model.addAttribute("historyDetails", details);
        return "workspace";
    }

    private static void historyPage(AccountIdentity identity, Model model) {
        model.addAttribute("section", "lich-su-sinh-phieu");
        model.addAttribute("pageTitle", "Lịch sử lần sinh phiếu");
        model.addAttribute("account", identity);
    }

    @PostMapping("/khoan-thu/sinh-phieu/xem-truoc")
    String preview(@RequestParam String month, @RequestParam(defaultValue = "") String feeCode,
                   @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        String period = month.strip();
        String code = normalize(feeCode);
        model.addAttribute("section", "xem-truoc-sinh-phieu");
        model.addAttribute("pageTitle", "Xem trước kết quả sinh phiếu");
        model.addAttribute("account", identity);
        model.addAttribute("month", period);
        model.addAttribute("feeCode", code);
        try {
            model.addAttribute("previewItems", charges.previewMonthly(YearMonth.parse(period), code));
        } catch (DateTimeParseException invalid) {
            model.addAttribute("error", "Chọn kỳ tháng hợp lệ.");
        } catch (IllegalArgumentException invalid) {
            model.addAttribute("error", invalid.getMessage());
        }
        return "workspace";
    }

    @PostMapping("/khoan-thu/sinh-phieu")
    String generate(@RequestParam String month, @RequestParam(defaultValue = "") String feeCode,
                    @AuthenticationPrincipal AccountIdentity identity, Model model) throws SQLException {
        String cleanedMonth = month == null ? "" : month.strip();
        String cleanedFeeCode = normalize(feeCode);
        generationPage(identity, model, false, cleanedFeeCode);
        model.addAttribute("month", cleanedMonth);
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
        String cleanedFeeCode = normalize(annualFeeCode);
        generationPage(identity, model, true, cleanedFeeCode);
        model.addAttribute("year", cleanedYear);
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

    private void generationPage(AccountIdentity identity, Model model, boolean annual, String feeCode) throws SQLException {
        model.addAttribute("section", annual ? "khoan-thu-nam" : "khoan-thu");
        model.addAttribute("pageTitle", "Khoản thu");
        model.addAttribute("account", identity);
        model.addAttribute("feeCode", feeCode);
        model.addAttribute("generationFees", charges.generationFeeChoices(annual));
    }

    private static String normalize(String code) {
        return code == null ? "" : code.strip().toUpperCase(Locale.ROOT);
    }
}
