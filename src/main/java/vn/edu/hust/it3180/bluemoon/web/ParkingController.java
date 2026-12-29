package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.billing.ParkingRegistrations;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

@Controller
@RequestMapping("/cu-tru/phuong-tien")
public class ParkingController {
    private static final String REDIRECT = "redirect:/cu-tru/phuong-tien";
    private final ParkingRegistrations parking;
    private final HouseholdService households;

    public ParkingController(ParkingRegistrations parking, HouseholdService households) {
        this.parking = parking;
        this.households = households;
    }

    @GetMapping
    String page(@RequestParam(defaultValue = "") String bienSo, @RequestParam(required = false) Long ho,
                @RequestParam(required = false) Long loai, @RequestParam(defaultValue = "") String ky,
                @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("creating", false);
        model.addAttribute("pageTitle", "Gửi xe");
        model.addAttribute("account", account);
        model.addAttribute("today", HouseholdService.today());
        model.addAttribute("households", households.households());
        model.addAttribute("types", parking.types());
        model.addAttribute("bienSo", bienSo);
        model.addAttribute("ho", ho);
        model.addAttribute("loai", loai);
        model.addAttribute("ky", ky);
        try {
            var month = ky.isBlank() ? null : YearMonth.parse(ky);
            if (month != null && (month.getYear() < 1000 || month.getYear() > 9999))
                throw new IllegalArgumentException("Kỳ gửi xe không hợp lệ.");
            model.addAttribute("registrations", parking.search(bienSo, ho, loai, month));
        } catch (IllegalArgumentException | DateTimeParseException invalid) {
            model.addAttribute("searchError", invalid instanceof DateTimeParseException
                    ? "Kỳ gửi xe không hợp lệ." : invalid.getMessage());
            model.addAttribute("registrations", List.of());
        }
        return "parking";
    }

    @GetMapping("/them")
    String createForm(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("creating", true);
        model.addAttribute("pageTitle", "Đăng ký gửi xe");
        model.addAttribute("today", HouseholdService.today());
        model.addAttribute("households", households.households());
        model.addAttribute("types", parking.types());
        return "parking";
    }

    @PostMapping
    String register(@ModelAttribute Form form, RedirectAttributes redirect) throws SQLException {
        try {
            String plate = parking.register(form.plate(), form.householdId(), form.typeId(),
                    date(form.start(), "ngày bắt đầu gửi"), date(form.end(), "ngày cuối còn gửi"));
            redirect.addAttribute("bienSo", plate);
            redirect.addFlashAttribute("success", "Đã lưu đăng ký gửi xe " + plate + ".");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
            redirect.addFlashAttribute("form", form);
            return REDIRECT + "/them";
        }
        return REDIRECT;
    }

    @GetMapping("/{id}/the")
    String cards(@PathVariable long id, @AuthenticationPrincipal AccountIdentity actor, Model model) throws SQLException {
        try {
            model.addAttribute("history", parking.history(id));
        } catch (IllegalArgumentException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage());
        }
        model.addAttribute("id", id);
        model.addAttribute("account", actor);
        model.addAttribute("today", HouseholdService.today());
        return "parking-cards";
    }

    @PostMapping("/{id}/the")
    String changeCard(@PathVariable long id, @RequestParam long cardId,
                      @RequestParam ParkingRegistrations.CardAction action,
                      @RequestParam(defaultValue = "") String reason, @AuthenticationPrincipal AccountIdentity actor,
                      RedirectAttributes redirect) throws SQLException {
        try {
            parking.changeCard(id, cardId, action, reason, actor);
            redirect.addFlashAttribute("success", switch (action) {
                case CAP -> "Đã cấp thẻ gửi xe.";
                case KHOA -> "Đã khóa thẻ gửi xe.";
                case CAP_LAI -> "Đã cấp thẻ mới và vô hiệu hóa thẻ cũ.";
            });
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        return REDIRECT + "/" + id + "/the";
    }

    @PostMapping("/{id}/ngung-gui")
    String stop(@PathVariable long id, @RequestParam(defaultValue = "") String end,
                @RequestParam(defaultValue = "") String bienSo, @RequestParam(required = false) Long ho,
                @RequestParam(required = false) Long loai, @RequestParam(defaultValue = "") String ky,
                RedirectAttributes redirect) throws SQLException {
        try {
            String plate = parking.stop(id, date(end, "ngày cuối còn gửi"));
            redirect.addFlashAttribute("success", "Đã ghi ngày cuối còn gửi cho xe " + plate + ".");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        if (!bienSo.isBlank()) redirect.addAttribute("bienSo", bienSo);
        if (ho != null) redirect.addAttribute("ho", ho);
        if (loai != null) redirect.addAttribute("loai", loai);
        if (!ky.isBlank()) redirect.addAttribute("ky", ky);
        return REDIRECT;
    }

    private static LocalDate date(String raw, String label) {
        try {
            return raw == null || raw.isBlank() ? null : LocalDate.parse(raw);
        } catch (DateTimeParseException invalid) {
            throw new IllegalArgumentException("Hãy nhập " + label + " hợp lệ.");
        }
    }

    public record Form(String plate, Long householdId, Long typeId, String start, String end) {}
}
