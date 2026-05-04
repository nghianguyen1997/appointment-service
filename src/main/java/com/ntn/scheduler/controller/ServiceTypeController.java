package com.ntn.scheduler.controller;

import com.ntn.scheduler.dto.ServiceTypeResponse;
import com.ntn.scheduler.repository.ServiceTypeRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/service-types")
@RequiredArgsConstructor
@Tag(name = "Service Types", description = "Reference data for available service types")
public class ServiceTypeController {

    private final ServiceTypeRepository serviceTypeRepository;

    @GetMapping
    @Operation(summary = "List all service types")
    public ResponseEntity<List<ServiceTypeResponse>> listAll() {
        var list = serviceTypeRepository.findAll().stream()
                .map(st -> new ServiceTypeResponse(
                        st.getId(),
                        st.getName(),
                        st.getDescription(),
                        st.getDurationMinutes(),
                        st.getBufferMinutes()))
                .toList();
        return ResponseEntity.ok(list);
    }
}


