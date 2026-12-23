package net.liqidator.app.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.transaction.annotation.EnableTransactionManagement;

// Without it @Transactional does nothing outside Spring Data repositories: this app has several data sources and does
// not use the Spring Boot module that would switch it on.
@EnableTransactionManagement
@SpringBootApplication
public class CoreApplication {

	public static void main(String[] args) {
		SpringApplication.run(CoreApplication.class, args);
	}

}
