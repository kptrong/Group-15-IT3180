package vn.edu.hust.it3180.bluemoon.billing;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ChargeGenerationScheduler {
    static final ZoneId VIETNAM_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final Logger log = LoggerFactory.getLogger(ChargeGenerationScheduler.class);

    private final MonthlyCharges charges;
    private final boolean monthlyEnabled;
    private final boolean annualEnabled;
    private final Clock clock;

    @Autowired
    public ChargeGenerationScheduler(
            MonthlyCharges charges,
            @Value("${bluemoon.schedule.monthly.enabled:false}") boolean monthlyEnabled,
            @Value("${bluemoon.schedule.annual.enabled:false}") boolean annualEnabled) {
        this(charges, monthlyEnabled, annualEnabled, Clock.system(VIETNAM_ZONE));
    }

    ChargeGenerationScheduler(MonthlyCharges charges, boolean monthlyEnabled, boolean annualEnabled, Clock clock) {
        this.charges = charges;
        this.monthlyEnabled = monthlyEnabled;
        this.annualEnabled = annualEnabled;
        this.clock = clock;
    }

    @Scheduled(cron = "${bluemoon.schedule.monthly.cron:0 5 0 1 * *}", zone = "Asia/Ho_Chi_Minh")
    public void runMonthly() {
        if (!monthlyEnabled) return;
        YearMonth month = YearMonth.now(clock);
        try {
            var result = charges.generateScheduled(month);
            log.info("Lịch sinh phiếu tháng {} hoàn tất (lần #{}): tạo mới {}, đã có {}, thiếu dữ liệu {}, miễn {}",
                    month, result.run(), result.count("TAO_MOI"), result.count("DA_CO"),
                    result.count("THIEU_DU_LIEU"), result.count("MIEN"));
        } catch (SQLException | RuntimeException failure) {
            log.error("Lịch sinh phiếu tháng {} gặp lỗi: {}", month, failure.getMessage(), failure);
        }
    }

    @Scheduled(cron = "${bluemoon.schedule.annual.cron:0 10 0 1 1 *}", zone = "Asia/Ho_Chi_Minh")
    public void runAnnual() {
        if (!annualEnabled) return;
        int year = LocalDate.now(clock).getYear();
        try {
            var result = charges.generateAnnualScheduled(year);
            log.info("Lịch sinh phiếu năm {} hoàn tất (lần #{}): tạo mới {}, đã có {}, thiếu dữ liệu {}",
                    year, result.run(), result.count("TAO_MOI"), result.count("DA_CO"),
                    result.count("THIEU_DU_LIEU"));
        } catch (SQLException | RuntimeException failure) {
            log.error("Lịch sinh phiếu năm {} gặp lỗi: {}", year, failure.getMessage(), failure);
        }
    }
}
