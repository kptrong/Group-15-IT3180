package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService;
import vn.edu.hust.it3180.bluemoon.maintenance.MaintenanceService.*;
import vn.edu.hust.it3180.bluemoon.resident.ResidentFeedback;

@Controller
public class MaintenanceController {
    private final MaintenanceService maintenance;
    private final ResidentFeedback feedback;

    public MaintenanceController(MaintenanceService maintenance, ResidentFeedback feedback) {
        this.maintenance = maintenance;
        this.feedback = feedback;
    }

    @GetMapping("/thiet-bi")
    String devices(@AuthenticationPrincipal AccountIdentity actor, @RequestParam(defaultValue="") String q,
                   @RequestParam(defaultValue="") String type, @RequestParam(defaultValue="") String state, Model model) throws SQLException {
        base(actor, model, "devices", "Thiết bị");
        model.addAttribute("q", q); model.addAttribute("type", type); model.addAttribute("state", state);
        model.addAttribute("deviceStatuses", DeviceStatus.values());
        var all = maintenance.devices(actor, "", "", null);
        model.addAttribute("types", all.stream().map(Device::type).distinct().sorted().toList());
        try {
            model.addAttribute("devices", maintenance.devices(actor, q, type, status(DeviceStatus.class, state)));
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", "Bộ lọc thiết bị không hợp lệ: " + failure.getMessage());
            model.addAttribute("devices", List.of());
        }
        return "equipment-list";
    }

    @GetMapping("/thiet-bi/them")
    String newDevice(@AuthenticationPrincipal AccountIdentity actor, Model model) {
        return deviceForm(actor, null, new DeviceForm("", "", "", "", "", "", null), model);
    }
    @GetMapping("/thiet-bi/{id}/sua")
    String editDevice(@PathVariable long id, @AuthenticationPrincipal AccountIdentity actor, Model model) throws SQLException {
        var device = maintenance.deviceDetail(actor, id).device();
        return deviceForm(actor, id, new DeviceForm(device.code(), device.name(), device.type(), device.location(),
                device.commissioned().toString(), device.note(), device.version()), model);
    }
    @PostMapping("/thiet-bi")
    String createDevice(@ModelAttribute DeviceForm form, @AuthenticationPrincipal AccountIdentity actor, Model model,
                        RedirectAttributes redirect) throws SQLException {
        try {
            long id = maintenance.createDevice(actor, form.input());
            redirect.addFlashAttribute("success", "Đã thêm thiết bị.");
            return "redirect:/thiet-bi/" + id;
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
            return deviceForm(actor, null, form, model);
        }
    }
    @PostMapping("/thiet-bi/{id}/sua")
    String updateDevice(@PathVariable long id, @ModelAttribute DeviceForm form, @AuthenticationPrincipal AccountIdentity actor,
                        Model model, RedirectAttributes redirect) throws SQLException {
        try {
            maintenance.updateDevice(actor, id, version(form.version()), form.input());
            redirect.addFlashAttribute("success", "Đã cập nhật thiết bị.");
            return "redirect:/thiet-bi/" + id;
        } catch (NotFound missing) { throw missing;
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
            return deviceForm(actor, id, form, model);
        }
    }
    @PostMapping("/thiet-bi/{id}/ngung-su-dung")
    String retire(@PathVariable long id, @RequestParam(defaultValue="-1") long version,
                  @AuthenticationPrincipal AccountIdentity actor, RedirectAttributes redirect) throws SQLException {
        try {
            maintenance.retireDevice(actor, id, version);
            redirect.addFlashAttribute("success", "Đã ngừng sử dụng thiết bị và giữ nguyên lịch sử.");
        } catch (NotFound missing) { throw missing;
        } catch (IllegalArgumentException failure) { redirect.addFlashAttribute("error", failure.getMessage()); }
        return "redirect:/thiet-bi/" + id;
    }
    @GetMapping({"/thiet-bi/{id}", "/ky-thuat/thiet-bi/{id}"})
    String device(@PathVariable long id, @AuthenticationPrincipal AccountIdentity actor, Model model) throws SQLException {
        base(actor, model, "devices", "Chi tiết thiết bị");
        var detail = maintenance.deviceDetail(actor, id);
        model.addAttribute("device", detail.device());
        model.addAttribute("upcoming", detail.upcoming());
        model.addAttribute("history", detail.history());
        return "equipment-detail";
    }

    @GetMapping({"/thiet-bi/lich-bao-tri", "/thiet-bi/cong-viec", "/ky-thuat/cong-viec"})
    String jobs(@AuthenticationPrincipal AccountIdentity actor, @RequestParam(defaultValue="") String from,
                @RequestParam(defaultValue="") String to, @RequestParam(required=false) Long deviceId,
                @RequestParam(required=false) Long technicianId, @RequestParam(defaultValue="") String state,
                jakarta.servlet.http.HttpServletRequest request, Model model) throws SQLException {
        boolean schedule = request.getRequestURI().endsWith("/lich-bao-tri");
        base(actor, model, schedule ? "schedule" : "jobs", MaintenanceService.manager(actor)
                ? (schedule ? "Lịch bảo trì" : "Công việc") : "Công việc của tôi");
        model.addAttribute("from", from); model.addAttribute("to", to); model.addAttribute("deviceId", deviceId);
        model.addAttribute("technicianId", technicianId); model.addAttribute("state", state);
        model.addAttribute("jobStatuses", JobStatus.values());
        model.addAttribute("listPath", request.getRequestURI());
        if (MaintenanceService.manager(actor)) {
            model.addAttribute("devices", maintenance.devices(actor, "", "", null));
            model.addAttribute("technicians", maintenance.technicians(actor));
        }
        try {
            model.addAttribute("jobs", maintenance.jobs(actor, new Filter(day(from, false), day(to, false), deviceId,
                    technicianId, status(JobStatus.class, state))));
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", "Bộ lọc lịch không hợp lệ: " + failure.getMessage());
            model.addAttribute("jobs", List.of());
        }
        return "maintenance-jobs";
    }

    @GetMapping("/thiet-bi/cong-viec/them")
    String newJob(@RequestParam(required=false) Long deviceId, @RequestParam(required=false) Long feedbackId, @AuthenticationPrincipal AccountIdentity actor, Model model) throws SQLException {
        String description = "";
        if (feedbackId != null) {
            var request = feedback.forAssignment(feedbackId);
            if (!request.canAssign()) return "redirect:/cu-tru/phan-anh";
            description = "Hộ " + request.household() + " · " + request.kind().label() + " – ";
        }
        return jobForm(actor, null, new JobForm(deviceId, description, "", "", null, "", null, feedbackId), model);
    }
    @GetMapping("/thiet-bi/cong-viec/{id}/sua")
    String editJob(@PathVariable long id, @AuthenticationPrincipal AccountIdentity actor, Model model,
                   RedirectAttributes redirect) throws SQLException {
        var job = maintenance.jobDetail(actor, id).job();
        if (!job.status().editable()) {
            redirect.addFlashAttribute("error", "Chỉ được đổi lịch hoặc phân công trước khi công việc bắt đầu.");
            return "redirect:/thiet-bi/cong-viec/" + id;
        }
        return jobForm(actor, id, new JobForm(job.deviceId(), job.description(), job.start().toString(), job.end().toString(),
                job.technicianId(), job.note(), job.version(), job.feedbackId()), model);
    }
    @PostMapping("/thiet-bi/cong-viec")
    String createJob(@ModelAttribute JobForm form, @AuthenticationPrincipal AccountIdentity actor, Model model,
                     RedirectAttributes redirect) throws SQLException {
        try {
            long id = form.feedbackId() == null ? maintenance.createJob(actor, form.input())
                    : maintenance.createJob(actor, form.input(), form.feedbackId());
            redirect.addFlashAttribute("success", form.feedbackId() == null ? "Đã tạo lịch bảo trì."
                    : "Đã giao việc cho phản ánh PA-" + form.feedbackId() + ".");
            return "redirect:/thiet-bi/cong-viec/" + id;
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
            return jobForm(actor, null, form, model);
        }
    }
    @PostMapping("/thiet-bi/cong-viec/{id}/sua")
    String updateJob(@PathVariable long id, @ModelAttribute JobForm form, @AuthenticationPrincipal AccountIdentity actor,
                     Model model, RedirectAttributes redirect) throws SQLException {
        try {
            maintenance.updateJob(actor, id, version(form.version()), form.input());
            redirect.addFlashAttribute("success", "Đã cập nhật lịch và phân công.");
            return "redirect:/thiet-bi/cong-viec/" + id;
        } catch (NotFound missing) { throw missing;
        } catch (IllegalArgumentException failure) {
            model.addAttribute("error", failure.getMessage());
            return jobForm(actor, id, form, model);
        }
    }
    @GetMapping({"/thiet-bi/cong-viec/{id}", "/ky-thuat/cong-viec/{id}"})
    String job(@PathVariable long id, @AuthenticationPrincipal AccountIdentity actor, Model model) throws SQLException {
        base(actor, model, "jobs", "Chi tiết công việc");
        var detail = maintenance.jobDetail(actor, id);
        model.addAttribute("job", detail.job()); model.addAttribute("events", detail.events());
        return "maintenance-job-detail";
    }
    @PostMapping("/ky-thuat/cong-viec/{id}/bat-dau")
    String start(@PathVariable long id, @RequestParam(defaultValue="-1") long version,
                 @AuthenticationPrincipal AccountIdentity actor, RedirectAttributes redirect) throws SQLException {
        return transition(actor, id, version, "BAT_DAU", null, redirect);
    }
    @PostMapping("/ky-thuat/cong-viec/{id}/hoan-thanh")
    String complete(@PathVariable long id, @RequestParam(defaultValue="-1") long version,
                    @RequestParam(defaultValue="") String result, @AuthenticationPrincipal AccountIdentity actor,
                    RedirectAttributes redirect) throws SQLException {
        return transition(actor, id, version, "HOAN_THANH", result, redirect);
    }
    @PostMapping("/thiet-bi/cong-viec/{id}/huy")
    String cancel(@PathVariable long id, @RequestParam(defaultValue="-1") long version,
                  @RequestParam(defaultValue="") String reason, @AuthenticationPrincipal AccountIdentity actor,
                  RedirectAttributes redirect) throws SQLException {
        return transition(actor, id, version, "HUY", reason, redirect);
    }
    private String transition(AccountIdentity actor, long id, long version, String action, String text,
                              RedirectAttributes redirect) throws SQLException {
        try {
            switch (action) {
                case "BAT_DAU" -> maintenance.start(actor, id, version);
                case "HOAN_THANH" -> maintenance.complete(actor, id, version, text);
                default -> maintenance.cancel(actor, id, version, text);
            }
            redirect.addFlashAttribute("success", "Đã cập nhật công việc.");
        } catch (NotFound missing) { throw missing;
        } catch (IllegalArgumentException failure) { redirect.addFlashAttribute("error", failure.getMessage()); }
        return "redirect:" + (MaintenanceService.manager(actor) ? "/thiet-bi/cong-viec/" : "/ky-thuat/cong-viec/") + id;
    }

    private String deviceForm(AccountIdentity actor, Long id, DeviceForm form, Model model) {
        base(actor, model, "devices", id == null ? "Thêm thiết bị" : "Sửa thiết bị");
        model.addAttribute("id", id); model.addAttribute("form", form);
        return "equipment-form";
    }
    private String jobForm(AccountIdentity actor, Long id, JobForm form, Model model) throws SQLException {
        String title = id != null ? "Đổi lịch và phân công"
                : (form.feedbackId() == null ? "Tạo lịch bảo trì" : "Giao việc từ phản ánh");
        base(actor, model, "schedule", title);
        model.addAttribute("id", id); model.addAttribute("form", form);
        if (form.feedbackId() != null) model.addAttribute("requestSource", feedback.forAssignment(form.feedbackId()));
        model.addAttribute("devices", maintenance.devices(actor, "", "", null));
        model.addAttribute("technicians", maintenance.technicians(actor));
        return "maintenance-job-form";
    }
    private void base(AccountIdentity actor, Model model, String section, String title) {
        model.addAttribute("account", actor); model.addAttribute("section", section); model.addAttribute("pageTitle", title);
        model.addAttribute("manager", MaintenanceService.manager(actor)); model.addAttribute("now", maintenance.now());
        model.addAttribute("jobBase", MaintenanceService.manager(actor) ? "/thiet-bi/cong-viec" : "/ky-thuat/cong-viec");
        model.addAttribute("deviceBase", MaintenanceService.manager(actor) ? "/thiet-bi" : "/ky-thuat/thiet-bi");
    }
    private static long version(Long value) {
        if (value == null || value < 0) throw new IllegalArgumentException("Hãy tải lại trang trước khi thao tác.");
        return value;
    }
    private static <E extends Enum<E>> E status(Class<E> type, String raw) {
        if (raw == null || raw.isBlank()) return null;
        try { return Enum.valueOf(type, raw); }
        catch (IllegalArgumentException invalid) { throw new IllegalArgumentException("Trạng thái không hợp lệ."); }
    }
    static LocalDate day(String raw, boolean required) {
        if (!required && (raw == null || raw.isBlank())) return null;
        try { return LocalDate.parse(raw == null ? "" : raw); }
        catch (DateTimeParseException failure) { throw new IllegalArgumentException("Ngày không hợp lệ, hãy dùng định dạng YYYY-MM-DD."); }
    }
    static LocalDateTime time(String raw) {
        try { return LocalDateTime.parse(raw == null ? "" : raw); }
        catch (DateTimeParseException failure) { throw new IllegalArgumentException("Ngày giờ không hợp lệ, hãy nhập đủ ngày và giờ."); }
    }
    public record DeviceForm(String code, String name, String type, String location, String commissioned, String note, Long version) {
        DeviceInput input() { return new DeviceInput(code, name, type, location, day(commissioned, true), note); }
    }
    public record JobForm(Long deviceId, String description, String start, String end, Long technicianId, String note, Long version, Long feedbackId) {
        JobInput input() { return new JobInput(deviceId, description, time(start), time(end), technicianId, note); }
    }
    @ExceptionHandler(NotFound.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    @ResponseBody
    String missing(NotFound failure) { return failure.getMessage(); }
    @ExceptionHandler(SecurityException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    @ResponseBody
    String forbidden(SecurityException failure) { return failure.getMessage(); }
}
