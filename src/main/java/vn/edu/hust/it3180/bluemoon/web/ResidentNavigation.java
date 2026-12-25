package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.household.HouseholdService;
import vn.edu.hust.it3180.bluemoon.resident.ResidentNotifications;

@ControllerAdvice(assignableTypes = {ResidentPortalController.class, ResidentContributionController.class, ResidentSupportController.class, PersonalAccountController.class})
public class ResidentNavigation {
    private final AccountService accounts;
    private final ObjectProvider<ResidentNotifications> notifications;

    public ResidentNavigation(AccountService accounts, ObjectProvider<ResidentNotifications> notifications) {
        this.accounts = accounts;
        this.notifications = notifications;
    }

    @ModelAttribute
    void menu(@AuthenticationPrincipal AccountIdentity account, Model model) throws SQLException {
        if (account != null && account.role() == AccountIdentity.Role.RESIDENT) {
            model.addAttribute("residentName", accounts.profile(account).displayName());
            model.addAttribute("unreadCount", notifications.getObject().unread(account.id(), HouseholdService.today()));
        }
    }
}
