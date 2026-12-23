package net.liqidator.app.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.transaction.annotation.EnableTransactionManagement;

// Without it @Transactional does nothing outside Spring Data repositories. Spring Boot would switch it on too, but only
// while a library happens to bring in its transaction module.
@EnableTransactionManagement
@SpringBootApplication
public class CoreApplication {

	public static void main(String[] args) {
		SpringApplication.run(CoreApplication.class, args);
	}

}
