package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import vn.edu.hust.it3180.bluemoon.account.AccountIdentity;

@Service
public class ScheduleSettings {
    public enum Mode { DEFAULT, ON, OFF }

    public record Schedule(Mode monthly, Mode annual, boolean monthlyDefault, boolean annualDefault) {
        public boolean monthlyEnabled() { return monthly == Mode.DEFAULT ? monthlyDefault : monthly == Mode.ON; }
        public boolean annualEnabled() { return annual == Mode.DEFAULT ? annualDefault : annual == Mode.ON; }
    }

    private final DataSource source;
    private final boolean monthlyDefault;
    private final boolean annualDefault;

    public ScheduleSettings(DataSource source,
                            @Value("${bluemoon.schedule.monthly.enabled:false}") boolean monthlyDefault,
                            @Value("${bluemoon.schedule.annual.enabled:false}") boolean annualDefault) {
        this.source = source;
        this.monthlyDefault = monthlyDefault;
        this.annualDefault = annualDefault;
    }

    public Schedule current() throws SQLException {
        try (var db = source.getConnection();
             var statement = db.prepareStatement("SELECT thang, nam FROM cau_hinh_lich WHERE id = 1");
             var row = statement.executeQuery()) {
            if (!row.next()) throw new SQLException("Thiếu cấu hình lịch sinh phiếu.");
            return new Schedule(mode(row.getObject(1, Boolean.class)), mode(row.getObject(2, Boolean.class)),
                    monthlyDefault, annualDefault);
        }
    }

    public void save(AccountIdentity actor, Mode monthly, Mode annual) throws SQLException {
        if (actor.role() != AccountIdentity.Role.CAP_TAI_KHOAN) throw new SecurityException();
        String sql = """
                UPDATE cau_hinh_lich SET thang = ?, nam = ?, cap_nhat_boi = ?, cap_nhat_luc = UTC_TIMESTAMP(3)
                WHERE id = 1 AND EXISTS (SELECT 1 FROM tai_khoan WHERE id = ?
                    AND quyen = 'CAP_TAI_KHOAN' AND trang_thai = 'HOAT_DONG')
                """;
        try (var db = source.getConnection(); var statement = db.prepareStatement(sql)) {
            statement.setObject(1, monthly == Mode.DEFAULT ? null : monthly == Mode.ON);
            statement.setObject(2, annual == Mode.DEFAULT ? null : annual == Mode.ON);
            statement.setLong(3, actor.id());
            statement.setLong(4, actor.id());
            if (statement.executeUpdate() != 1) throw new SecurityException();
        }
    }

    private static Mode mode(Boolean enabled) {
        if (enabled == null) return Mode.DEFAULT;
        return enabled ? Mode.ON : Mode.OFF;
    }
}
