# halo-series-guide 系列文導覽

Halo 2.x 外掛：用文章的 metadata 定義「系列名稱 + 集數」，自動在文章頭尾產生**系列目錄**與**上一集／下一集**，並提供**閱讀進度**與**系列總覽短代碼**。

## 功能

- **自動系列目錄**：文章開頭顯示「系列文：XXX（第 n / N 集）」與整個系列的清單，可設定預設展開或收合。
- **上一集／下一集**：文章結尾自動產生導覽按鈕，並附「回到系列目錄」連結。
- **閱讀進度**：讀者捲到文章結尾就自動記為「已讀」，目錄中會打勾並顯示「已讀 3 / 5」進度條。資料只存在讀者自己的瀏覽器（localStorage），不需登入、不會上傳。
- **系列總覽短代碼**：在任何頁面（例如 `/sta` 特選專區）寫一行短代碼，就會自動列出整個系列，新文章發佈後會自動出現，不必手動更新頁面。
- **公開 JSON API**：主題或其他程式可以直接取得系列資料。

## 安裝

1. 到 [Releases](https://github.com/Dogbone0714/halo-series-guide/releases) 下載最新的 `halo-series-guide-x.y.z.jar`。
2. Halo 後台 → **外掛** → **安裝** → 上傳 jar 檔，然後啟用。

需求：Halo **2.20.0** 以上。

## 使用方式

### 1. 把文章加入系列

編輯文章 → **設定** → **元數據（Metadata）** 區塊會多出兩個欄位：

| 欄位 | 說明 | 範例 |
| --- | --- | --- |
| 系列名稱 | 同一系列的文章請填完全相同的名稱 | `特殊選才經驗傳承談` |
| 集數 | 數字，決定排序；番外可用小數 | `1`、`2`、`1.5` |

> 集數未填時，會依發佈時間排序。只有「已發佈且公開」的文章會出現在系列中。

底層使用的 annotation key：

- `series-guide.halo.run/series`
- `series-guide.halo.run/order`

### 2. 在頁面列出系列（例如 /sta 特選專區）

在獨立頁面或文章內容中加入短代碼：

```
[series-guide name="特殊選才經驗傳承談"]
```

列出全部系列（依最新更新時間排序）：

```
[series-guide]
```

總覽區塊會顯示每個系列的所有文章、讀者已讀的進度，以及「繼續閱讀：第 n 集」的連結。

### 3. 外掛設定

Halo 後台 → 外掛 → 系列文導覽 → 設定：

- 在文章開頭顯示系列目錄
- 系列目錄預設收合
- 在文章結尾顯示上一集／下一集
- 啟用閱讀進度
- 系列總覽頁網址（例如 `/sta`，填寫後目錄會出現「查看所有系列」連結）

## 公開 API

```
GET /apis/api.series-guide.halo.run/v1alpha1/series
GET /apis/api.series-guide.halo.run/v1alpha1/series/{系列名稱}
```

回傳範例：

```json
{
  "name": "樹莓派",
  "total": 5,
  "latestTime": "2026-11-01T08:00:00Z",
  "items": [
    { "name": "post-xxx", "title": "樹莓派 part 1", "permalink": "/archives/pi-1", "order": 1.0, "episode": 1, "publishTime": "..." }
  ]
}
```

## 自訂樣式

所有元素都有 `sg-` 開頭的 class，可以在主題的自訂 CSS 中覆寫，例如改主色：

```css
.sg-box { --sg-accent: #e11d48; }
```

## 開發

```bash
./gradlew build
```

產出的外掛在 `build/libs/`。

推送到 `main` 時，GitHub Actions 會自動建置並發佈 Release（版本號為 `1.0.<build 編號>`），jar 檔會附在 Release 中。

## 授權

[GPL-3.0](LICENSE)
