package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ProviderNotices;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

@Controller
public class ProviderNoticeController {
    private static final String NOTICES = "/khoan-thu/thiet-lap/thong-bao";
    private static final String BACK_TO_NOTICES = "redirect:/khoan-thu/thiet-lap#thong-bao";
    private final ProviderNotices notices;
    private final HouseholdService households;

    public ProviderNoticeController(ProviderNotices notices, HouseholdService households) {
        this.notices = notices;
        this.households = households;
    }

    @PostMapping(NOTICES)
    public String save(@RequestParam String providerCode,
                       @RequestParam String serviceCode,
                       @RequestParam String period,
                       @RequestParam String noticeCode,
                       @RequestParam String householdCode,
                       @RequestParam String amount,
                       RedirectAttributes redirect) throws SQLException {
        try {
            long lineId = notices.save(
                    providerCode, serviceCode, YearMonth.parse(period),
                    noticeCode, householdCode, new BigDecimal(amount.trim()));

            redirect.addFlashAttribute("providerNoticeSuccess",
                    "Đã lưu thông báo " + noticeCode.trim() + ". ID dòng nguồn: " + lineId);
        } catch (DateTimeParseException | NumberFormatException ex) {
            redirect.addFlashAttribute("providerNoticeError",
                    "Kiểm tra lại kỳ thu và số tiền. Ví dụ: 2026-12 và 450000.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("providerNoticeError", ex.getMessage());
        }

        return BACK_TO_NOTICES;
    }

    @GetMapping(NOTICES + "/{lineId}/doi-chieu")
    String matchForm(@PathVariable long lineId, @RequestParam(defaultValue = "") String maHo,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        var line = notices.findLine(lineId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy dòng thông báo."));
        model.addAttribute("account", account);
        model.addAttribute("section", "doi-chieu-thong-bao");
        model.addAttribute("pageTitle", "Đối chiếu hộ cho thông báo");
        model.addAttribute("noticeLine", line);
        model.addAttribute("maHo", maHo);
        if ("CHO_DOI_CHIEU".equals(line.status()) && !maHo.isBlank()) {
            try {
                var asOf = YearMonth.parse(line.period()).atDay(1);
                var match = households.lookupByCode(maHo, asOf);
                if (match.isPresent()) model.addAttribute("householdMatch", match.get());
                else model.addAttribute("lookupError", "Không tìm thấy hộ theo mã đã nhập.");
            } catch (IllegalArgumentException invalid) {
                model.addAttribute("lookupError", invalid.getMessage());
            }
        }
        return "workspace";
    }

    @PostMapping(NOTICES + "/{lineId}/doi-chieu")
    String match(@PathVariable long lineId, @RequestParam long householdId,
                 @RequestParam(defaultValue = "") String maHo, RedirectAttributes redirect) throws SQLException {
        try {
            String code = notices.matchHousehold(lineId, householdId);
            redirect.addFlashAttribute("providerNoticeSuccess", "Đã đối chiếu dòng #" + lineId + " với hộ " + code + ".");
            return BACK_TO_NOTICES;
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("providerNoticeError", invalid.getMessage());
            if (!maHo.isBlank()) redirect.addAttribute("maHo", maHo);
            return "redirect:" + NOTICES + "/" + lineId + "/doi-chieu";
        }
    }
}
