package com.inventory.web;

import com.inventory.model.InventoryItem;
import com.inventory.service.InventoryService;
import com.inventory.util.JsonUtil;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * REST API およびフロントエンド HTML を配信する HTTP ハンドラ。
 */
public class InventoryHttpHandler implements HttpHandler {

    private final InventoryService service;
    private final Path staticDir;

    public InventoryHttpHandler(InventoryService service, Path staticDir) {
        this.service = service;
        this.staticDir = staticDir;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();

        try {
            if ("OPTIONS".equalsIgnoreCase(method)) {
                addCorsHeaders(exchange.getResponseHeaders());
                exchange.sendResponseHeaders(204, -1);
                return;
            }

            if ("GET".equalsIgnoreCase(method) && ("/".equals(path) || "/index.html".equals(path))) {
                serveIndexHtml(exchange);
                return;
            }

            if ("/api/inventory".equals(path)) {
                if ("GET".equalsIgnoreCase(method)) {
                    handleGetInventory(exchange);
                    return;
                }
                if ("POST".equalsIgnoreCase(method)) {
                    handleCreateInventory(exchange);
                    return;
                }
                sendJson(exchange, 405, Map.of("error", "許可されていないメソッドです"));
                return;
            }

            if (path.startsWith("/api/inventory/")) {
                handleInventoryById(exchange, method, path);
                return;
            }

            if ("/api/masters".equals(path) && "GET".equalsIgnoreCase(method)) {
                handleGetMasters(exchange);
                return;
            }

            if ("/api/masters/categories".equals(path) && "POST".equalsIgnoreCase(method)) {
                handleAddCategory(exchange);
                return;
            }

            if ("/api/masters/units".equals(path) && "POST".equalsIgnoreCase(method)) {
                handleAddUnit(exchange);
                return;
            }

            sendJson(exchange, 404, Map.of("error", "エンドポイントが見つかりません: " + path));
        } catch (IllegalArgumentException e) {
            sendJson(exchange, 400, Map.of("error", e.getMessage()));
        } catch (InventoryService.DuplicateMasterException e) {
            sendJson(exchange, 409, Map.of("error", e.getMessage()));
        } catch (NoSuchElementException e) {
            sendJson(exchange, 404, Map.of("error", e.getMessage()));
        } catch (Exception e) {
            System.err.println("予期しないエラー: " + e.getMessage());
            sendJson(exchange, 500, Map.of("error", "サーバー内部エラーが発生しました"));
        } finally {
            exchange.close();
        }
    }

    private void handleGetInventory(HttpExchange exchange) throws IOException {
        List<InventoryItem> items = service.getAllItems();
        long total = service.calculateTotalAssetValue(items);

        List<Map<String, Object>> itemList = new ArrayList<>();
        for (InventoryItem item : items) {
            itemList.add(toItemMap(item));
        }

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("items", itemList);
        response.put("totalAssetValue", total);
        sendJson(exchange, 200, response);
    }

    private void handleCreateInventory(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String date = asString(body.get("date"));
        String name = asString(body.get("name"));
        String category = asString(body.get("category"));
        int quantity = asInt(body.get("quantity"), "数量");
        String unit = asString(body.get("unit"));
        long price = asLong(body.get("price"), "単価");

        InventoryItem created = service.createItem(date, name, category, quantity, unit, price);
        sendJson(exchange, 201, toItemMap(created));
    }

    private void handleInventoryById(HttpExchange exchange, String method, String path) throws IOException {
        String remainder = path.substring("/api/inventory/".length());
        String[] parts = remainder.split("/");

        if (parts.length == 1 && "DELETE".equalsIgnoreCase(method)) {
            long id = parseId(parts[0]);
            service.deleteItem(id);
            addCorsHeaders(exchange.getResponseHeaders());
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (parts.length == 2 && "quantity".equals(parts[1])
                && ("PATCH".equalsIgnoreCase(method) || "POST".equalsIgnoreCase(method))) {
            long id = parseId(parts[0]);
            Map<String, Object> body = readJsonBody(exchange);
            int delta = asInt(body.get("delta"), "増減値");
            InventoryItem updated = service.adjustQuantity(id, delta);
            sendJson(exchange, 200, toItemMap(updated));
            return;
        }

        sendJson(exchange, 404, Map.of("error", "エンドポイントが見つかりません: " + path));
    }

    private void handleGetMasters(HttpExchange exchange) throws IOException {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("categories", service.getCategories());
        response.put("units", service.getUnits());
        sendJson(exchange, 200, response);
    }

    private void handleAddCategory(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String name = asString(body.get("name"));
        service.addCategory(name);
        sendJson(exchange, 201, Map.of("categories", service.getCategories()));
    }

    private void handleAddUnit(HttpExchange exchange) throws IOException {
        Map<String, Object> body = readJsonBody(exchange);
        String name = asString(body.get("name"));
        service.addUnit(name);
        sendJson(exchange, 201, Map.of("units", service.getUnits()));
    }

    private void serveIndexHtml(HttpExchange exchange) throws IOException {
        Path indexFile = staticDir.resolve("index.html");
        byte[] content;
        if (Files.exists(indexFile)) {
            content = Files.readAllBytes(indexFile);
        } else {
            try (InputStream is = getClass().getResourceAsStream("/static/index.html")) {
                if (is == null) {
                    sendJson(exchange, 404, Map.of("error", "index.html が見つかりません"));
                    return;
                }
                content = is.readAllBytes();
            }
        }
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, content.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(content);
        }
    }

    private Map<String, Object> toItemMap(InventoryItem item) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", item.id());
        m.put("date", item.date());
        m.put("name", item.name());
        m.put("category", item.category());
        m.put("quantity", item.quantity());
        m.put("unit", item.unit());
        m.put("price", item.price());
        m.put("subtotal", item.subtotal());
        return m;
    }

    private Map<String, Object> readJsonBody(HttpExchange exchange) throws IOException {
        try (InputStream is = exchange.getRequestBody()) {
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return JsonUtil.parseObject(raw);
        }
    }

    private void sendJson(HttpExchange exchange, int statusCode, Object payload) throws IOException {
        byte[] bytes = JsonUtil.stringify(payload).getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        addCorsHeaders(headers);
        headers.set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private void addCorsHeaders(Headers headers) {
        headers.set("Access-Control-Allow-Origin", "*");
        headers.set("Access-Control-Allow-Methods", "GET, POST, PATCH, DELETE, OPTIONS");
        headers.set("Access-Control-Allow-Headers", "Content-Type");
    }

    private long parseId(String raw) {
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("不正なIDです: " + raw);
        }
    }

    private String asString(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private int asInt(Object value, String fieldName) {
        if (value instanceof Number n) {
            return n.intValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        throw new IllegalArgumentException(fieldName + "は整数で入力してください");
    }

    private long asLong(Object value, String fieldName) {
        if (value instanceof Number n) {
            return n.longValue();
        }
        if (value instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        throw new IllegalArgumentException(fieldName + "は数値で入力してください");
    }
}
