package com.inventory.service;

import com.inventory.model.InventoryItem;
import com.inventory.repository.InventoryRepository;

import java.util.List;
import java.util.NoSuchElementException;

/**
 * 在庫管理のビジネスロジックおよびバリデーションを担当するサービス層。
 */
public class InventoryService {

    private final InventoryRepository repository;

    public InventoryService(InventoryRepository repository) {
        this.repository = repository;
    }

    public List<InventoryItem> getAllItems() {
        return repository.findAllItems();
    }

    public long calculateTotalAssetValue(List<InventoryItem> items) {
        long total = 0L;
        for (InventoryItem item : items) {
            total += item.subtotal();
        }
        return total;
    }

    public InventoryItem createItem(String date, String name, String category, int quantity, String unit, long price) {
        String trimmedDate = requireNonBlank(date, "日付");
        String trimmedName = requireNonBlank(name, "商品名");
        String trimmedCategory = requireNonBlank(category, "カテゴリ");
        String trimmedUnit = requireNonBlank(unit, "単位");

        if (quantity < 0) {
            throw new IllegalArgumentException("数量は0以上の整数を入力してください");
        }
        if (price < 0) {
            throw new IllegalArgumentException("単価は0以上の整数を入力してください");
        }
        return repository.saveItem(trimmedDate, trimmedName, trimmedCategory, quantity, trimmedUnit, price);
    }

    public InventoryItem adjustQuantity(long id, int delta) {
        return repository.adjustQuantity(id, delta)
                .orElseThrow(() -> new NoSuchElementException("指定された在庫が見つかりません (id=" + id + ")"));
    }

    public void deleteItem(long id) {
        if (!repository.deleteItem(id)) {
            throw new NoSuchElementException("指定された在庫が見つかりません (id=" + id + ")");
        }
    }

    public List<String> getCategories() {
        return repository.findAllCategories();
    }

    public List<String> getUnits() {
        return repository.findAllUnits();
    }

    public void addCategory(String name) {
        String trimmed = requireNonBlank(name, "カテゴリ名");
        if (!repository.addCategory(trimmed)) {
            throw new DuplicateMasterException("カテゴリ '" + trimmed + "' は既に登録されています");
        }
    }

    public void addUnit(String name) {
        String trimmed = requireNonBlank(name, "単位名");
        if (!repository.addUnit(trimmed)) {
            throw new DuplicateMasterException("単位 '" + trimmed + "' は既に登録されています");
        }
    }

    private String requireNonBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(fieldName + "を入力してください");
        }
        return value.trim();
    }

    public static class DuplicateMasterException extends RuntimeException {
        public DuplicateMasterException(String message) {
            super(message);
        }
    }
}
