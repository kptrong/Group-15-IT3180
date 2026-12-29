package vn.edu.hust.it3180.bluemoon.web;

import java.sql.SQLException;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ResponseStatusException;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;
import vn.edu.hust.it3180.bluemoon.notification.ManagerNotifications;

@ControllerAdvice(basePackageClasses = WorkspaceController.class)
public class ManagerNotificationNavigation {
    private final ObjectProvider<ManagerNotifications> notifications;

    public ManagerNotificationNavigation(ObjectProvider<ManagerNotifications> notifications) {
        this.notifications = notifications;
    }

    @ModelAttribute("managerNotificationCounts")
    ManagerNotifications.Counts counts(@AuthenticationPrincipal AccountIdentity account) throws SQLException {
        if (account == null || account.role() != AccountIdentity.Role.NGHIEP_VU) {
            return ManagerNotifications.Counts.EMPTY;
        }
        // A narrow MVC/test context can render navigation without loading database services.
        var service = notifications.getIfAvailable();
        if (service == null) return ManagerNotifications.Counts.EMPTY;
        try {
            var counts = service.counts(account);
            return counts == null ? ManagerNotifications.Counts.EMPTY : counts;
        } catch (SecurityException forbidden) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}
