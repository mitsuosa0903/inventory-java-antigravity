package com.inventory.model;

/**
 * 在庫アイテムを表すイミュータブルなドメインモデル。
 */
public record InventoryItem(
        long id,
        String date,
        String name,
        String category,
        int quantity,
        String unit,
        long price
) {
    /**
     * 小計（数量 × 単価）を返す。
     */
    public long subtotal() {
        return (long) quantity * price;
    }

    /**
     * 数量を変更した新しいインスタンスを返す（0未満にはならない）。
     */
    public InventoryItem withAdjustedQuantity(int delta) {
        int updated = Math.max(0, quantity + delta);
        return new InventoryItem(id, date, name, category, updated, unit, price);
    }
}
