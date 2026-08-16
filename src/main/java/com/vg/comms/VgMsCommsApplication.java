package com.vg.comms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableCaching
public class VgMsCommsApplication {

	public static void main(String[] args) {
		SpringApplication.run(VgMsCommsApplication.class, args);
	}

}
