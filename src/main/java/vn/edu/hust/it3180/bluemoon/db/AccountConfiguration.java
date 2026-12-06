package vn.edu.hust.it3180.bluemoon.db;

import java.sql.SQLException;

import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Configuration(proxyBeanMethods = false)
public class AccountConfiguration {
    @Bean
    AccountService accountService() throws SQLException {
        var flyway = Database.fromEnvironment();
        flyway.migrate();

        var accounts = new AccountService(flyway.getConfiguration().getDataSource());
        if (accounts.bootstrapFromEnvironment()) {
            LoggerFactory.getLogger(AccountConfiguration.class).info("Created the first BlueMoon administrator");
        }
        return accounts;
    }
}
