package vn.edu.hust.it3180.bluemoon.db;

import java.sql.SQLException;

import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Configuration(proxyBeanMethods = false)
public class AccountConfiguration {
    @Bean
    javax.sql.DataSource dataSource() {
        var flyway = Database.fromEnvironment();
        flyway.migrate();
        return flyway.getConfiguration().getDataSource();
    }

    @Bean
    AccountService accountService(javax.sql.DataSource dataSource) throws SQLException {
        var accounts = new AccountService(dataSource);
        if (accounts.bootstrapFromEnvironment()) {
            LoggerFactory.getLogger(AccountConfiguration.class).info("Created the first BlueMoon administrator");
        }
        return accounts;
    }
}
