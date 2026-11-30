package com.inventory;

import com.inventory.repository.InventoryRepository;
import com.inventory.service.InventoryService;
import com.inventory.web.InventoryHttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.concurrent.Executors;

/**
 * Java製ブラウザベース在庫管理システムのエントリポイント。
 */
public class Main {

    public static void main(String[] args) throws IOException {
        int port = resolvePort(args);
        Path dataPath = Path.of(System.getProperty("inventory.data.path", "data/inventory.json"));
        Path staticDir = Path.of(System.getProperty("inventory.static.dir", "src/main/resources/static"));

        InventoryRepository repository = new InventoryRepository(dataPath);
        InventoryService service = new InventoryService(repository);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        server.createContext("/", new InventoryHttpHandler(service, staticDir));
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("\nサーバーを停止しています...");
            server.stop(1);
        }));

        server.start();
        System.out.println("====================================================");
        System.out.println("  在庫管理システム (Java 21) を起動しました");
        System.out.println("  URL : http://localhost:" + port);
        System.out.println("  DATA: " + dataPath.toAbsolutePath());
        System.out.println("====================================================");
    }

    private static int resolvePort(String[] args) {
        if (args.length > 0) {
            try {
                return Integer.parseInt(args[0]);
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        String envPort = System.getenv("PORT");
        if (envPort != null && !envPort.isBlank()) {
            try {
                return Integer.parseInt(envPort.trim());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        return 8080;
    }
}
