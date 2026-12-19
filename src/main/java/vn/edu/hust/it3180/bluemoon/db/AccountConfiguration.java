package vn.edu.hust.it3180.bluemoon.db;

import java.sql.SQLException;
import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import vn.edu.hust.it3180.bluemoon.account.AccountService;

@Configuration(proxyBeanMethods = false)
public class AccountConfiguration {

    @Bean
    DataSource dataSource() {
        var flyway = Database.fromEnvironment();
        flyway.migrate();
        return flyway.getConfiguration().getDataSource();
    }

    @Bean
    @Profile("demo")
    ApplicationRunner loadBillingDemo(DataSource dataSource) {
        // Keep demo scripts out of the schema history so the same database can also run without this profile.
        return args -> Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/demo")
                .table("flyway_demo_schema_history")
                .sqlMigrationPrefix("tv")
                .sqlMigrationSeparator("_")
                .validateMigrationNaming(true)
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .cleanDisabled(true)
                .load()
                .migrate();
    }

    @Bean
    AccountService accountService(DataSource dataSource) throws SQLException {
        var accounts = new AccountService(dataSource);
        if (accounts.bootstrapFromEnvironment()) {
            LoggerFactory.getLogger(AccountConfiguration.class)
                    .info("Created the first BlueMoon administrator");
        }
        return accounts;
    }
}
