package de.ct.manager.schedule;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableScheduling;

import de.ct.manager.schedule.tenant.CurrentTenant;
import de.ct.manager.schedule.util.AppName;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;

// not a @Component: the repository tests (@DataJpaTest) only see what is imported here, and Hibernate needs it there too
@Import(CurrentTenant.class)
@OpenAPIDefinition(info = @Info(title = AppName.FULL, version = "v1"))
@SpringBootApplication
@EnableScheduling
public class ScheduleApiApplication {

	public static void main(String[] args) {
		SpringApplication.run(ScheduleApiApplication.class, args);
	}

}
