# 🗄 データベース設計 (Database Design)

システム内部では以下の3つのテーブルを構築し、リレーショナルデータとして管理しています。

## 1. データモデル (Class Diagram)

```mermaid
classDiagram
    class categories {
        +TEXT name [PK, UNIQUE]
    }
    class units {
        +TEXT name [PK, UNIQUE]
    }
    class inventory {
        +INTEGER id [PK]
        +TEXT date
        +TEXT name
        +TEXT cat [FK]
        +INTEGER qty
        +TEXT unit [FK]
        +INTEGER price
    }
    
    categories "1" <-- "0..*" inventory : 紐づくカテゴリ
    units "1" <-- "0..*" inventory : 紐づく単位
```

## 2. テーブル定義

### `categories` テーブル (カテゴリマスタ)
- `name` (TEXT, UNIQUE / Primary Key): カテゴリ名（食品、備品など）。重複登録を防止。

### `units` テーブル (単位マスタ)
- `name` (TEXT, UNIQUE / Primary Key): 単位名（個、台、ケースなど）。重複登録を防止。

### `inventory` テーブル (在庫メインデータ)
- `id` (INTEGER PRIMARY KEY): 一意の識別子（自動採番）。
- `date` (TEXT): 登録・更新日。
- `name` (TEXT): 商品名。
- `cat` (TEXT): 紐づくカテゴリ。
- `qty` (INTEGER): 在庫数量。マイナスにならないよう制御。
- `unit` (TEXT): 紐づく単位。
- `price` (INTEGER): 1単位あたりの単価。

## 3. 重要実装ポイント
- **プリペアドステートメントの採用**: 文字列結合によるSQLインジェクションを防ぐため、常にプレースホルダーを用いた防衛的なコードを実装しています。
- **データ不整合の防止**: UIからのデータ送信前に、空欄や不正な数値（NaN）がないか事前検知を実施。
- **SQLレベルでのマイナス在庫防御**: 数量減算時に `UPDATE inventory SET qty = MAX(0, qty + -1)` のように `MAX` 関数を使用することで、システムエラーやミスクリックによる「在庫がマイナスに突入する不具合」を物理的に遮断しています。
