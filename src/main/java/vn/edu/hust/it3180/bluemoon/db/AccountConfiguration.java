package vn.edu.hust.it3180.bluemoon.db;

import java.sql.SQLException;

import org.flywaydb.core.Flyway;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vn.edu.hust.it3180.bluemoon.account.AccountService;
import vn.edu.hust.it3180.bluemoon.reporting.FeeReport;

@Configuration(proxyBeanMethods = false)
public class AccountConfiguration {
    @Bean
    Flyway blueMoonFlyway() {
        var flyway = Database.fromEnvironment();
        flyway.migrate();
        return flyway;
    }

    @Bean
    AccountService accountService(Flyway flyway) throws SQLException {
        var accounts = new AccountService(flyway.getConfiguration().getDataSource());
        if (accounts.bootstrapFromEnvironment()) {
            LoggerFactory.getLogger(AccountConfiguration.class).info("Created the first BlueMoon administrator");
        }
        return accounts;
    }

    @Bean
    FeeReport feeReport(Flyway flyway) {
        return new FeeReport(flyway.getConfiguration().getDataSource());
    }
}
