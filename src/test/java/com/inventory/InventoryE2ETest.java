package com.inventory;

import com.inventory.repository.InventoryRepository;
import com.inventory.service.InventoryService;
import com.inventory.util.JsonUtil;
import com.inventory.web.InventoryHttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;

/**
 * 実サーバーを起動して HTTP リクエストで全エンドポイントと永続化を検証する E2E テスト。
 */
public class InventoryE2ETest {

    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private static int passed = 0;

    public static void main(String[] args) throws Exception {
        Path tempData = Files.createTempFile("inventory-e2e-", ".json");
        Files.deleteIfExists(tempData);
        Path staticDir = Path.of("src/main/resources/static");

        try {
            HttpServer server = startServer(tempData, staticDir);
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
            long survivingId;

            try {
                testIndexHtmlServed(baseUrl);
                testMastersCrudAndConflict(baseUrl);
                survivingId = testInventoryLifecycle(baseUrl);
                testValidationAndNotFound(baseUrl);
            } finally {
                server.stop(0);
            }

            // サーバー再起動後のデータ永続化確認
            HttpServer restarted = startServer(tempData, staticDir);
            String restartedUrl = "http://127.0.0.1:" + restarted.getAddress().getPort();
            try {
                testPersistenceAfterServerRestart(restartedUrl, survivingId);
            } finally {
                restarted.stop(0);
            }

            System.out.println("==========================================");
            System.out.println("全 " + passed + " 件の E2E テストが成功しました！");
            System.out.println("==========================================");
        } finally {
            Files.deleteIfExists(tempData);
        }
    }

    private static HttpServer startServer(Path dataPath, Path staticDir) throws Exception {
        InventoryRepository repo = new InventoryRepository(dataPath);
        InventoryService service = new InventoryService(repo);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", new InventoryHttpHandler(service, staticDir));
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.start();
        return server;
    }

    private static void testIndexHtmlServed(String baseUrl) throws Exception {
        HttpResponse<String> res = send("GET", baseUrl + "/", null);
        assertEquals(200, res.statusCode(), "GET / ステータス");
        String contentType = res.headers().firstValue("Content-Type").orElse("");
        assertTrue(contentType.contains("text/html"), "Content-Type が text/html");
        assertTrue(res.body().contains("ブラウザベース在庫管理システム"), "HTML タイトル確認");
        assertTrue(res.body().contains("/api/inventory"), "API 連携コード確認");
        passed++;
        System.out.println("[PASS] E2E: GET / (HTML配信)");
    }

    @SuppressWarnings("unchecked")
    private static void testMastersCrudAndConflict(String baseUrl) throws Exception {
        HttpResponse<String> initial = send("GET", baseUrl + "/api/masters", null);
        assertEquals(200, initial.statusCode(), "GET /api/masters ステータス");
        Map<String, Object> masters = JsonUtil.parseObject(initial.body());
        assertEquals(List.of("食品", "備品", "電化製品"), masters.get("categories"), "初期カテゴリ");
        assertEquals(List.of("個", "台", "ケース"), masters.get("units"), "初期単位");

        HttpResponse<String> addCat = send("POST", baseUrl + "/api/masters/categories", "{\"name\":\"飲料\"}");
        assertEquals(201, addCat.statusCode(), "カテゴリ追加 201");
        List<Object> cats = (List<Object>) JsonUtil.parseObject(addCat.body()).get("categories");
        assertTrue(cats.contains("飲料"), "追加カテゴリ反映");

        HttpResponse<String> dupCat = send("POST", baseUrl + "/api/masters/categories", "{\"name\":\"飲料\"}");
        assertEquals(409, dupCat.statusCode(), "重複カテゴリ 409");

        HttpResponse<String> addUnit = send("POST", baseUrl + "/api/masters/units", "{\"name\":\"本\"}");
        assertEquals(201, addUnit.statusCode(), "単位追加 201");
        List<Object> units = (List<Object>) JsonUtil.parseObject(addUnit.body()).get("units");
        assertTrue(units.contains("本"), "追加単位反映");

        HttpResponse<String> dupUnit = send("POST", baseUrl + "/api/masters/units", "{\"name\":\"本\"}");
        assertEquals(409, dupUnit.statusCode(), "重複単位 409");

        passed++;
        System.out.println("[PASS] E2E: マスタ取得・追加・重複防止 (200/201/409)");
    }

    @SuppressWarnings("unchecked")
    private static long testInventoryLifecycle(String baseUrl) throws Exception {
        // 1. 商品を2件登録
        String appleBody = "{\"date\":\"2026-11-30\",\"name\":\"テスト用りんご\",\"category\":\"食品\",\"quantity\":5,\"unit\":\"個\",\"price\":150}";
        HttpResponse<String> createApple = send("POST", baseUrl + "/api/inventory", appleBody);
        assertEquals(201, createApple.statusCode(), "りんご登録 201");
        Map<String, Object> apple = JsonUtil.parseObject(createApple.body());
        long appleId = ((Number) apple.get("id")).longValue();
        assertEquals(750L, ((Number) apple.get("subtotal")).longValue(), "りんご小計");

        String teaBody = "{\"date\":\"2026-11-30\",\"name\":\"緑茶\",\"category\":\"飲料\",\"quantity\":2,\"unit\":\"本\",\"price\":120}";
        HttpResponse<String> createTea = send("POST", baseUrl + "/api/inventory", teaBody);
        assertEquals(201, createTea.statusCode(), "緑茶登録 201");
        long teaId = ((Number) JsonUtil.parseObject(createTea.body()).get("id")).longValue();

        // 2. 一覧と合計資産額を確認 (750 + 240 = 990)
        HttpResponse<String> listRes = send("GET", baseUrl + "/api/inventory", null);
        assertEquals(200, listRes.statusCode(), "一覧取得 200");
        Map<String, Object> listJson = JsonUtil.parseObject(listRes.body());
        List<Object> items = (List<Object>) listJson.get("items");
        assertEquals(2, items.size(), "登録件数 2");
        assertEquals(990L, ((Number) listJson.get("totalAssetValue")).longValue(), "合計資産額 990");

        // 3. 数量 +1 (5 -> 6, 小計 900)
        HttpResponse<String> plusRes = send("PATCH", baseUrl + "/api/inventory/" + appleId + "/quantity", "{\"delta\":1}");
        assertEquals(200, plusRes.statusCode(), "数量加算 200");
        Map<String, Object> plusJson = JsonUtil.parseObject(plusRes.body());
        assertEquals(6L, ((Number) plusJson.get("quantity")).longValue(), "数量 6");
        assertEquals(900L, ((Number) plusJson.get("subtotal")).longValue(), "小計 900");

        // 4. 数量 -99 -> 0 ガード（マイナス在庫防止）
        HttpResponse<String> minusGuard = send("PATCH", baseUrl + "/api/inventory/" + appleId + "/quantity", "{\"delta\":-99}");
        assertEquals(200, minusGuard.statusCode(), "数量減算ガード 200");
        Map<String, Object> zeroJson = JsonUtil.parseObject(minusGuard.body());
        assertEquals(0L, ((Number) zeroJson.get("quantity")).longValue(), "数量 0 ガード");
        assertEquals(0L, ((Number) zeroJson.get("subtotal")).longValue(), "小計 0");

        // 5. りんごを削除し、緑茶のみ残ることを確認
        HttpResponse<String> delRes = send("DELETE", baseUrl + "/api/inventory/" + appleId, null);
        assertEquals(204, delRes.statusCode(), "削除 204");

        HttpResponse<String> afterDel = send("GET", baseUrl + "/api/inventory", null);
        Map<String, Object> afterDelJson = JsonUtil.parseObject(afterDel.body());
        assertEquals(1, ((List<Object>) afterDelJson.get("items")).size(), "削除後件数 1");
        assertEquals(240L, ((Number) afterDelJson.get("totalAssetValue")).longValue(), "削除後合計 240");

        passed++;
        System.out.println("[PASS] E2E: 在庫登録・一覧・数量増減（0ガード）・削除");
        return teaId;
    }

    private static void testValidationAndNotFound(String baseUrl) throws Exception {
        String blankName = "{\"date\":\"2026-11-30\",\"name\":\"  \",\"category\":\"食品\",\"quantity\":1,\"unit\":\"個\",\"price\":100}";
        assertEquals(400, send("POST", baseUrl + "/api/inventory", blankName).statusCode(), "空品名 400");

        String negativeQty = "{\"date\":\"2026-11-30\",\"name\":\"NG商品\",\"category\":\"食品\",\"quantity\":-5,\"unit\":\"個\",\"price\":100}";
        assertEquals(400, send("POST", baseUrl + "/api/inventory", negativeQty).statusCode(), "負数量 400");

        assertEquals(404, send("DELETE", baseUrl + "/api/inventory/99999", null).statusCode(), "存在しないID削除 404");
        assertEquals(404, send("PATCH", baseUrl + "/api/inventory/99999/quantity", "{\"delta\":1}").statusCode(), "存在しないID更新 404");

        passed++;
        System.out.println("[PASS] E2E: バリデーションエラー (400) & 未存在リソース (404)");
    }

    @SuppressWarnings("unchecked")
    private static void testPersistenceAfterServerRestart(String baseUrl, long expectedId) throws Exception {
        HttpResponse<String> invRes = send("GET", baseUrl + "/api/inventory", null);
        assertEquals(200, invRes.statusCode(), "再起動後 GET /api/inventory");
        Map<String, Object> invJson = JsonUtil.parseObject(invRes.body());
        List<Object> items = (List<Object>) invJson.get("items");
        assertEquals(1, items.size(), "再起動後の件数");
        Map<String, Object> item = (Map<String, Object>) items.get(0);
        assertEquals(expectedId, ((Number) item.get("id")).longValue(), "再起動後のID維持");
        assertEquals("緑茶", item.get("name"), "再起動後の品名維持");
        assertEquals(240L, ((Number) invJson.get("totalAssetValue")).longValue(), "再起動後の合計資産額");

        HttpResponse<String> mastersRes = send("GET", baseUrl + "/api/masters", null);
        Map<String, Object> masters = JsonUtil.parseObject(mastersRes.body());
        assertTrue(((List<Object>) masters.get("categories")).contains("飲料"), "再起動後のカテゴリ永続化");
        assertTrue(((List<Object>) masters.get("units")).contains("本"), "再起動後の単位永続化");

        passed++;
        System.out.println("[PASS] E2E: サーバー再起動後のデータ永続化・復元");
    }

    private static HttpResponse<String> send(String method, String url, String jsonBody) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(5));
        if (jsonBody != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(jsonBody));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (!Objects.equals(expected, actual)) {
            throw new AssertionError(label + " 失敗: expected=" + expected + ", actual=" + actual);
        }
    }

    private static void assertTrue(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label + " 失敗: expected true");
        }
    }
}
