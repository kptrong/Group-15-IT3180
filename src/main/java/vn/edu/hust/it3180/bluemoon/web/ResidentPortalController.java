package vn.edu.hust.it3180.bluemoon.web;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import vn.edu.hust.it3180.bluemoon.billing.ParkingRequests;
import vn.edu.hust.it3180.bluemoon.billing.ParkingRegistrations;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.household.ResidentPortal;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;
import vn.edu.hust.it3180.bluemoon.payment.PaymentActions;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips;
import vn.edu.hust.it3180.bluemoon.payment.PaymentSlips.ResidentFilter;
import vn.edu.hust.it3180.bluemoon.payment.TransferDemoQr;

@Controller
@RequestMapping("/cu-dan")
public class ResidentPortalController {
    static final String HOME = "/cu-dan";
    private final ResidentPortal portal;
    private final ParkingRequests parkingRequests;
    private final ParkingRegistrations parking;
    private final PaymentDeclarations declarations;

    public ResidentPortalController(ResidentPortal portal, ParkingRequests parkingRequests, ParkingRegistrations parking,
                                    PaymentDeclarations declarations) {
        this.portal = portal;
        this.parkingRequests = parkingRequests;
        this.parking = parking;
        this.declarations = declarations;
    }

    @GetMapping
    String index(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        var day = HouseholdService.today();
        var recent = portal.recentDueSlips(account.id(), day, 5);
        model.addAttribute("hasHome", recent.isPresent());
        if (recent.isPresent()) {
            model.addAttribute("recentBills", recent.get());
            model.addAttribute("parkingRequests", parkingRequests.forResident(account.id(), day, 5, null));
        }
        return view(model, "home", "Trang chủ cư dân");
    }

    @GetMapping("/gui-xe")
    String parking(@AuthenticationPrincipal AccountIdentity account, @RequestParam(required = false) Long id,
                   Model model) throws SQLException {
        var day = HouseholdService.today();
        boolean hasHome = portal.household(account.id(), day).isPresent();
        model.addAttribute("hasHome", hasHome);
        model.addAttribute("types", parking.types());
        model.addAttribute("parkingCards", portal.parkingCards(account.id(), day));
        model.addAttribute("today", day);
        var items = parkingRequests.forResident(account.id(), day, 100, id);
        if (id != null && items.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        model.addAttribute("parkingRequests", items);
        if (!model.containsAttribute("parkingForm")) model.addAttribute("parkingForm", new ParkingForm("", "", ""));
        return view(model, "parking", "Gửi xe");
    }

    @PostMapping("/gui-xe")
    String requestParking(@AuthenticationPrincipal AccountIdentity account,
                          @RequestParam(defaultValue = "") String plate,
                          @RequestParam(defaultValue = "") String type,
                          @RequestParam(defaultValue = "") String start,
                          RedirectAttributes redirect) throws SQLException {
        try {
            long typeId;
            try {
                typeId = Long.parseLong(type);
            } catch (NumberFormatException invalid) {
                throw new IllegalArgumentException("Hãy chọn loại xe hợp lệ.");
            }
            LocalDate requested;
            try {
                requested = LocalDate.parse(start);
            } catch (DateTimeParseException invalid) {
                throw new IllegalArgumentException("Hãy nhập ngày mong muốn gửi hợp lệ.");
            }
            long id = parkingRequests.submit(account.id(), HouseholdService.today(), plate, typeId, requested);
            redirect.addFlashAttribute("success", "Đã gửi yêu cầu GX-" + id + ".");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
            redirect.addFlashAttribute("parkingForm", new ParkingForm(plate, type, start));
        }
        return "redirect:/cu-dan/gui-xe";
    }

    public record ParkingForm(String plate, String type, String start) {}

    @GetMapping("/ho-cua-toi")
    String household(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        model.addAttribute("household", portal.household(account.id(), HouseholdService.today()).orElse(null));
        return view(model, "household", "Hộ của tôi");
    }

    @GetMapping("/phieu-phi")
    String slips(@AuthenticationPrincipal AccountIdentity account, @RequestParam(defaultValue = "") String ky,
                 @RequestParam(defaultValue = "") String trangThai, Model model, HttpServletResponse response)
            throws SQLException {
        model.addAttribute("ky", ky);
        model.addAttribute("trangThai", trangThai);
        model.addAttribute("statuses", PaymentSlips.Status.values());
        try {
            var filter = ResidentFilter.parse(ky, trangThai);
            model.addAttribute("bills", portal.slips(account.id(), HouseholdService.today(), filter).orElse(null));
        } catch (IllegalArgumentException invalid) {
            response.setStatus(HttpStatus.BAD_REQUEST.value());
            model.addAttribute("filterError", invalid.getMessage());
        }
        return view(model, "slips", "Phiếu phí của tôi");
    }

    @GetMapping("/phieu-phi/{id}/bien-lai/{reference}")
    String receipt(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                   @PathVariable String reference, Model model) throws SQLException {
        var detail = portal.slip(account.id(), HouseholdService.today(), id)
                .orElseThrow(PaymentReceipt::missing);
        return PaymentReceipt.render(model, detail.entries(), reference, detail.householdCode(),
                detail.slip().typeName(), detail.slip().period(), HOME + "/phieu-phi/" + id);
    }

    @GetMapping("/phieu-phi/{id}")
    String slip(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                @RequestParam(required = false) String qrDemo, Model model)
            throws SQLException {
        LocalDate day = HouseholdService.today();
        var detail = portal.slip(account.id(), day, id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu."));
        model.addAttribute("slip", detail.slip());
        model.addAttribute("paymentEntries", detail.entries());
        model.addAttribute("residentAccountId", account.id());
        model.addAttribute("receiptBase", HOME + "/phieu-phi/" + id + "/bien-lai/");
        if (qrDemo != null) {
            try {
                model.addAttribute("transfer", declarations.transferDraft(account.id(), day, id, qrDemo));
            } catch (PaymentActions.SlipNotFoundException | PaymentDeclarations.TransferNotFoundException missing) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy mã QR mô phỏng.");
            } catch (IllegalArgumentException | IllegalStateException invalid) {
                model.addAttribute("error", invalid.getMessage());
            }
        }
        return view(model, "slip", "Phiếu phí #" + id);
    }

    @PostMapping("/phieu-phi/{id}/qr-demo")
    String prepareTransfer(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                           @RequestParam(defaultValue = "") String amount, @RequestParam(defaultValue = "") String method,
                           @RequestParam(defaultValue = "") String note, RedirectAttributes redirect) throws SQLException {
        try {
            if (!"CHUYEN_KHOAN".equals(method)) throw new IllegalArgumentException("Hãy chọn Chuyển khoản mô phỏng.");
            String reference = declarations.prepareTransfer(account.id(), HouseholdService.today(), id, parseAmount(amount));
            redirect.addAttribute("qrDemo", reference);
        } catch (PaymentActions.SlipNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu.");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
        }
        preservePaymentForm(redirect, amount, method, note);
        return "redirect:/cu-dan/phieu-phi/" + id;
    }

    @GetMapping("/phieu-phi/{id}/qr-demo/{reference}.png")
    ResponseEntity<byte[]> transferImage(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                                         @PathVariable String reference) throws SQLException, IOException {
        try {
            var draft = declarations.transferDraft(account.id(), HouseholdService.today(), id, reference);
            if (draft.submitted()) return ResponseEntity.notFound().build();
            return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore())
                    .body(TransferDemoQr.png(draft.amount(), draft.reference()));
        } catch (PaymentActions.SlipNotFoundException | PaymentDeclarations.TransferNotFoundException missing) {
            return ResponseEntity.notFound().build();
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
    }

    @PostMapping("/phieu-phi/{id}/nop-tien")
    String declare(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                   @RequestParam(defaultValue = "") String amount, @RequestParam(defaultValue = "") String method,
                   @RequestParam(defaultValue = "") String note,
                   @RequestParam(required = false) String reference,
                   @RequestParam(defaultValue = "") String transferContent, RedirectAttributes redirect) throws SQLException {
        try {
            if ("CHUYEN_KHOAN".equals(method) && reference == null) {
                throw new IllegalArgumentException("Hãy tạo mã QR mô phỏng trước khi gửi khai báo chuyển khoản.");
            }
            long declaration = declarations.submit(account.id(), HouseholdService.today(), id,
                    parseAmount(amount), method, note, reference, transferContent);
            redirect.addFlashAttribute("success", reference == null
                    ? "Đã gửi khai báo NT-" + declaration + " để chờ duyệt."
                    : "Đã ghi khai báo mô phỏng NT-" + declaration + ". Xem trạng thái trong lịch sử nộp tiền.");
        } catch (PaymentActions.SlipNotFoundException | PaymentDeclarations.TransferNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy phiếu.");
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            redirect.addFlashAttribute("error", invalid.getMessage());
            preservePaymentForm(redirect, amount, method, note);
            if (transferContent.length() <= 255) {
                redirect.addFlashAttribute("paymentTransferContent", transferContent);
            }
            if (reference != null) redirect.addAttribute("qrDemo", reference);
        }
        return "redirect:/cu-dan/phieu-phi/" + id;
    }

    @PostMapping("/phieu-phi/{id}/nop-tien/{requestId}/huy")
    String withdraw(@AuthenticationPrincipal AccountIdentity account, @PathVariable long id,
                    @PathVariable long requestId, RedirectAttributes redirect) throws SQLException {
        try {
            if (declarations.withdraw(account.id(), HouseholdService.today(), id, requestId)) {
                redirect.addFlashAttribute("success", "Đã hủy yêu cầu NT-" + requestId + ".");
            } else {
                redirect.addFlashAttribute("error", "Không thể hủy yêu cầu đã xử lý hoặc không thuộc về bạn.");
            }
        } catch (PaymentActions.SlipNotFoundException missing) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return "redirect:/cu-dan/phieu-phi/" + id;
    }

    static BigDecimal parseAmount(String raw) {
        String amount = raw.strip();
        if (!amount.matches("[0-9]{1,16}")) {
            throw new IllegalArgumentException("Nhập số tiền nguyên bằng chữ số, ví dụ 30000.");
        }
        return new BigDecimal(amount);
    }

    private static void preservePaymentForm(RedirectAttributes redirect, String amount, String method, String note) {
        if (amount.length() <= 16) redirect.addFlashAttribute("paymentAmount", amount);
        if ("CHUYEN_KHOAN".equals(method) || "TIEN_MAT".equals(method)) {
            redirect.addFlashAttribute("paymentMethod", method);
        }
        if (note.length() <= 255) redirect.addFlashAttribute("paymentNote", note);
    }

    static String view(Model model, String section, String title) {
        model.addAttribute("section", section);
        model.addAttribute("pageTitle", title);
        return "resident-portal";
    }
}
