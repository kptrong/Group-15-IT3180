package vn.edu.hust.it3180.bluemoon.web;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.payment.PaymentDeclarations;

final class PaymentReceipt {
    private PaymentReceipt() {}

    static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy biên lai.");
    }

    // Each caller has already scoped the history to a slip accessible to the current account.
    static String render(Model model, List<PaymentDeclarations.Entry> entries, String reference,
                         String household, String fee, String period, String back) {
        var payment = entries.stream()
                .filter(entry -> entry.status() == PaymentDeclarations.Status.DA_DUYET
                        && entry.reference().equals(reference))
                .findFirst().orElseThrow(PaymentReceipt::missing);
        model.addAttribute("payment", payment);
        model.addAttribute("household", household);
        model.addAttribute("fee", fee);
        model.addAttribute("period", period);
        model.addAttribute("back", back);
        return "payment-receipt";
    }
}
