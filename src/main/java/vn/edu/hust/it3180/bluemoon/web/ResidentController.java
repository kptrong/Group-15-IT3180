package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.resident.ResidentService;

@Controller
public class ResidentController {
    private final ResidentService residents;

    public ResidentController(ResidentService residents) {
        this.residents = residents;
    }

    @GetMapping({"/cu-tru", "/cu-tru/nhan-khau"})
    String list(@RequestParam(defaultValue = "") String q, @AuthenticationPrincipal AccountIdentity account,
                Model model) throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("section", "cu-tru");
        model.addAttribute("pageTitle", "Nhân khẩu và cư trú");
        model.addAttribute("query", q);
        model.addAttribute("residents", residents.search(q));
        model.addAttribute("editing", null);
        model.addAttribute("households", residents.households());
        return "residents";
    }

    @GetMapping("/cu-tru/nhan-khau/{id}")
    String detail(@PathVariable long id, @RequestParam(required = false) LocalDate asOf,
                  @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        return populateDetail(id, account, model, null, asOf);
    }

    @GetMapping("/api/cu-tru/nhan-khau")
    @ResponseBody
    java.util.List<ResidentLookup> lookup(@RequestParam(defaultValue = "") String q,
                                         @RequestParam(required = false) Long householdId) throws SQLException {
        return residents.lookupForHousehold(q, householdId).stream()
                .map(candidate -> new ResidentLookup(candidate.resident().id(), candidate.label(),
                        candidate.resident().identityNumber(), candidate.eligibleForHousehold()))
                .toList();
    }

    @GetMapping("/api/cu-tru/nhan-khau/{id}")
    @ResponseBody
    ResidentService.Resident residentById(@PathVariable long id) throws SQLException {
        return residents.find(id);
    }

    @PostMapping("/cu-tru/nhan-khau")
    String create(@RequestParam String name, @RequestParam(required = false) String identityNumber,
                  @RequestParam(required = false) LocalDate birthDate, @RequestParam(required = false) String phone,
                  @RequestParam(required = false) String note, @AuthenticationPrincipal AccountIdentity account,
                  Model model) throws SQLException {
        try {
            long id = residents.save(null, name, identityNumber, birthDate, phone, note);
            residents.addChange(id, null, "CHUYEN_DEN", LocalDate.now(), "Tạo hồ sơ nhân khẩu", account.id());
            return "redirect:/cu-tru/nhan-khau/" + id;
        } catch (IllegalArgumentException error) {
            model.addAttribute("error", error.getMessage());
            return list("", account, model);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}")
    String update(@PathVariable long id, @RequestParam String name,
                  @RequestParam(required = false) String identityNumber,
                  @RequestParam(required = false) LocalDate birthDate, @RequestParam(required = false) String phone,
                  @RequestParam(required = false) String note, @AuthenticationPrincipal AccountIdentity account,
                  Model model) throws SQLException {
        try {
            residents.save(id, name, identityNumber, birthDate, phone, note);
            return "redirect:/cu-tru/nhan-khau/" + id;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), null);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}/ho-so-cu-tru")
    String addStay(@PathVariable long id, @RequestParam String type, @RequestParam LocalDate start,
                   @RequestParam(required = false) LocalDate end, @RequestParam(required = false) Long householdId,
                   @RequestParam String reason, @AuthenticationPrincipal AccountIdentity account, Model model)
            throws SQLException {
        try {
            residents.addStay(id, householdId, type, start, end, reason, account.id());
            return "redirect:/cu-tru/nhan-khau/" + id;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), null);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}/ho-so-cu-tru/{stayId}/ket-thuc")
    String closeStay(@PathVariable long id, @PathVariable long stayId, @RequestParam LocalDate end,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        try {
            residents.closeStay(stayId, end);
            return "redirect:/cu-tru/nhan-khau/" + id;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), null);
        }
    }

    @PostMapping("/cu-tru/nhan-khau/{id}/bien-dong")
    String addChange(@PathVariable long id, @RequestParam String type, @RequestParam LocalDate effective,
                     @RequestParam(required = false) Long householdId, @RequestParam(required = false) String reason,
                     @AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        try {
            residents.addChange(id, householdId, type, effective, reason, account.id());
            return "redirect:/cu-tru/nhan-khau/" + id;
        } catch (IllegalArgumentException error) {
            return populateDetail(id, account, model, error.getMessage(), null);
        }
    }

    private String populateDetail(long id, AccountIdentity account, Model model, String error, LocalDate asOf)
            throws SQLException {
        model.addAttribute("account", account);
        model.addAttribute("section", "cu-tru");
        model.addAttribute("pageTitle", "Hồ sơ nhân khẩu");
        model.addAttribute("resident", residents.find(id));
        model.addAttribute("stays", residents.stays(id));
        model.addAttribute("changes", residents.changes(id));
        model.addAttribute("memberships", residents.memberships(id));
        LocalDate historyDate = asOf == null ? LocalDate.now() : asOf;
        model.addAttribute("asOf", historyDate);
        model.addAttribute("history", residents.historyAt(id, historyDate));
        model.addAttribute("households", residents.households());
        model.addAttribute("error", error);
        return "resident-detail";
    }

    public record ResidentLookup(long id, String label, String identityNumber, boolean eligibleForHousehold) { }
}
