package de.ct.manager.schedule.tenant;

import javax.sql.DataSource;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.zaxxer.hikari.HikariDataSource;

/**
 * Row level security of PostgreSQL (V4.5__row_level_security.sql): the role of the application, the club on every
 * connection, and no start without them. Other databases (H2 in the tests) are left alone.
 */
@Configuration(proxyBeanMethods = false)
public class TenantDatabaseConfig {

    private static final String POSTGRESQL_URL = "jdbc:postgresql:";

    @Bean
    ApplicationRole applicationRole(@Value("${spring.datasource.username:}") String name, @Value("${spring.datasource.password:}") String password) {
        return new ApplicationRole(name, password);
    }

    @Bean
    static BeanPostProcessor tenantDataSourcePostProcessor(ObjectProvider<CurrentTenant> currentTenant) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return isPostgres(bean) ? new TenantDataSource((DataSource) bean, currentTenant.getObject()) : bean;
            }
        };
    }

    /** Superusers see the rows of every club without any error, so the application does not start as one. */
    @Bean
    @DependsOnDatabaseInitialization
    InitializingBean rowLevelSecurityCheck(DataSource dataSource) {
        return () -> {
            if (dataSource instanceof TenantDataSource && !Boolean.FALSE.equals(new JdbcTemplate(dataSource)
                    .queryForObject("SELECT rolsuper OR rolbypassrls FROM pg_roles WHERE rolname = current_user", Boolean.class))) {
                throw new IllegalStateException("The row level security between the clubs does not apply to the database role of the application: "
                        + "spring.datasource.username must not be a superuser (default schedule_app), only spring.flyway.user");
            }
        };
    }

    private static boolean isPostgres(Object bean) {
        return bean instanceof HikariDataSource hikari && hikari.getJdbcUrl() != null && hikari.getJdbcUrl().startsWith(POSTGRESQL_URL);
    }
}
