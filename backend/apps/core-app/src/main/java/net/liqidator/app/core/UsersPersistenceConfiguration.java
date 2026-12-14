package net.liqidator.app.core;

import com.zaxxer.hikari.HikariDataSource;
import org.flywaydb.core.Flyway;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** TECHNOLOGY-014: the Users BC has its own database role, pool and Flyway run. */
@Configuration(proxyBeanMethods = false)
class UsersPersistenceConfiguration {
    @Bean
    @ConfigurationProperties("liqidator.users.datasource") // jdbc-url, username, password
    HikariDataSource usersDataSource() {
        return new HikariDataSource();
    }

    @Bean(initMethod = "migrate")
    Flyway usersFlyway(HikariDataSource usersDataSource) {
        return Flyway.configure()
                .dataSource(usersDataSource)
                .defaultSchema("users")
                .createSchemas(false) // provisioned by db/provision.sql; the role cannot create schemas
                .locations("classpath:db/migration/users")
                .load();
    }
}
