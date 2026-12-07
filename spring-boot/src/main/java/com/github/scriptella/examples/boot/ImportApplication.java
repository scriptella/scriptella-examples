package com.github.scriptella.examples.boot;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;

@SpringBootApplication
public class ImportApplication {
    public static void main(String[] args) {
        SpringApplication.run(ImportApplication.class, args);
    }

    @Bean
    @Order(0)
    ApplicationRunner startupImport(ContactImportService imports) {
        return args -> {
            imports.importContacts("startup");
            System.out.println("Startup contact import completed");
        };
    }
}
