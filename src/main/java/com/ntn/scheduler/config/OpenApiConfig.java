package com.ntn.scheduler.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI appointmentSchedulerOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Appointment Service API")
                        .description("""
                                RESTful backend for the Appointment Service.
                                Manages vehicle service appointments with real-time resource availability
                                checks (service bays + qualified technicians) before confirming bookings.
                                """)
                        .version("1.0.0")
                        .contact(new Contact().name("KeyProject").email("contact@keyproject.com"))
                        .license(new License().name("MIT")));
    }
}


