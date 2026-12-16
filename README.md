# halo-series-guide 系列文導覽

Halo 2.x 外掛：用文章的 metadata 定義「系列名稱 + 集數」，自動在文章頭尾產生**系列目錄**與**上一集／下一集**，並提供**閱讀進度**與**系列總覽短代碼**。

## 功能

- **自動系列目錄**：文章開頭顯示「系列文：XXX（第 n / N 集）」與整個系列的清單，可設定預設展開或收合。
- **上一集／下一集**：文章結尾自動產生導覽按鈕，並附「回到系列目錄」連結。
- **閱讀進度**：讀者捲到文章結尾就自動記為「已讀」，目錄中會打勾並顯示「已讀 3 / 5」進度條。資料只存在讀者自己的瀏覽器（localStorage），不需登入、不會上傳。
- **系列總覽短代碼**：在任何頁面（例如 `/sta` 特選專區）寫一行短代碼，就會自動列出整個系列，新文章發佈後會自動出現，不必手動更新頁面。
- **公開 JSON API**：主題或其他程式可以直接取得系列資料。
- **MCP 工具**：搭配 Halo 官方 [MCP Server 外掛](https://github.com/halo-dev/plugin-mcp-server)，可以讓 Claude 等 AI 直接查詢系列、把文章加入系列或調整集數。

## 安裝

1. 到 [Releases](https://github.com/Dogbone0714/halo-series-guide/releases) 下載最新的 `halo-series-guide-x.y.z.jar`。
2. Halo 後台 → **外掛** → **安裝** → 上傳 jar 檔，然後啟用。

需求：Halo **2.26.0** 以上。（MCP 工具另需 MCP Server 外掛 1.3.0 以上，未安裝也能正常使用其他功能。）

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

## MCP 工具（讓 Claude 呼叫系列文）

安裝並啟用 Halo 的 **MCP Server** 外掛後（Halo 2.27 起新站預設內建），本外掛會自動提供以下工具：

| 對外工具名稱 | 用途 | 類型 |
| --- | --- | --- |
| `series-guide__list_series` | 列出所有系列（可附每集文章、可含草稿） | 唯讀 |
| `series-guide__get_series` | 依名稱取得整個系列的文章清單 | 唯讀 |
| `series-guide__get_post_series` | 查某篇文章屬於哪個系列、第幾集、上一集／下一集 | 唯讀 |
| `series-guide__set_post_series` | 把文章加入系列、調整集數、換系列或移出系列 | 寫入 |

`set_post_series` 的參數：

- `postName`：文章的 `metadata.name`（可先用 MCP Server 內建的 `halo_list_posts`／`halo_search_content` 找）
- `series`：系列名稱；傳空字串代表移出系列
- `order`：集數（可用小數，例如 `1.5`）；傳 `null` 清除集數；**不傳**則保留原本集數，若是新加入系列就自動排在最後一集之後

### 設定步驟

1. 更新本外掛到新版，並確認已啟用 **MCP Server** 外掛。
2. Halo 後台 → **工具 → MCP 服務** → 編輯你的存取金鑰，在「系列文導覽 → 系列文」分類中勾選上面的工具並儲存。
   > 新外掛提供的工具**不會**自動加入既有金鑰，一定要手動勾選。只想讓 AI 讀取的話，不要勾 `set_post_series`。
3. 在 Claude 中使用：
   - **claude.ai／Claude 桌面版**：如果已經把 Halo 加成連接器，不用改任何設定，重新整理後就會看到新工具。
   - **Claude Code**：在專案的 `.mcp.json` 加入（或用 `claude mcp add`）：

     ```json
     {
       "mcpServers": {
         "halo": {
           "type": "http",
           "url": "https://你的網站/mcp",
           "headers": { "Authorization": "Bearer ${HALO_MCP_TOKEN}" }
         }
       }
     }
     ```

     ```bash
     export HALO_MCP_TOKEN='hmcp_xxx'   # 存取金鑰，不要提交到 git
     # 或一行指令新增：
     claude mcp add --transport http halo https://你的網站/mcp --header "Authorization: Bearer $HALO_MCP_TOKEN"
     ```

4. 試著問 Claude：「列出我部落格的所有系列文」、「把《XXX》這篇加到『樹莓派』系列當第 3 集」。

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
