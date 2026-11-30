# 🏗 システム構成・アーキテクチャ (System Architecture)

本システムは、エンドユーザーが導入時の初期設定（サーバー構築等）を一切行わずに利用できるよう、**「フロントエンド内で完結するデータベースシステム」**として設計されています。

## 1. 全体図
- **UI（ビュー）**: HTML5 / CSS3 / Vanilla JavaScript (`index.html`)
- **データベース（モデル）**: SQLite (`sql.js` WebAssembly版)
- **データの流れ**:
  1. ユーザーがUIから情報を入力。
  2. JavaScriptが入力値を受け取り、安全性チェック（バリデーション）を実施。
  3. 安全なデータをSQLクエリ（INSERT/UPDATE/DELETE）として生成。
  4. `sql.js` エンジンがブラウザのメモリ上でDBを操作。
  5. 最新のDB状態を `SELECT` で取得し、UI（テーブル）を再構成してレンダリング。

## 2. 処理フロー (Sequence Diagram)

```mermaid
sequenceDiagram
    actor User as ユーザー
    participant UI as UI (HTML / CSS)
    participant JS as JavaScript
    participant DB as SQLite (sql.js)

    User->>UI: 1. 情報を入力
    UI->>JS: イベントをトリガー
    JS->>JS: 2. 入力値の安全性チェック
    JS->>DB: 3, 4. SQL実行 (INSERT / UPDATE / DELETE)
    JS->>DB: 5. 最新データの取得 (SELECT)
    DB-->>JS: 結果セットを返却
    JS->>UI: 5. テーブルを再構築してレンダリング
    UI-->>User: 最新の画面を表示
```

## 3. コンポーネント構成 (Component Diagram)

```mermaid
flowchart TD
    subgraph Browser[Webブラウザ (クライアントサイド完結)]
        UI[index.html\n(UI / View)]
        Logic[script.js\n(ビジネスロジック)]
        WASM[sql-wasm.js\n(WebAssembly/SQLiteエンジン)]
        MemDB[(In-Memory\nデータベース)]
        
        UI <-->|DOMイベント / 表示更新| Logic
        Logic <-->|SQLクエリの送信 / 結果の受取| WASM
        WASM <-->|テーブルの読み書き| MemDB
    end

    style Browser fill:#f9f9f9,stroke:#333,stroke-width:2px
    style MemDB fill:#f4a261,stroke:#e76f51
    style UI fill:#a8dadc,stroke:#457b9d
    style Logic fill:#ffd166,stroke:#e9c46a
    style WASM fill:#e07a5f,stroke:#3d405b
```
