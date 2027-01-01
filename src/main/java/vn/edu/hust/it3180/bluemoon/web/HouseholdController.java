package vn.edu.hust.it3180.bluemoon.web;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Locale;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;

@Controller
@RequestMapping("/cu-tru")
public class HouseholdController {
    private static final String HOUSEHOLDS = "/cu-tru/ho-khau";
    private static final String APARTMENTS = "/cu-tru/can-ho";

    private final HouseholdService households;

    public HouseholdController(HouseholdService households) {
        this.households = households;
    }

    @GetMapping("/ho-khau")
    String households(@RequestParam(required = false) String maHo, @RequestParam(required = false) LocalDate asOf,
                      @AuthenticationPrincipal AccountIdentity account, Model model, RedirectAttributes redirect)
            throws SQLException {
        LocalDate today = HouseholdService.today();
        LocalDate date = asOf == null ? today : asOf;
        if (maHo != null) {
            try {
                var match = households.lookupByCode(maHo, date);
                if (match.isPresent()) {
                    redirect.addAttribute("asOf", date.toString());
                    return "redirect:" + HOUSEHOLDS + "/" + match.get().householdId();
                }
                model.addAttribute("lookupError", "Không tìm thấy hộ theo mã đã nhập.");
            } catch (IllegalArgumentException invalid) {
                model.addAttribute("lookupError", invalid.getMessage());
            }
        }
        model.addAttribute("account", account);
        model.addAttribute("creating", false);
        model.addAttribute("pageTitle", "Hộ khẩu");
        model.addAttribute("today", today);
        model.addAttribute("lookupCode", maHo);
        model.addAttribute("lookupDate", date);
        model.addAttribute("households", households.households());
        return "households";
    }

    @GetMapping("/ho-khau/them")
    String householdForm(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("creating", true);
        model.addAttribute("pageTitle", "Thêm hộ khẩu");
        model.addAttribute("today", HouseholdService.today());
        model.addAttribute("apartments", households.apartments());
        return "households";
    }

    @GetMapping("/can-ho")
    String apartments(@RequestParam(defaultValue = "") String q,
                      @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("creating", false);
        model.addAttribute("pageTitle", "Căn hộ");
        model.addAttribute("today", HouseholdService.today());
        model.addAttribute("query", q);
        String query = q.strip().toLowerCase(Locale.ROOT);
        model.addAttribute("apartments", households.apartments().stream().filter(apartment -> query.isEmpty()
                || apartment.code().toLowerCase(Locale.ROOT).contains(query)
                || (apartment.location() != null && apartment.location().toLowerCase(Locale.ROOT).contains(query))).toList());
        return "apartments";
    }

    @GetMapping("/can-ho/them")
    String apartmentForm(@AuthenticationPrincipal AccountIdentity account, Model model) {
        model.addAttribute("account", account);
        model.addAttribute("creating", true);
        model.addAttribute("pageTitle", "Thêm căn hộ");
        model.addAttribute("today", HouseholdService.today());
        return "apartments";
    }

    @GetMapping("/ho-khau/{id}")
    String household(@PathVariable long id, @RequestParam(required = false) LocalDate asOf,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        LocalDate date = asOf == null ? HouseholdService.today() : asOf;
        HouseholdService.HouseholdDetail detail;
        try {
            detail = households.householdDetail(id, date);
        } catch (IllegalArgumentException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage(), missing);
        }
        var effectiveMembers = detail.members().stream().filter(member -> member.activeAt(date)).toList();
        model.addAttribute("account", account);
        model.addAttribute("asOf", date);
        model.addAttribute("detail", detail);
        model.addAttribute("residence", detail.residence());
        model.addAttribute("head", effectiveMembers.stream().filter(HouseholdService.Member::head).findFirst().orElse(null));
        model.addAttribute("effectiveMembers", effectiveMembers);
        model.addAttribute("openMembers", detail.members().stream()
                .filter(member -> member.end() == null && !member.head()).toList());
        model.addAttribute("apartments", households.apartments());
        return "household-detail";
    }

    @GetMapping("/can-ho/{id}")
    String apartment(@PathVariable long id, @RequestParam(required = false) LocalDate asOf,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        HouseholdService.ApartmentDetail detail;
        try {
            detail = households.apartmentDetail(id);
        } catch (IllegalArgumentException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, missing.getMessage(), missing);
        }
        LocalDate date = asOf == null ? HouseholdService.today() : asOf;
        model.addAttribute("account", account);
        model.addAttribute("asOf", date);
        model.addAttribute("detail", detail);
        model.addAttribute("area", detail.areas().stream().filter(value -> value.activeAt(date)).findFirst().orElse(null));
        model.addAttribute("occupant", detail.occupancy().stream().filter(value -> value.activeAt(date))
                .findFirst().orElse(null));
        return "apartment-detail";
    }

    @PostMapping("/ho-khau")
    String createHousehold(@RequestParam String code, @RequestParam long apartmentId,
                           @RequestParam(required = false) Long headId, @RequestParam LocalDate start,
                           @RequestParam(required = false) String note, @AuthenticationPrincipal AccountIdentity account,
                           RedirectAttributes redirect) throws SQLException {
        try {
            long id = households.createHousehold(code, apartmentId, headId, start, note, account.id());
            redirect.addAttribute("asOf", start.toString());
            return "redirect:" + HOUSEHOLDS + "/" + id;
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
            redirect.addFlashAttribute("form", new HouseholdForm(code, apartmentId, headId, start, note));
            return "redirect:" + HOUSEHOLDS + "/them";
        }
    }

    @PostMapping("/can-ho")
    String createApartment(@RequestParam String code, @RequestParam(required = false) Short floor,
                           @RequestParam(required = false) String location, @RequestParam BigDecimal area,
                           @RequestParam LocalDate start, RedirectAttributes redirect) throws SQLException {
        try {
            long id = households.createApartment(code, floor, location, area, start);
            redirect.addAttribute("asOf", start.toString());
            return "redirect:" + APARTMENTS + "/" + id;
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
            redirect.addFlashAttribute("form", new ApartmentForm(code, floor, location, area, start));
            return "redirect:" + APARTMENTS + "/them";
        }
    }

    @PostMapping("/can-ho/{id}/doi-ma")
    String renameApartment(@PathVariable long id, @RequestParam(defaultValue = "") String code,
                           @RequestParam(required = false) LocalDate asOf, RedirectAttributes redirect)
            throws SQLException {
        return rename(APARTMENTS + "/" + id, asOf, code, redirect, () -> households.renameApartment(id, code));
    }

    @PostMapping("/can-ho/{id}/xoa")
    String deleteApartment(@PathVariable long id, @RequestParam(required = false) LocalDate asOf,
                           RedirectAttributes redirect) throws SQLException {
        try {
            households.deleteApartment(id);
            redirect.addFlashAttribute("success", "Đã xóa căn hộ.");
            return "redirect:" + APARTMENTS;
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
            if (asOf != null) redirect.addAttribute("asOf", asOf.toString());
            return "redirect:" + APARTMENTS + "/" + id;
        }
    }

    @PostMapping("/ho-khau/{id}/doi-ma")
    String renameHousehold(@PathVariable long id, @RequestParam(defaultValue = "") String code,
                           @RequestParam(required = false) LocalDate asOf, RedirectAttributes redirect)
            throws SQLException {
        return rename(HOUSEHOLDS + "/" + id, asOf, code, redirect, () -> households.renameHousehold(id, code));
    }

    @PostMapping("/can-ho/{id}/dien-tich")
    String changeArea(@PathVariable long id, @RequestParam BigDecimal area, @RequestParam LocalDate start,
                      RedirectAttributes redirect) throws SQLException {
        return apply(APARTMENTS + "/" + id, start, redirect, () -> households.changeArea(id, area, start));
    }

    @PostMapping("/ho-khau/{id}/cu-tru")
    String move(@PathVariable long id, @RequestParam(required = false) Long apartmentId, @RequestParam LocalDate date,
                @AuthenticationPrincipal AccountIdentity account, RedirectAttributes redirect) throws SQLException {
        Long destination = apartmentId != null && apartmentId == 0L ? null : apartmentId;
        return apply(HOUSEHOLDS + "/" + id, date, redirect, () -> households.move(id, destination, date, account.id()));
    }

    @PostMapping("/ho-khau/{id}/thanh-vien")
    String addMember(@PathVariable long id, @RequestParam long residentId,
                     @RequestParam(required = false) String relationship, @RequestParam LocalDate start,
                     @AuthenticationPrincipal AccountIdentity account, RedirectAttributes redirect) throws SQLException {
        return apply(HOUSEHOLDS + "/" + id, start, redirect,
                () -> households.addMember(id, residentId, relationship, start, account.id()));
    }

    @PostMapping("/ho-khau/{id}/thanh-vien/{memberId}/roi-ho")
    String removeMember(@PathVariable long id, @PathVariable long memberId, @RequestParam LocalDate date,
                        @AuthenticationPrincipal AccountIdentity account, RedirectAttributes redirect) throws SQLException {
        return apply(HOUSEHOLDS + "/" + id, date, redirect,
                () -> households.removeMember(id, memberId, date, account.id()));
    }

    @PostMapping("/ho-khau/{id}/chu-ho")
    String changeHead(@PathVariable long id, @RequestParam long memberId, @RequestParam LocalDate date,
                      @AuthenticationPrincipal AccountIdentity account, RedirectAttributes redirect) throws SQLException {
        return apply(HOUSEHOLDS + "/" + id, date, redirect,
                () -> households.changeHead(id, memberId, date, account.id()));
    }

    private static String rename(String page, LocalDate date, String code, RedirectAttributes redirect, Change change)
            throws SQLException {
        try {
            change.run();
            redirect.addFlashAttribute("success", "Đã lưu thay đổi.");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("renameError", invalid.getMessage());
            redirect.addFlashAttribute("submittedCode", code);
        }
        if (date != null) redirect.addAttribute("asOf", date.toString());
        return "redirect:" + page;
    }

    private static String apply(String page, LocalDate date, RedirectAttributes redirect, Change change)
            throws SQLException {
        try {
            change.run();
            redirect.addFlashAttribute("success", "Đã lưu thay đổi.");
        } catch (IllegalArgumentException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        redirect.addAttribute("asOf", date.toString());
        return "redirect:" + page;
    }

    public record HouseholdForm(String code, long apartmentId, Long headId, LocalDate start, String note) { }
    public record ApartmentForm(String code, Short floor, String location, BigDecimal area, LocalDate start) { }

    @FunctionalInterface
    private interface Change {
        void run() throws SQLException;
    }
}
