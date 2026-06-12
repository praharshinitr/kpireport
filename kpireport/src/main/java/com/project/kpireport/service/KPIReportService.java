package com.project.kpireport.service;

import com.project.kpireport.client.AuditLogClient;
import com.project.kpireport.client.InventoryClient;
import com.project.kpireport.client.NotificationClient;
import com.project.kpireport.client.SaleClient;
import com.project.kpireport.db.KPIReportRepository;
import com.project.kpireport.dto.*;
import com.project.kpireport.exception.ResourceNotFoundException;
import com.project.kpireport.model.KPIReport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class KPIReportService {

    @Autowired
    private KPIReportRepository kpiReportRepository;

    @Autowired
    private SaleClient saleClient;

    @Autowired
    private InventoryClient inventoryClient;

    @Autowired
    private AuditLogClient auditLogClient;

    @Autowired
    private NotificationClient notificationClient;

    private static final double SHRINKAGE_THRESHOLD = 5.0;
    private static final double MIN_STOCK_TURNOVER  = 2.0;
    private static final double MIN_SALES_GROWTH    = 0.0;

    // ── AUDIT HELPER ──────────────────────────────────────────────────────────
    private void sendAudit(String action) {
        try {
            auditLogClient.log(new AuditLogRequestDTO(
                    1L, action, "kpi-service"
            ));
        } catch (Exception e) {
            System.err.println("[AuditLog] Failed: " + e.getMessage());
        }
    }

    // ── NOTIFICATION HELPER ───────────────────────────────────────────────────
    private void sendNotification(String scope, String reason) {
        try {
            notificationClient.send(new NotificationRequestDTO(
                    1L,
                    "KPI Alert for scope: " + scope + " | " + reason,
                    "KPI"
            ));
        } catch (Exception e) {
            System.err.println("[Notification] Failed: " + e.getMessage());
        }
    }

    // ── SAVE ──────────────────────────────────────────────────────────────────
    public KPIReportResponseDTO saveReport(KPIReportRequestDTO dto) {

        Double stockTurnover = 0.0;
        Double salesGrowth   = 0.0;
        Double shrinkageRate = 0.0;

        try {
            List<SaleDTO> currentSales = saleClient.getSalesByDateRange(
                    dto.getCurrentStart(), dto.getCurrentEnd());
            List<SaleDTO> previousSales = saleClient.getSalesByDateRange(
                    dto.getPreviousStart(), dto.getPreviousEnd());

            double currentTotal = currentSales.stream()
                    .filter(s -> "COMPLETED".equalsIgnoreCase(s.getStatus()))
                    .mapToDouble(s -> s.getAmount() != null ? s.getAmount() : 0.0)
                    .sum();

            double previousTotal = previousSales.stream()
                    .filter(s -> "COMPLETED".equalsIgnoreCase(s.getStatus()))
                    .mapToDouble(s -> s.getAmount() != null ? s.getAmount() : 0.0)
                    .sum();

            salesGrowth = (previousTotal > 0)
                    ? round(((currentTotal - previousTotal) / previousTotal) * 100)
                    : 0.0;

            List<InventoryDTO> inventoryList = inventoryClient.getAllInventory();

            double totalQuantity = inventoryList.stream()
                    .filter(i -> "ACTIVE".equalsIgnoreCase(i.getStatus()))
                    .mapToDouble(i -> i.getQuantityOnHand() != null ? i.getQuantityOnHand() : 0)
                    .sum();

            double totalSafetyStock = inventoryList.stream()
                    .filter(i -> "ACTIVE".equalsIgnoreCase(i.getStatus()))
                    .mapToDouble(i -> i.getSafetyStock() != null ? i.getSafetyStock() : 0)
                    .sum();

            stockTurnover = (totalQuantity > 0)
                    ? round(currentTotal / totalQuantity)
                    : 0.0;

            shrinkageRate = (totalSafetyStock > 0 && totalSafetyStock > totalQuantity)
                    ? round(((totalSafetyStock - totalQuantity) / totalSafetyStock) * 100)
                    : 0.0;

        } catch (Exception e) {
            System.err.println("[KPI] Failed to fetch from Sale/Inventory: " + e.getMessage());
        }

        String metrics = String.format(
                "Stock Turnover: %.2f | Sales Growth: %.1f%% | Shrinkage: %.1f%%",
                stockTurnover, salesGrowth, shrinkageRate);

        KPIReport report = new KPIReport();
        report.setScope(dto.getScope());
        report.setMetrics(metrics);
        report.setGeneratedDate(LocalDate.now());
        report.setStatus("ACTIVE");
        report.setStockTurnover(stockTurnover);
        report.setSalesGrowth(salesGrowth);
        report.setShrinkageRate(shrinkageRate);
        report.setCurrentStart(dto.getCurrentStart());
        report.setCurrentEnd(dto.getCurrentEnd());
        report.setPreviousStart(dto.getPreviousStart());
        report.setPreviousEnd(dto.getPreviousEnd());

        KPIReportResponseDTO result = mapToDTO(kpiReportRepository.save(report));

        sendAudit("INSERT | Scope: " + dto.getScope()
                + " | StockTurnover: " + stockTurnover
                + " | SalesGrowth: " + salesGrowth
                + " | Shrinkage: " + shrinkageRate);

        // notify if any threshold breached
        StringBuilder alertReasons = new StringBuilder();
        if (shrinkageRate > SHRINKAGE_THRESHOLD)
            alertReasons.append("Shrinkage ").append(shrinkageRate).append("% exceeds limit. ");
        if (salesGrowth < MIN_SALES_GROWTH)
            alertReasons.append("Sales growth negative (").append(salesGrowth).append("%). ");
        if (stockTurnover < MIN_STOCK_TURNOVER)
            alertReasons.append("Stock turnover ").append(stockTurnover).append(" below minimum. ");

        if (alertReasons.length() > 0) {
            sendNotification(dto.getScope(), alertReasons.toString().trim());
        }

        return result;
    }

    // ── UPDATE ────────────────────────────────────────────────────────────────
    public KPIReportResponseDTO updateReport(Long id, KPIReportRequestDTO dto) {
        KPIReport report = kpiReportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KPI report not found with ID: " + id));

        report.setScope(dto.getScope());
        if (dto.getMetrics() != null) {
            report.setMetrics(dto.getMetrics());
        }

        KPIReportResponseDTO result = mapToDTO(kpiReportRepository.save(report));
        sendAudit("UPDATE | ID: " + id + " | Scope: " + dto.getScope());
        return result;
    }

    // ── DELETE ────────────────────────────────────────────────────────────────
    public void deleteReport(Long id) {
        KPIReport report = kpiReportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KPI report not found with ID: " + id));
        report.setStatus("ARCHIVED");
        kpiReportRepository.save(report);
        sendAudit("ARCHIVE | ID: " + id + " | Scope: " + report.getScope());
    }

    // ── READ operations ───────────────────────────────────────────────────────
    public KPIReportResponseDTO getById(Long id) {
        return mapToDTO(kpiReportRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KPI report not found with ID: " + id)));
    }

    public List<KPIReportResponseDTO> getAllReports() {
        return kpiReportRepository.findAll().stream()
                .map(this::mapToDTO).collect(Collectors.toList());
    }

    public KPIReportResponseDTO getLatestByScope(String scope) {
        KPIReport report = kpiReportRepository
                .findFirstByScopeOrderByGeneratedDateDesc(scope);
        if (report == null) throw new ResourceNotFoundException(
                "No KPI report found for scope: " + scope);
        return mapToDTO(report);
    }

    public List<KPIReportResponseDTO> getTrendData(String scope, int lastXDays) {
        LocalDate startDate = LocalDate.now().minusDays(lastXDays);
        return kpiReportRepository
                .findByScopeAndGeneratedDateAfter(scope, startDate)
                .stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    public List<KPIReportResponseDTO> getByDateRange(LocalDate start, LocalDate end) {
        return kpiReportRepository.findByGeneratedDateBetween(start, end)
                .stream().map(this::mapToDTO).collect(Collectors.toList());
    }

    public Page<KPIReportResponseDTO> getAllPagesWithPagination(int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return kpiReportRepository.findAll(pageable).map(this::mapToDTO);
    }

    // ── MAP ENTITY TO DTO ─────────────────────────────────────────────────────
    private KPIReportResponseDTO mapToDTO(KPIReport r) {
        KPIReportResponseDTO dto = new KPIReportResponseDTO();
        dto.setReportId(r.getReportId());
        dto.setScope(r.getScope());
        dto.setMetrics(r.getMetrics());
        dto.setGeneratedDate(r.getGeneratedDate());
        dto.setStatus(r.getStatus());
        dto.setStockTurnover(r.getStockTurnover());
        dto.setSalesGrowth(r.getSalesGrowth());
        dto.setShrinkageRate(r.getShrinkageRate());
        dto.setCurrentStart(r.getCurrentStart());
        dto.setCurrentEnd(r.getCurrentEnd());
        dto.setPreviousStart(r.getPreviousStart());
        dto.setPreviousEnd(r.getPreviousEnd());
        return dto;
    }

    // ── ROUND TO 2 DECIMAL PLACES ─────────────────────────────────────────────
    private Double round(Double value) {
        if (value == null) return 0.0;
        return Math.round(value * 100.0) / 100.0;
    }
}