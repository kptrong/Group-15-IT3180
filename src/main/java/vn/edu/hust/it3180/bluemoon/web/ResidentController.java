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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;

@Controller
public class ResidentController {
    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String DETAIL = "/cu-tru/nhan-khau/{id}";
    private static final String STAYS = DETAIL + "/ho-so-cu-tru";
    private static final String HISTORY = DETAIL + "/lich-su-ho";
    private static final String CHANGES = DETAIL + "/bien-dong";

    private enum DetailPage {
        PROFILE("Thông tin nhân khẩu"),
        STAYS("Tạm trú / Tạm vắng"),
        HISTORY("Lịch sử hộ"),
        CHANGES("Biến động nhân khẩu");

        private final String title;

        DetailPage(String title) {
            this.title = title;
        }
    }

    private final ResidentService residents;

    public ResidentController(ResidentService residents) {
        this.residents = residents;
    }

    @GetMapping({"/cu-tru", "/cu-tru/nhan-khau"})
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(required = false) Long daTao,
                @AuthenticationPrincipal AccountIdentity account,
                Model model) throws SQLException {
        model.addAttribute("creating", false);
        if (daTao != null) {
            model.addAttribute("createdId", daTao);
        }
        return renderList(q, account, model, null, Map.of(), "", "", "", "", "");
    }

    @GetMapping("/cu-tru/nhan-khau/them")
    String createForm(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("creating", true);
        return renderList("", account, model, null, Map.of(), "", "", "", "", "");
    }

    @GetMapping(DETAIL)
    String detail(@PathVariable long id, @RequestParam(defaultValue = "") String asOf,
                  @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        try {
            LocalDate parsedAsOf = parseOptionalDate(asOf);
            if (parsedAsOf != null) {
                return "redirect:" + HISTORY + "?asOf=" + parsedAsOf;
            }
            return populateDetail(id, account, model, DetailPage.PROFILE, null, Map.of(), null);
        } catch (DateTimeParseException invalidDate) {
            return populateDetail(id, account, model, DetailPage.HISTORY,
                    "Ngày tra cứu không đúng định dạng YYYY-MM-DD.", Map.of(), null);
        }
    }

    @GetMapping(STAYS)
    String stayDetails(@PathVariable long id, @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        return populateDetail(id, account, model, DetailPage.STAYS, null, Map.of(), null);
    }

    @GetMapping(HISTORY)
    String householdHistory(@PathVariable long id, @RequestParam(defaultValue = "") String asOf,
                            @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        try {
            return populateDetail(id, account, model, DetailPage.HISTORY, null, Map.of(), parseOptionalDate(asOf));
        } catch (DateTimeParseException invalidDate) {
            return populateDetail(id, account, model, DetailPage.HISTORY,
                    "Ngày tra cứu không đúng định dạng YYYY-MM-DD.", Map.of(), null);
        }
    }

    @GetMapping(CHANGES)
    String changeDetails(@PathVariable long id, @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        return populateDetail(id, account, model, DetailPage.CHANGES, null, Map.of(), null);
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
        model.addAttribute("creating", true);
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

    @PostMapping(DETAIL)
    String update(@PathVariable long id,
                  @RequestParam(defaultValue = "") String name,
                  @RequestParam(defaultValue = "") String identityNumber,
                  @RequestParam(defaultValue = "") String birthDate,
                  @RequestParam(defaultValue = "") String phone,
                  @RequestParam(defaultValue = "") String note,
                  @AuthenticationPrincipal AccountIdentity account,
                  RedirectAttributes redirectAttributes,
                  Model model) throws SQLException {
        LocalDate parsedBirthDate;
        try {
            parsedBirthDate = parseOptionalDate(birthDate);
        } catch (DateTimeParseException invalidDate) {
            return populateDetail(id, account, model, DetailPage.PROFILE,
                    "Ngày sinh không hợp lệ.",
                    Map.of("birthDate", "Ngày sinh không đúng định dạng YYYY-MM-DD."), null);
        }

        try {
            residents.save(id, name, identityNumber, parsedBirthDate, phone, note);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật thông tin nhân khẩu.");
            return "redirect:" + DETAIL;
        } catch (ResidentService.FieldValidationException validation) {
            return populateDetail(id, account, model, DetailPage.PROFILE, validation.getMessage(), validation.fieldErrors(), null);
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, DetailPage.PROFILE, error.getMessage(), Map.of(), null);
        }
    }

    @PostMapping(STAYS)
    String addStay(@PathVariable long id, @RequestParam String type, @RequestParam LocalDate start,
                   @RequestParam(required = false) LocalDate end, @RequestParam(required = false) Long householdId,
                   @RequestParam String reason, @AuthenticationPrincipal AccountIdentity account,
                   RedirectAttributes redirectAttributes, Model model)
            throws SQLException {
        try {
            residents.addStay(id, householdId, type, start, end, reason, account.id());
            redirectAttributes.addFlashAttribute("successMessage", "Đã ghi hồ sơ tạm trú / tạm vắng.");
            return "redirect:" + STAYS;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, DetailPage.STAYS, error.getMessage(), Map.of(), null);
        }
    }

    @PostMapping(STAYS + "/{stayId}/ket-thuc")
    String closeStay(@PathVariable long id, @PathVariable long stayId, @RequestParam LocalDate end,
                     @AuthenticationPrincipal AccountIdentity account,
                     RedirectAttributes redirectAttributes, Model model) throws SQLException {
        try {
            residents.closeStay(id, stayId, end);
            redirectAttributes.addFlashAttribute("successMessage", "Đã cập nhật ngày kết thúc hồ sơ cư trú.");
            return "redirect:" + STAYS;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, DetailPage.STAYS, error.getMessage(), Map.of(), null);
        }
    }

    @PostMapping(CHANGES)
    String addChange(@PathVariable long id, @RequestParam String type, @RequestParam LocalDate effective,
                     @RequestParam(required = false) Long householdId, @RequestParam(required = false) String reason,
                     @AuthenticationPrincipal AccountIdentity account,
                     RedirectAttributes redirectAttributes, Model model) throws SQLException {
        try {
            residents.addChange(id, householdId, type, effective, reason, account.id());
            redirectAttributes.addFlashAttribute("successMessage", "Đã ghi nhận biến động nhân khẩu.");
            return "redirect:" + CHANGES;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, DetailPage.CHANGES, error.getMessage(), Map.of(), null);
        }
    }

    private String renderList(String query, AccountIdentity account, Model model, String error,
                              Map<String, String> fieldErrors, String formName, String formIdentityNumber,
                              String formBirthDate, String formPhone, String formNote) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("section", "cu-tru");
        boolean creating = Boolean.TRUE.equals(model.getAttribute("creating"));
        model.addAttribute("pageTitle", creating ? "Thêm nhân khẩu" : "Nhân khẩu");
        model.addAttribute("query", query);
        if (!creating) model.addAttribute("residents", residents.search(query));
        model.addAttribute("error", error);
        model.addAttribute("fieldErrors", fieldErrors);
        model.addAttribute("formName", formName);
        model.addAttribute("formIdentityNumber", formIdentityNumber);
        model.addAttribute("formBirthDate", formBirthDate);
        model.addAttribute("formPhone", formPhone);
        model.addAttribute("formNote", formNote);
        return "residents";
    }

    private String populateDetail(long id, AccountIdentity account, Model model, DetailPage page, String error,
                                  Map<String, String> fieldErrors, LocalDate asOf) throws SQLException {
        ResidentService.Resident resident;
        try {
            resident = residents.find(id);
        } catch (IllegalArgumentException notFound) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, notFound.getMessage());
        }
        model.addAttribute("account", account);
        model.addAttribute("section", "cu-tru");
        model.addAttribute("pageTitle", page.title + " · " + resident.name());
        model.addAttribute("resident", resident);
        model.addAttribute("detailPage", page.name());
        model.addAttribute("error", error);
        switch (page) {
            case PROFILE -> model.addAttribute("fieldErrors", fieldErrors);
            case STAYS -> {
                model.addAttribute("stays", residents.stays(id));
                model.addAttribute("households", residents.households());
            }
            case HISTORY -> {
                LocalDate historyDate = asOf == null ? LocalDate.now(BUSINESS_ZONE) : asOf;
                model.addAttribute("asOf", historyDate);
                model.addAttribute("history", residents.historyAt(id, historyDate));
                model.addAttribute("memberships", residents.memberships(id));
            }
            case CHANGES -> {
                model.addAttribute("changes", residents.changes(id));
                model.addAttribute("households", residents.households());
            }
        }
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
