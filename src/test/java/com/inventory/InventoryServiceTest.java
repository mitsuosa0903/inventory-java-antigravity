package com.inventory;

import com.inventory.model.InventoryItem;
import com.inventory.repository.InventoryRepository;
import com.inventory.service.InventoryService;
import com.inventory.util.JsonUtil;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * 外部ライブラリ非依存の自動テストスイート。
 */
public class InventoryServiceTest {

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        testCreateAndCalculateTotal();
        testAdjustQuantityAndPreventNegative();
        testDeleteItem();
        testMasterManagementAndDuplicatePrevention();
        testValidationErrors();
        testPersistenceAcrossRestart();
        testJsonRoundTrip();

        System.out.println("==========================================");
        System.out.println("全 " + passed + " 件のテストが成功しました！");
        System.out.println("==========================================");
    }

    private static void testCreateAndCalculateTotal() throws Exception {
        Path tmp = Files.createTempFile("inv-test-1-", ".json");
        Files.deleteIfExists(tmp);
        try {
            InventoryService service = new InventoryService(new InventoryRepository(tmp));
            InventoryItem apple = service.createItem("2026-11-30", "りんご", "食品", 5, "個", 150);
            InventoryItem pc = service.createItem("2026-11-30", "ノートPC", "電化製品", 2, "台", 80000);

            assertEquals(750L, apple.subtotal(), "りんごの小計");
            assertEquals(160000L, pc.subtotal(), "ノートPCの小計");

            List<InventoryItem> all = service.getAllItems();
            assertEquals(2, all.size(), "登録件数");
            assertEquals("ノートPC", all.get(0).name(), "ID降順ソート");
            assertEquals(160750L, service.calculateTotalAssetValue(all), "合計資産額");
            passed++;
            System.out.println("[PASS] testCreateAndCalculateTotal");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testAdjustQuantityAndPreventNegative() throws Exception {
        Path tmp = Files.createTempFile("inv-test-2-", ".json");
        Files.deleteIfExists(tmp);
        try {
            InventoryService service = new InventoryService(new InventoryRepository(tmp));
            InventoryItem item = service.createItem("2026-11-30", "みかん", "食品", 2, "個", 100);

            InventoryItem plus = service.adjustQuantity(item.id(), 1);
            assertEquals(3, plus.quantity(), "数量+1");
            assertEquals(300L, plus.subtotal(), "小計更新");

            InventoryItem zeroGuard = service.adjustQuantity(item.id(), -10);
            assertEquals(0, zeroGuard.quantity(), "マイナス在庫防止");
            assertEquals(0L, zeroGuard.subtotal(), "数量0の小計");
            passed++;
            System.out.println("[PASS] testAdjustQuantityAndPreventNegative");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testDeleteItem() throws Exception {
        Path tmp = Files.createTempFile("inv-test-3-", ".json");
        Files.deleteIfExists(tmp);
        try {
            InventoryService service = new InventoryService(new InventoryRepository(tmp));
            InventoryItem item = service.createItem("2026-11-30", "削除対象", "備品", 1, "個", 500);
            service.deleteItem(item.id());
            assertEquals(0, service.getAllItems().size(), "削除後の件数");

            assertThrows(NoSuchElementException.class, () -> service.deleteItem(9999L), "存在しないID削除");
            passed++;
            System.out.println("[PASS] testDeleteItem");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testMasterManagementAndDuplicatePrevention() throws Exception {
        Path tmp = Files.createTempFile("inv-test-4-", ".json");
        Files.deleteIfExists(tmp);
        try {
            InventoryService service = new InventoryService(new InventoryRepository(tmp));
            assertEquals(List.of("食品", "備品", "電化製品"), service.getCategories(), "初期カテゴリ");
            assertEquals(List.of("個", "台", "ケース"), service.getUnits(), "初期単位");

            service.addCategory("飲料");
            service.addUnit("箱");
            assertTrue(service.getCategories().contains("飲料"), "新規カテゴリ追加");
            assertTrue(service.getUnits().contains("箱"), "新規単位追加");

            assertThrows(InventoryService.DuplicateMasterException.class,
                    () -> service.addCategory("飲料"), "重複カテゴリ防止");
            assertThrows(InventoryService.DuplicateMasterException.class,
                    () -> service.addUnit("箱"), "重複単位防止");
            passed++;
            System.out.println("[PASS] testMasterManagementAndDuplicatePrevention");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testValidationErrors() throws Exception {
        Path tmp = Files.createTempFile("inv-test-5-", ".json");
        Files.deleteIfExists(tmp);
        try {
            InventoryService service = new InventoryService(new InventoryRepository(tmp));
            assertThrows(IllegalArgumentException.class,
                    () -> service.createItem("2026-11-30", "", "食品", 1, "個", 100), "空の商品名");
            assertThrows(IllegalArgumentException.class,
                    () -> service.createItem("2026-11-30", "テスト", "食品", -1, "個", 100), "負の数量");
            assertThrows(IllegalArgumentException.class,
                    () -> service.createItem("2026-11-30", "テスト", "食品", 1, "個", -50), "負の単価");
            passed++;
            System.out.println("[PASS] testValidationErrors");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testPersistenceAcrossRestart() throws Exception {
        Path tmp = Files.createTempFile("inv-test-6-", ".json");
        Files.deleteIfExists(tmp);
        try {
            InventoryService first = new InventoryService(new InventoryRepository(tmp));
            first.addCategory("文房具");
            first.createItem("2026-11-30", "ボールペン", "文房具", 10, "本", 120);

            // 再起動をシミュレート
            InventoryService restarted = new InventoryService(new InventoryRepository(tmp));
            assertTrue(restarted.getCategories().contains("文房具"), "カテゴリ永続化");
            List<InventoryItem> items = restarted.getAllItems();
            assertEquals(1, items.size(), "在庫件数永続化");
            assertEquals("ボールペン", items.get(0).name(), "商品名永続化");
            assertEquals(1200L, items.get(0).subtotal(), "小計復元");
            passed++;
            System.out.println("[PASS] testPersistenceAcrossRestart");
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void testJsonRoundTrip() {
        Map<String, Object> original = Map.of(
                "text", "改行\n\"引用\"\\日本語",
                "num", 42L,
                "list", List.of("A", "B")
        );
        String json = JsonUtil.stringify(original);
        Map<String, Object> parsed = JsonUtil.parseObject(json);
        assertEquals("改行\n\"引用\"\\日本語", parsed.get("text"), "文字列ラウンドトリップ");
        assertEquals(42L, parsed.get("num"), "数値ラウンドトリップ");
        assertEquals(List.of("A", "B"), parsed.get("list"), "配列ラウンドトリップ");
        passed++;
        System.out.println("[PASS] testJsonRoundTrip");
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(label + " 失敗: expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertTrue(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label + " 失敗: expected true");
        }
    }

    private static void assertThrows(Class<? extends Throwable> expected, Runnable action, String label) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expected.isInstance(t)) {
                return;
            }
            throw new AssertionError(label + " 失敗: 予期しない例外 " + t.getClass().getName(), t);
        }
        throw new AssertionError(label + " 失敗: 例外 " + expected.getSimpleName() + " が発生しませんでした");
    }
}
