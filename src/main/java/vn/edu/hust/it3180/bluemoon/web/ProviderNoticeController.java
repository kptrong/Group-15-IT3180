package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import vn.edu.hust.it3180.bluemoon.billing.ProviderNotices;

@Controller
public class ProviderNoticeController {
    private final ProviderNotices notices;

    public ProviderNoticeController(ProviderNotices notices) {
        this.notices = notices;
    }

    @PostMapping("/khoan-thu/thiet-lap/thong-bao")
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

        return "redirect:/khoan-thu/thiet-lap#thong-bao";
    }
}