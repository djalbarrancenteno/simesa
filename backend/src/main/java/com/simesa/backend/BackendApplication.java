package com.simesa.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Aplicación principal del backend SIMESA.
 * {@code @EnableScheduling} activa los respaldos programados de
 * {@code BackupService} (RNF-10): cada job se autoguarda con su property
 * ({@code backup.enabled} / {@code backup.h2-enabled}).
 */
@SpringBootApplication
@EnableScheduling
public class BackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(BackendApplication.class, args);
	}

}
