package com.project.kpireport.dto;

public class InventoryDTO {

    private Long inventoryId;
    private Integer quantityOnHand;
    private Integer safetyStock;
    private String status;

    public Long getInventoryId() { return inventoryId; }
    public void setInventoryId(Long inventoryId) { this.inventoryId = inventoryId; }
    public Integer getQuantityOnHand() { return quantityOnHand; }
    public void setQuantityOnHand(Integer quantityOnHand) { this.quantityOnHand = quantityOnHand; }
    public Integer getSafetyStock() { return safetyStock; }
    public void setSafetyStock(Integer safetyStock) { this.safetyStock = safetyStock; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}