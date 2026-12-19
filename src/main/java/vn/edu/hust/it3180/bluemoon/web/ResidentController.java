package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;

@Controller
public class ResidentController {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ResidentService residents;

    public ResidentController(ResidentService residents) {
        this.residents = residents;
    }

    @GetMapping({"/cu-tru", "/cu-tru/nhan-khau"})
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(required = false) Long daTao,
                @AuthenticationPrincipal AccountIdentity account,
                Model model) throws SQLException {
        if (daTao != null) {
            model.addAttribute("createdId", daTao);
        }
        return renderList(q, account, model, null, Map.of(), "", "", "", "", "");
    }

    @GetMapping("/cu-tru/nhan-khau/{id}")
    String detail(@PathVariable long id, @RequestParam(defaultValue = "") String asOf,
                  @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        try {
            return populateDetail(id, account, model, null, Map.of(), parseOptionalDate(asOf));
        } catch (DateTimeParseException invalidDate) {
            return populateDetail(id, account, model,
                    "Ngày tra cứu không đúng định dạng YYYY-MM-DD.", Map.of(), null);
        }
    }

    @GetMapping("/api/cu-tru/nhan-khau")
    @ResponseBody
    List<ResidentLookup> lookup(@RequestParam(defaultValue = "") String q,
                                @RequestParam(required = false) Long householdId) throws SQLException {
        return residents.lookupForHousehold(q, householdId).stream()
                .map(candidate -> new ResidentLookup(
                        candidate.resident().id(),
                        candidate.resident().name(),
                        candidate.label(),
                        candidate.resident().identityNumber(),
                        candidate.eligibleForHousehold()))
                .toList();
    }

    @GetMapping("/api/cu-tru/nhan-khau/{id}")
    @ResponseBody
    ResidentService.Resident residentById(@PathVariable long id) throws SQLException {
        try {
            return residents.find(id);
        } catch (IllegalArgumentException notFound) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, notFound.getMessage());
        }
    }

    @GetMapping("/api/cu-tru/tong-quan")
    @ResponseBody
    ResidentService.ResidentDashboardSummary dashboardSummary(
            @RequestParam(required = false) LocalDate asOf) throws SQLException {
        LocalDate date = asOf == null ? LocalDate.now(BUSINESS_ZONE) : asOf;
        return residents.dashboardSummary(date);
    }

    @PostMapping("/cu-tru/nhan-khau")
    String create(@RequestParam(defaultValue = "") String name,
                  @RequestParam(defaultValue = "") String identityNumber,
                  @RequestParam(defaultValue = "") String birthDate,
                  @RequestParam(defaultValue = "") String phone,
                  @RequestParam(defaultValue = "") String note,
                  @AuthenticationPrincipal AccountIdentity account,
                  Model model) throws SQLException {
        LocalDate parsedBirthDate;
        try {
            parsedBirthDate = parseOptionalDate(birthDate);
        } catch (DateTimeParseException invalidDate) {
            return renderList("", account, model,
                    "Ngày sinh không hợp lệ.",
                    Map.of("birthDate", "Ngày sinh không đúng định dạng YYYY-MM-DD."),
                    name, identityNumber, birthDate, phone, note);
        }

        try {
            long id = residents.createWithInitialChange(name, identityNumber, parsedBirthDate, phone, note, account.id());
            return "redirect:/cu-tru/nhan-khau?daTao=" + id;
        } catch (ResidentService.FieldValidationException validation) {
            return renderList("", account, model, validation.getMessage(), validation.fieldErrors(),
                    name, identityNumber, birthDate, phone, note);
        } catch (IllegalArgumentException error) {
            return renderList("", account, model, error.getMessage(), Map.of(),
                    name, identityNumber, birthDate, phone, note);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}")
    String update(@PathVariable long id,
                  @RequestParam(defaultValue = "") String name,
                  @RequestParam(defaultValue = "") String identityNumber,
                  @RequestParam(defaultValue = "") String birthDate,
                  @RequestParam(defaultValue = "") String phone,
                  @RequestParam(defaultValue = "") String note,
                  @AuthenticationPrincipal AccountIdentity account,
                  Model model) throws SQLException {
        LocalDate parsedBirthDate;
        try {
            parsedBirthDate = parseOptionalDate(birthDate);
        } catch (DateTimeParseException invalidDate) {
            return populateDetail(id, account, model,
                    "Ngày sinh không hợp lệ.",
                    Map.of("birthDate", "Ngày sinh không đúng định dạng YYYY-MM-DD."), null);
        }

        try {
            residents.save(id, name, identityNumber, parsedBirthDate, phone, note);
            return "redirect:/cu-tru/nhan-khau/" + id + "?daCapNhat";
        } catch (ResidentService.FieldValidationException validation) {
            return populateDetail(id, account, model, validation.getMessage(), validation.fieldErrors(), null);
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), Map.of(), null);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}/ho-so-cu-tru")
    String addStay(@PathVariable long id, @RequestParam String type, @RequestParam LocalDate start,
                   @RequestParam(required = false) LocalDate end, @RequestParam(required = false) Long householdId,
                   @RequestParam String reason, @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        try {
            residents.addStay(id, householdId, type, start, end, reason, account.id());
            return "redirect:/cu-tru/nhan-khau/" + id + "?daGhiHoSo";
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), Map.of(), null);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}/ho-so-cu-tru/{stayId}/ket-thuc")
    String closeStay(@PathVariable long id, @PathVariable long stayId, @RequestParam LocalDate end,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        try {
            residents.closeStay(id, stayId, end);
            return "redirect:/cu-tru/nhan-khau/" + id + "?daKetThucHoSo";
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), Map.of(), null);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}/bien-dong")
    String addChange(@PathVariable long id, @RequestParam String type, @RequestParam LocalDate effective,
                     @RequestParam(required = false) Long householdId, @RequestParam(required = false) String reason,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        try {
            residents.addChange(id, householdId, type, effective, reason, account.id());
            return "redirect:/cu-tru/nhan-khau/" + id + "?daGhiBienDong";
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), Map.of(), null);
        }
    }

    private String renderList(String query, AccountIdentity account, Model model, String error,
                              Map<String, String> fieldErrors, String formName, String formIdentityNumber,
                              String formBirthDate, String formPhone, String formNote) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("section", "cu-tru");
        model.addAttribute("pageTitle", "Nhân khẩu và cư trú");
        model.addAttribute("query", query);
        model.addAttribute("residents", residents.search(query));
        model.addAttribute("households", residents.households());
        model.addAttribute("error", error);
        model.addAttribute("fieldErrors", fieldErrors);
        model.addAttribute("formName", formName);
        model.addAttribute("formIdentityNumber", formIdentityNumber);
        model.addAttribute("formBirthDate", formBirthDate);
        model.addAttribute("formPhone", formPhone);
        model.addAttribute("formNote", formNote);
        return "residents";
    }

    private String populateDetail(long id, AccountIdentity account, Model model, String error,
                                  Map<String, String> fieldErrors, LocalDate asOf) throws SQLException {
        ResidentService.Resident resident;
        try {
            resident = residents.find(id);
        } catch (IllegalArgumentException notFound) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, notFound.getMessage());
        }
        model.addAttribute("account", account);
        model.addAttribute("section", "cu-tru");
        model.addAttribute("pageTitle", "Hồ sơ nhân khẩu");
        model.addAttribute("resident", resident);
        model.addAttribute("stays", residents.stays(id));
        model.addAttribute("changes", residents.changes(id));
        model.addAttribute("memberships", residents.memberships(id));
        LocalDate historyDate = asOf == null ? LocalDate.now(BUSINESS_ZONE) : asOf;
        model.addAttribute("asOf", historyDate);
        model.addAttribute("history", residents.historyAt(id, historyDate));
        model.addAttribute("households", residents.households());
        model.addAttribute("error", error);
        model.addAttribute("fieldErrors", fieldErrors);
        return "resident-detail";
    }

    private static LocalDate parseOptionalDate(String rawDate) {
        if (rawDate == null || rawDate.isBlank()) {
            return null;
        }
        return LocalDate.parse(rawDate.strip());
    }

    public record ResidentLookup(
            long id,
            String displayName,
            String label,
            String identityNumber,
            boolean eligibleForHousehold) { }
}
