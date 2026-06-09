package com.project.kpireport.controller;

import com.project.kpireport.dto.KPIReportRequestDTO;
import com.project.kpireport.dto.KPIReportResponseDTO;
import com.project.kpireport.service.KPIReportService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/kpi-reports")
public class KPIReportController {

    @Autowired
    private KPIReportService kpiReportService;

    // Create new KPI report
    @PostMapping
    public ResponseEntity<KPIReportResponseDTO> saveReport(
            @RequestBody KPIReportRequestDTO dto) {
        return ResponseEntity.ok(kpiReportService.saveReport(dto));
    }

    // Update existing KPI report
    @PutMapping("/{id}")
    public ResponseEntity<KPIReportResponseDTO> updateReport(
            @PathVariable Long id,
            @RequestBody KPIReportRequestDTO dto) {
        return ResponseEntity.ok(kpiReportService.updateReport(id, dto));
    }

    // Archive/Delete KPI report
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> archiveReport(@PathVariable Long id) {
        kpiReportService.deleteReport(id);
        return ResponseEntity.noContent().build();
    }

    // Get KPI report by ID
    @GetMapping("/{id}")
    public ResponseEntity<KPIReportResponseDTO> getById(@PathVariable Long id) {
        return ResponseEntity.ok(kpiReportService.getById(id));
    }

    // Get all KPI reports
    @GetMapping
    public ResponseEntity<List<KPIReportResponseDTO>> getAll() {
        return ResponseEntity.ok(kpiReportService.getAllReports());
    }

    // Get latest KPI report by scope
    @GetMapping("/scope/{scope}/latest")
    public ResponseEntity<KPIReportResponseDTO> getLatestByScope(@PathVariable String scope) {
        return ResponseEntity.ok(kpiReportService.getLatestByScope(scope));
    }

    // Get trend data for KPI reports
    @GetMapping("/scope/{scope}/trend")
    public ResponseEntity<List<KPIReportResponseDTO>> getTrend(
            @PathVariable String scope,
            @RequestParam(defaultValue = "30") int lastXDays) {
        return ResponseEntity.ok(kpiReportService.getTrendData(scope, lastXDays));
    }

    // Get KPI reports within a date range
    @GetMapping("/date-range")
    public ResponseEntity<List<KPIReportResponseDTO>> getByDateRange(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return ResponseEntity.ok(kpiReportService.getByDateRange(start, end));
    }

    // Get paginated KPI reports
    @GetMapping("/paginated")
    public ResponseEntity<Page<KPIReportResponseDTO>> getPaginated(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(kpiReportService.getAllPagesWithPagination(page, size));
    }
}
