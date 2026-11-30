package com.inventory.repository;

import com.inventory.model.InventoryItem;
import com.inventory.util.JsonUtil;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 在庫データおよびマスタ（カテゴリ・単位）の永続化を担当するリポジトリ。
 * JSONファイルへアトミックに保存し、起動時に自動復元する。
 */
public class InventoryRepository {

    private static final List<String> DEFAULT_CATEGORIES = List.of("食品", "備品", "電化製品");
    private static final List<String> DEFAULT_UNITS = List.of("個", "台", "ケース");

    private final Path storagePath;
    private final Set<String> categories = new LinkedHashSet<>();
    private final Set<String> units = new LinkedHashSet<>();
    private final Map<Long, InventoryItem> items = new LinkedHashMap<>();
    private long nextId = 1L;

    public InventoryRepository(Path storagePath) {
        this.storagePath = storagePath;
        loadOrInitialize();
    }

    public synchronized List<String> findAllCategories() {
        return List.copyOf(categories);
    }

    public synchronized List<String> findAllUnits() {
        return List.copyOf(units);
    }

    public synchronized boolean addCategory(String name) {
        if (!categories.add(name)) {
            return false;
        }
        save();
        return true;
    }

    public synchronized boolean addUnit(String name) {
        if (!units.add(name)) {
            return false;
        }
        save();
        return true;
    }

    public synchronized List<InventoryItem> findAllItems() {
        return items.values().stream()
                .sorted(Comparator.comparing(InventoryItem::date).reversed()
                        .thenComparing(Comparator.comparingLong(InventoryItem::id).reversed()))
                .toList();
    }

    public synchronized InventoryItem saveItem(String date, String name, String category, int quantity, String unit, long price) {
        long id = nextId++;
        InventoryItem item = new InventoryItem(id, date, name, category, quantity, unit, price);
        items.put(id, item);
        save();
        return item;
    }

    public synchronized Optional<InventoryItem> adjustQuantity(long id, int delta) {
        InventoryItem current = items.get(id);
        if (current == null) {
            return Optional.empty();
        }
        InventoryItem updated = current.withAdjustedQuantity(delta);
        items.put(id, updated);
        save();
        return Optional.of(updated);
    }

    public synchronized boolean deleteItem(long id) {
        if (items.remove(id) == null) {
            return false;
        }
        save();
        return true;
    }

    private void loadOrInitialize() {
        if (Files.exists(storagePath)) {
            try {
                String json = Files.readString(storagePath, StandardCharsets.UTF_8);
                Map<String, Object> root = JsonUtil.parseObject(json);
                loadFromMap(root);
                return;
            } catch (Exception e) {
                System.err.println("保存データの読み込みに失敗したため初期化します: " + e.getMessage());
            }
        }
        categories.clear();
        categories.addAll(DEFAULT_CATEGORIES);
        units.clear();
        units.addAll(DEFAULT_UNITS);
        items.clear();
        nextId = 1L;
        save();
    }

    @SuppressWarnings("unchecked")
    private void loadFromMap(Map<String, Object> root) {
        categories.clear();
        units.clear();
        items.clear();

        List<Object> loadedCategories = (List<Object>) root.getOrDefault("categories", List.of());
        for (Object c : loadedCategories) {
            categories.add(String.valueOf(c));
        }
        if (categories.isEmpty()) {
            categories.addAll(DEFAULT_CATEGORIES);
        }

        List<Object> loadedUnits = (List<Object>) root.getOrDefault("units", List.of());
        for (Object u : loadedUnits) {
            units.add(String.valueOf(u));
        }
        if (units.isEmpty()) {
            units.addAll(DEFAULT_UNITS);
        }

        long maxId = 0L;
        List<Object> loadedItems = (List<Object>) root.getOrDefault("items", List.of());
        for (Object obj : loadedItems) {
            Map<String, Object> m = (Map<String, Object>) obj;
            long id = ((Number) m.get("id")).longValue();
            String date = String.valueOf(m.get("date"));
            String name = String.valueOf(m.get("name"));
            String category = String.valueOf(m.get("category"));
            int quantity = ((Number) m.get("quantity")).intValue();
            String unit = String.valueOf(m.get("unit"));
            long price = ((Number) m.get("price")).longValue();
            items.put(id, new InventoryItem(id, date, name, category, quantity, unit, price));
            if (id > maxId) {
                maxId = id;
            }
        }
        Number savedNextId = (Number) root.get("nextId");
        nextId = Math.max(maxId + 1, savedNextId != null ? savedNextId.longValue() : 1L);
    }

    private void save() {
        try {
            Path parent = storagePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("nextId", nextId);
            payload.put("categories", new ArrayList<>(categories));
            payload.put("units", new ArrayList<>(units));

            List<Map<String, Object>> serializedItems = new ArrayList<>();
            for (InventoryItem item : items.values()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", item.id());
                m.put("date", item.date());
                m.put("name", item.name());
                m.put("category", item.category());
                m.put("quantity", item.quantity());
                m.put("unit", item.unit());
                m.put("price", item.price());
                serializedItems.add(m);
            }
            payload.put("items", serializedItems);

            Path tempFile = storagePath.resolveSibling(storagePath.getFileName() + ".tmp");
            Files.writeString(tempFile, JsonUtil.stringify(payload), StandardCharsets.UTF_8);
            Files.move(tempFile, storagePath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new IllegalStateException("データの保存に失敗しました: " + storagePath, e);
        }
    }
}
