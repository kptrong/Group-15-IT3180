package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.payment.Contributions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentActions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;

/**
 * TV06 · Thu phí và điều chỉnh phiếu.
 * Ban quản lý thực hiện các thao tác ghi. Quản trị viên chỉ đọc báo cáo và chi tiết phiếu.
 */
@Controller
public class PaymentController {
    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");

    private final PaymentSlips slips;
    private final PaymentActions actions;
    private final Contributions contributions;

    public PaymentController(PaymentSlips slips, PaymentActions actions, Contributions contributions) {
        this.slips = slips;
        this.actions = actions;
        this.contributions = contributions;
    }

    // ---- Tuần 1 · Tra cứu ----

    @GetMapping("/thu-phi")
    String lookup(@RequestParam(required = false) String ho, @RequestParam(required = false) String ky,
                  @RequestParam(required = false) String trangThai, @RequestParam(required = false) String loai,
                  @RequestParam(defaultValue = "") String q,
                  @AuthenticationPrincipal AccountIdentity account, Model model, HttpServletResponse response)
            throws SQLException {
        // Giữ các liên kết lọc phiếu từ báo cáo, hồ sơ hộ và màn hình của quản trị viên.
        if (account.role() == AccountIdentity.Role.CAP_TAI_KHOAN || ho != null || trangThai != null || loai != null) {
            return list(ho, ky, trangThai, loai, account, model, response, false);
        }
        common(model, account, "Tình trạng nộp phí");
        model.addAttribute("q", q.strip());
        try {
            YearMonth period = PaymentSlips.Filter.parse(q, ky, null, null).month();
            if (period == null) period = YearMonth.from(today());
            model.addAttribute("ky", period.toString());
            model.addAttribute("homes", slips.households(period, q));
        } catch (IllegalArgumentException invalid) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("error", invalid.getMessage());
            model.addAttribute("homes", List.of());
        }
        return "payment-households";
    }

    @GetMapping("/thu-phi/quan-ly")
    String management(@RequestParam(required = false) String ho, @RequestParam(required = false) String ky,
                       @RequestParam(required = false) String trangThai, @RequestParam(required = false) String loai,
                       @AuthenticationPrincipal AccountIdentity account, Model model, HttpServletResponse response)
            throws SQLException {
        return list(ho, ky, trangThai, loai, account, model, response, true);
    }

    private String list(String ho, String ky, String trangThai, String loai, AccountIdentity account,
                        Model model, HttpServletResponse response, boolean manage) throws SQLException {
        LocalDate today = today();
        common(model, account, manage ? "Quản lý phiếu" : "Tra cứu phiếu thu");
        model.addAttribute("manage", manage);
        model.addAttribute("loai", loai == null ? "" : loai.strip().toUpperCase(java.util.Locale.ROOT));
        model.addAttribute("feeTypes", slips.feeTypes());
        model.addAttribute("ho", ho == null ? "" : ho);
        model.addAttribute("ky", ky == null ? "" : ky);
        model.addAttribute("trangThai", trangThai == null ? "" : trangThai);
        model.addAttribute("statuses", PaymentSlips.Status.values());
        model.addAttribute("asOf", today);

        List<PaymentSlips.Slip> result;
        try {
            result = slips.search(PaymentSlips.Filter.parse(ho, ky, trangThai, loai), today);
        } catch (IllegalArgumentException invalid) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("error", invalid.getMessage());
            result = List.of();
        }
        model.addAttribute("slips", result);
        model.addAttribute("summary", PaymentSlips.summarize(result));
        model.addAttribute("limited", result.size() >= PaymentSlips.LIMIT);
        return "payments";
    }

    // ---- Tuần 2–3 · Chi tiết phiếu, thu, sửa, hủy, sai lệch ----

    @GetMapping("/thu-phi/{id:\\d+}")
    String detail(@PathVariable long id, @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        return renderDetail(id, account, model, null, false);
    }

    @GetMapping("/thu-phi/quan-ly/{id:\\d+}")
    String manage(@PathVariable long id, @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        return renderDetail(id, account, model, null, true);
    }

    @PostMapping("/thu-phi/{id:\\d+}/sua")
    String edit(@PathVariable long id, @RequestParam String soTien, @RequestParam(required = false) LocalDate hanNop,
                @RequestParam(required = false) String ghiChu, @RequestParam(defaultValue = "") String lyDo,
                @AuthenticationPrincipal AccountIdentity account, Model model, HttpServletResponse response)
            throws SQLException {
        try {
            actions.edit(id, parseAmount(soTien), hanNop, ghiChu, lyDo, account.id());
            return "redirect:/thu-phi/quan-ly/" + id + "?daSua";
        } catch (PaymentActions.SlipNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage());
        } catch (IllegalArgumentException | IllegalStateException rejected) {
            return reject(id, account, model, response, rejected);
        }
    }

    @PostMapping("/thu-phi/{id:\\d+}/huy")
    String cancel(@PathVariable long id, @RequestParam(defaultValue = "") String lyDo,
                  @AuthenticationPrincipal AccountIdentity account, Model model, HttpServletResponse response)
            throws SQLException {
        try {
            actions.cancel(id, lyDo, account.id());
            return "redirect:/thu-phi/quan-ly/" + id + "?daHuy";
        } catch (PaymentActions.SlipNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage());
        } catch (IllegalArgumentException | IllegalStateException rejected) {
            return reject(id, account, model, response, rejected);
        }
    }

    @PostMapping("/thu-phi/{id:\\d+}/sai-lech")
    String discrepancy(@PathVariable long id, @RequestParam(defaultValue = "") String lyDo,
                       @AuthenticationPrincipal AccountIdentity account, Model model, HttpServletResponse response)
            throws SQLException {
        try {
            actions.flagDiscrepancy(id, lyDo, account.id());
            return "redirect:/thu-phi/quan-ly/" + id + "?daGhiSaiLech";
        } catch (PaymentActions.SlipNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage());
        } catch (IllegalArgumentException | IllegalStateException rejected) {
            return reject(id, account, model, response, rejected);
        }
    }

    // ---- Tuần 2 · Đóng góp tự nguyện ----

    @GetMapping("/thu-phi/dong-gop")
    String contributions(@RequestParam(required = false) Long dot, @AuthenticationPrincipal AccountIdentity account,
                         Model model) throws SQLException {
        return renderContributions(dot, account, model);
    }

    @GetMapping("/thu-phi/dong-gop/thong-ke")
    String contributionStats(@RequestParam(required = false) String quy,
                             @RequestParam(required = false) List<Long> dot,
                             @RequestParam(required = false) LocalDate tu,
                             @RequestParam(required = false) LocalDate den,
                             @RequestParam(required = false) String ho,
                             @AuthenticationPrincipal AccountIdentity account, Model model,
                             HttpServletResponse response) throws SQLException {
        common(model, account, "Thống kê đóng góp");
        model.addAttribute("funds", contributions.funds());
        model.addAttribute("batches", contributions.batches());
        model.addAttribute("quy", quy == null ? "" : quy.strip().toUpperCase(java.util.Locale.ROOT));
        model.addAttribute("dot", dot == null ? List.of() : dot);
        model.addAttribute("tu", tu);
        model.addAttribute("den", den);
        model.addAttribute("ho", ho == null ? "" : ho);
        try {
            var filter = Contributions.StatsFilter.parse(quy, dot, tu, den, ho);
            model.addAttribute("stats", contributions.stats(filter, today()));
        } catch (IllegalArgumentException invalid) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("error", invalid.getMessage());
        }
        return "contribution-stats";
    }

    // ---- Tuần 4 · Đối soát ----

    @GetMapping("/thu-phi/doi-soat")
    String reconcile(@RequestParam(required = false) String ky, @AuthenticationPrincipal AccountIdentity account,
                     Model model, HttpServletResponse response) throws SQLException {
        LocalDate today = today();
        common(model, account, "Đối soát thu phí");
        model.addAttribute("asOf", today);
        try {
            YearMonth month = ky == null || ky.isBlank() ? YearMonth.from(today)
                    : PaymentSlips.Filter.parse(null, ky, null).month();
            var comparison = slips.compareMonth(month, today);
            var totals = comparison.totals();
            var listed = comparison.listed();
            model.addAttribute("ky", month.toString());
            model.addAttribute("totals", totals);
            model.addAttribute("listed", listed);
            model.addAttribute("matches", listed != null && totals.matches(listed));
            model.addAttribute("listLimit", PaymentSlips.LIMIT);
        } catch (IllegalArgumentException invalid) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("ky", ky);
            model.addAttribute("error", invalid.getMessage());
        }
        model.addAttribute("batches", contributions.batches());
        return "payment-reconcile";
    }

    // ---- Hỗ trợ ----

    static BigDecimal parseAmount(String raw) {
        String digits = raw == null ? "" : raw.replace(".", "").replace(",", "").replace(" ", "").strip();
        if (digits.isEmpty() || !digits.chars().allMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Nhập số tiền bằng chữ số, ví dụ 525000 hoặc 525.000.");
        }
        if (digits.length() > 16) throw new IllegalArgumentException("Số tiền quá lớn.");
        return new BigDecimal(digits);
    }

    private String reject(long id, AccountIdentity account, Model model, HttpServletResponse response,
                          RuntimeException rejected) throws SQLException {
        response.setStatus(rejected instanceof IllegalStateException
                ? HttpStatus.CONFLICT.value() : HttpStatus.BAD_REQUEST.value());
        return renderDetail(id, account, model, rejected.getMessage(), true);
    }

    @GetMapping("/thu-phi/{id}/bien-lai/{reference}")
    String receipt(@PathVariable long id, @PathVariable String reference, Model model) throws SQLException {
        var slip = slips.find(id, today()).orElseThrow(PaymentReceipt::missing);
        return PaymentReceipt.render(model, slips.paymentHistory(id), reference, slip.householdCode(),
                slip.typeName(), slip.period(), "/thu-phi/" + id);
    }

    private String renderDetail(long id, AccountIdentity account, Model model, String error, boolean manage) throws SQLException {
        LocalDate today = today();
        var slip = slips.find(id, today)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu."));
        common(model, account, "Phiếu thu số " + id);
        model.addAttribute("slip", slip);
        model.addAttribute("history", slips.history(id));
        model.addAttribute("paymentEntries", slips.paymentHistory(id));
        model.addAttribute("receiptBase", "/thu-phi/" + id + "/bien-lai/");
        model.addAttribute("today", today);
        model.addAttribute("canAdjust", manage && account.role() == AccountIdentity.Role.NGHIEP_VU);
        model.addAttribute("error", error);
        return "payment-detail";
    }

    private String renderContributions(Long dot, AccountIdentity account, Model model)
            throws SQLException {
        common(model, account, "Đóng góp tự nguyện");
        var batches = contributions.batches();
        var selected = batches.stream().filter(b -> dot == null ? b.open() : b.id() == dot).findFirst()
                .orElse(batches.isEmpty() || dot != null ? null : batches.get(0));
        model.addAttribute("batches", batches);
        model.addAttribute("selected", selected);
        model.addAttribute("entries", selected == null ? List.of() : contributions.entries(selected.id()));
        return "contributions";
    }

    private static void common(Model model, AccountIdentity account, String title) {
        model.addAttribute("account", account);
        model.addAttribute("section", "thu-phi");
        model.addAttribute("pageTitle", title);
    }

    private static LocalDate today() {
        return LocalDate.now(VIETNAM);
    }
}
