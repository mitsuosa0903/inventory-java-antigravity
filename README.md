# 📦 Browser-Based Inventory Management System (Java 21 Edition)

小規模な物流・店舗現場向けの在庫管理 Web アプリケーションです。
**Java 21 標準ライブラリのみ（外部依存ゼロ・ビルドツール不要）** で構成された組み込み HTTP サーバー ＋ REST API ＋ ブラウザ UI により、JDK 21 だけで即座に起動・運用できます。

---

## ✨ 主な機能

- **マスタ管理**: カテゴリ・単位の動的追加（重複登録防止）
- **在庫登録**: 日付・商品名・カテゴリ・数量・単位・単価のバリデーション付き登録
- **在庫数調整**: ワンクリックでの数量増減（マイナス在庫防止ガード付き）
- **自動計算**: 商品ごとの小計（数量 × 単価）および全体の合計資産額をリアルタイム算出
- **データ永続化**: ローカル JSON ファイル（`data/inventory.json`）へアトミック保存・起動時自動復元

---

## 🚀 起動方法

### 前提条件
- **Java 21 (JDK 21)** 以上（Maven / Gradle などのビルドツールは不要）

### 1. アプリの起動
```bash
./run.sh
```
起動後、ブラウザで以下の URL を開きます。
```text
http://localhost:8080
```
ポートを変更したい場合は引数または環境変数で指定できます。
```bash
./run.sh 3000
# または
PORT=3000 ./run.sh
```
停止する場合はターミナルで `Ctrl + C` を押してください。

### 2. テストの実行（単体テスト + E2E テスト）
```bash
./test.sh
```
- **単体テスト** (`InventoryServiceTest`): 在庫登録・小計/合計・数量増減・削除・マスタ管理・バリデーション・永続化・JSON 処理（7 件）
- **E2E テスト** (`InventoryE2ETest`): 実 HTTP サーバー起動 → HTML 配信・全 REST API・エラー応答・再起動後の永続化を検証（5 件）

---

## 🏗 ディレクトリ構成

```text
.
├── .github/workflows/ci.yml                        # GitHub Actions (JDK 21 CI)
├── src/
│   ├── main/
│   │   ├── java/com/inventory/
│   │   │   ├── Main.java                           # エントリポイント（HttpServer + Virtual Threads）
│   │   │   ├── model/InventoryItem.java            # 在庫ドメインモデル（Java Record）
│   │   │   ├── repository/InventoryRepository.java # 永続化・スレッドセーフデータ管理
│   │   │   ├── service/InventoryService.java       # ビジネスロジック・バリデーション
│   │   │   ├── util/JsonUtil.java                  # 軽量 JSON パーサ / シリアライザ
│   │   │   └── web/InventoryHttpHandler.java       # REST API & 静的 HTML 配信
│   │   └── resources/static/index.html             # ブラウザ UI
│   └── test/java/com/inventory/
│       ├── InventoryServiceTest.java               # 単体テスト
│       └── InventoryE2ETest.java                   # HTTP E2E テスト
├── run.sh                                          # ビルド＆起動スクリプト
├── test.sh                                         # テスト実行スクリプト
├── LICENSE                                         # MIT License
└── docs/                                           # 設計ドキュメント
```

> **Note:** `docs/` 配下の設計ドキュメントは移植元である JavaScript 版のものをそのまま残しています（起動方法などは本 README が Java 版の最新です）。

---

## 🔌 REST API 一覧

| Method | Endpoint | 説明 |
|---|---|---|
| `GET` | `/` | 在庫管理画面（HTML）を配信 |
| `GET` | `/api/inventory` | 在庫一覧および合計資産額を取得 |
| `POST` | `/api/inventory` | 新規在庫を登録 |
| `PATCH` | `/api/inventory/{id}/quantity` | 在庫数量を増減（`{"delta": 1}` 等） |
| `DELETE` | `/api/inventory/{id}` | 在庫を削除 |
| `GET` | `/api/masters` | カテゴリ・単位マスタ一覧を取得 |
| `POST` | `/api/masters/categories` | 新規カテゴリを追加 |
| `POST` | `/api/masters/units` | 新規単位を追加 |

---

## 📄 License

[MIT License](LICENSE)
