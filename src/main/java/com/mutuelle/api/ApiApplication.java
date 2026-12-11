package com.mutuelle.api;

import com.mutuelle.api.config.PortSelector;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ApiApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(ApiApplication.class);
		// Port imposé par l'hébergeur, sinon premier port libre de SERVER_PORTS
		application.addListeners(new PortSelector());
		application.run(args);
	}

}
