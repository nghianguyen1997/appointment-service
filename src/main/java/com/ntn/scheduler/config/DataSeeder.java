package com.ntn.scheduler.config;

import com.ntn.scheduler.entity.*;
import com.ntn.scheduler.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataSeeder implements ApplicationRunner {

    private final CustomerRepository customerRepository;
    private final VehicleRepository vehicleRepository;
    private final DealershipRepository dealershipRepository;
    private final ServiceTypeRepository serviceTypeRepository;
    private final ServiceBayRepository serviceBayRepository;
    private final TechnicianRepository technicianRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (dealershipRepository.count() > 0) {
            log.info("Seed data already present, skipping.");
            return;
        }
        log.info("Seeding reference data...");

        // ── Service Types ──────────────────────────────────────────────────────
        ServiceType oilChange = serviceTypeRepository.save(ServiceType.builder()
                .name("Oil Change")
                .description("Standard engine oil and filter replacement")
                .durationMinutes(30)
                .bufferMinutes(10)   // 10 min cleanup/fluid disposal
                .build());

        ServiceType tyreRotation = serviceTypeRepository.save(ServiceType.builder()
                .name("Tyre Rotation")
                .description("Rotating tyres to ensure even wear")
                .durationMinutes(45)
                .bufferMinutes(10)   // 10 min torque check + bay reset
                .build());

        ServiceType brakeService = serviceTypeRepository.save(ServiceType.builder()
                .name("Brake Service")
                .description("Inspection and replacement of brake pads/discs")
                .durationMinutes(90)
                .bufferMinutes(15)   // 15 min test drive + post-service inspection
                .build());

        ServiceType fullService = serviceTypeRepository.save(ServiceType.builder()
                .name("Full Service")
                .description("Comprehensive vehicle inspection and maintenance")
                .durationMinutes(180)
                .bufferMinutes(30)   // 30 min paperwork + road test
                .build());

        // ── Dealership 1 ───────────────────────────────────────────────────────
        Dealership d1 = dealershipRepository.save(Dealership.builder()
                .name("Downtown AutoCare")
                .location("123 Main Street, Central City")
                .build());

        ServiceBay bay1a = serviceBayRepository.save(ServiceBay.builder().bayNumber("A1").dealership(d1).build());
        ServiceBay bay1b = serviceBayRepository.save(ServiceBay.builder().bayNumber("A2").dealership(d1).build());
        ServiceBay bay1c = serviceBayRepository.save(ServiceBay.builder().bayNumber("A3").dealership(d1).build());

        Technician alice = createTechnician("Alice Chen", d1, List.of(oilChange, tyreRotation, brakeService, fullService));
        Technician bob   = createTechnician("Bob Martinez", d1, List.of(oilChange, tyreRotation));
        Technician carol = createTechnician("Carol Singh", d1, List.of(brakeService, fullService));

        // ── Dealership 2 ───────────────────────────────────────────────────────
        Dealership d2 = dealershipRepository.save(Dealership.builder()
                .name("Northside Motors")
                .location("456 North Road, Northgate")
                .build());

        ServiceBay bay2a = serviceBayRepository.save(ServiceBay.builder().bayNumber("B1").dealership(d2).build());
        ServiceBay bay2b = serviceBayRepository.save(ServiceBay.builder().bayNumber("B2").dealership(d2).build());

        Technician dave = createTechnician("Dave Johnson", d2, List.of(oilChange, tyreRotation, brakeService));
        Technician eve  = createTechnician("Eve Williams", d2, List.of(fullService, brakeService));

        // ── Customers & Vehicles ─────────────────────────────────────────────────
        Customer c1 = customerRepository.save(Customer.builder()
                .name("John Smith").email("john.smith@example.com").phone("555-0101").build());
        vehicleRepository.save(Vehicle.builder()
                .licensePlate("ABC-1234").make("Toyota").model("Camry").year(2021).customer(c1).build());
        vehicleRepository.save(Vehicle.builder()
                .licensePlate("DEF-5678").make("Honda").model("Civic").year(2019).customer(c1).build());

        Customer c2 = customerRepository.save(Customer.builder()
                .name("Jane Doe").email("jane.doe@example.com").phone("555-0202").build());
        vehicleRepository.save(Vehicle.builder()
                .licensePlate("GHI-9012").make("Ford").model("Mustang").year(2022).customer(c2).build());

        Customer c3 = customerRepository.save(Customer.builder()
                .name("Carlos Ruiz").email("carlos.ruiz@example.com").phone("555-0303").build());
        vehicleRepository.save(Vehicle.builder()
                .licensePlate("JKL-3456").make("BMW").model("3 Series").year(2020).customer(c3).build());

        log.info("Seed data loaded: {} service types, {} dealerships, {} customers",
                serviceTypeRepository.count(), dealershipRepository.count(), customerRepository.count());
    }

    private Technician createTechnician(String name, Dealership dealership, List<ServiceType> serviceTypes) {
        Technician t = Technician.builder()
                .name(name)
                .dealership(dealership)
                .qualifiedServiceTypes(serviceTypes)
                .build();
        return technicianRepository.save(t);
    }
}


