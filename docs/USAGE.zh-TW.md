# 使用說明

(本檔只用 ASCII 標點, 因為 repo 的 TextPunctuationTest 會擋全形標點.)

## 這是什麼

一個能跑, 能驗證的參考 repo, 給 "要把各廠 (fab) 複製版合併回單一核心系統" 的 coding agent 照抄.
規格是 `docs/spec.md`. repo 裡有三塊:

1. **舊碼 (legacy)**: `src/test/kotlin/com/example/fab/legacy/`.
   A, B, C 三個廠各一份刻意寫亂的 planning 模組, 涵蓋常見壞味道:
   ThreadLocal 存 site, 字串拼接 SQL, SQL 裡寫 SYSDATE, JOIN 造成重複列, 查完再在記憶體過濾,
   `when (site)` 決定排序, 只有某一廠修過的 bug, 三份複製的分配迴圈.
2. **重構後**: `src/main/`. core, capability (共用變體), site-config (各廠設定 YAML).
3. **證明**: `src/test/kotlin/com/example/fab/shadow/`. 在真的 Oracle 上把每個廠的舊查詢和新查詢
   跑在同一份資料上逐筆比對. 每個差異都必須被一個 `MigrationChange` "證明" 才算通過,
   沒有可以塞訂單編號的 allow list.

## 怎麼跑

需要 JDK 21 以上, Docker Desktop 開著 (Oracle 測試用 Quarkus Dev Services 自己開 container).
只用 Maven wrapper, 不需要另外安裝 Maven.

```
./mvnw test           # 不需 Docker 的測試, 約數十秒: compiler, shadow 核心, 架構與文字掃描
./mvnw clean verify   # 全部, 含 *IT 的 Oracle 測試 (第一次會下載 Oracle image, 較久)
```

改過測試檔名之後請用 `clean verify`, 否則舊的編譯結果可能還會被執行.

## 給其他 agent 用: 三步

### 1. 準備

- 把這個 repo 放在那個 agent 讀得到的路徑 (例如 `C:/dev/multisite-refactor-reference`).
- 確認目標專案也是 Maven, 而且 agent 有權限讀它.

### 2. 貼 kickoff prompt

打開 `docs/agent-kickoff-prompt.md`, 把分隔線以下全部貼進新的 agent session, 先填好:

| 佔位符 | 填什麼 |
|---|---|
| `[PATH_TO_REFERENCE_REPO]` | 這個 repo 的路徑 |
| `[PATH_TO_TARGET_REPO]` | 要重構的專案路徑 |
| `[PILOT_MODULE_OR_AUTO]` | 先做的模組名稱, 不確定就留空讓 agent 提案 |

這份 prompt 分三階段, agent 會在第二階段 **停下來等你核准**, 期間不會改任何檔案.

### 3. 審核第二階段報告

agent 會交一份報告, 你逐項檢查:

| 報告段落 | 你要看什麼 |
|---|---|
| 1. Repo Baseline & UNKNOWNs | 每個 UNKNOWN (尤其欄位是 DATE 或 TIMESTAMP, 各廠 DB 時區) 由誰回答. 沒回答完不要放行時間相關的 filter. |
| 2. 差異分類表 | 每一列是否真的分對類. 最常見的錯: 把 "某廠修好的 bug" 當成客製化, 或把只有一廠的需求寫成以廠命名的變體. |
| 3. TimeSource | 預設用 DB 的 SYSDATE. 改用 Clock + ZoneId 要有理由. |
| 4. OPTIONAL O1 到 O11 | 只核准真的需要的. O8 (shadow 比對) 在合併各廠複製版時應該要採用. |
| 5. 分批計畫 | Batch 0 只建引擎和防護測試, 不碰舊流程; Batch 1 只做一個模組加一到兩個差異小的廠. |

核准方式: 直接回覆, 例如 "核准 Batch 0; O8 Adopt, 其餘 Skip; UNKNOWN 1 的答案是 due_date 為 DATE".
之後 agent 每做完一批就停下來回報測試結果, 你再決定下一批.

## 怎麼看 agent 有沒有做對

agent 交回每一批時, 這些應該都成立 (對應的參考測試在括號內):

- `./mvnw verify` 全綠, 並附上每個 test run 的通過/失敗數.
- core 和 capability 裡沒有任何廠的代號字串 (ArchitectureTest.noSiteLiterals).
- core 沒有 import capability (ArchitectureTest.coreDoesNotDependOnCapability).
- core 和 capability 沒有讀時鐘 (ArchitectureTest.noAmbientClock).
- 每個 filter 都有在真 Oracle 上的通過列與被擋列 (OrderFilterContractIT).
- 每個宣告的廠都跑過組好的 SQL 和整個流程 (ProfileMatrixIT).
- shadow 報告每個廠都乾淨: 沒有 unexplained, 沒有 idle (PlanningShadowIT 的對應版本).

**紅旗**: 看到下面任何一項, 退回去.

- shadow 測試裡出現訂單編號清單, 或新增了 `MigrationChange` 種類.
- 為了讓 shadow 通過去改舊碼.
- filter SQL 裡出現引號字面值, SYSDATE, 或 JOIN.
- 變體名稱是廠的代號 (例如 `f15-filter`), 而不是能力 (例如 `due-within-days`).
- 在查詢之後用 `.filter {}` 篩訂單.

## 在這個 repo 裡做常見變更

詳細步驟在 `AGENTS.md` 的 "Recipes". 摘要:

| 要做的事 | 改哪裡 | 沒做完時哪個測試會失敗 |
|---|---|---|
| 新增一個廠 | `site-profiles.yaml` 的 `sites` 下加一段, 測試資料 `db/fixture.sql` 加列 | ProfileMatrixIT |
| 改某廠的參數 | 只改 YAML | 啟動檢查, ProfileCompilerTest |
| 新增 filter | 抄 `capability/filter/` 最接近的檔案, 加一個 FilterCase | OrderFilterContractIT |
| 新增 policy 實作 | 抄 `capability/policy/` 的 factory | PolicyContractIT |
| 新增變動點 | 只有參數表達不了時才做; 介面 + companion PolicyPoint + core 預設 + YAML default | 啟動檢查, PolicyContractIT |
| 新增模組查詢 | 抄 `PlanningOrderQuery` 與 `PlanningFlow`, 加一個 ModuleCase | ProfileMatrixIT |

## 規格與實作的對照

| spec | 實作位置 | 備註 |
|---|---|---|
| CORE 1 模組分層 | `core/`, `capability/`, `resources/site-config/` | 單一 Maven module, 邊界由 ArchitectureTest 擋 |
| CORE 2 SiteContext | `core/Contracts.kt`, 建立點在 `entry/Entry.kt` | 明確參數往下傳, 不用 ThreadLocal |
| CORE 3 Variant, NoParams | `core/Contracts.kt` | 參數用 Bean Validation |
| CORE 4 QueryContext, TimeSource | `core/Contracts.kt`, `entry/Entry.kt` (DbTimeSource) | 每個工作單位讀一次 DB 的 SYSDATE (ADR 0006) |
| CORE 5 OrderFilter | `core/Contracts.kt`, `capability/filter/` | 四個範例: list bind, 時間 (DATE CAST), 純量, EXISTS |
| CORE 6 組 SQL | `core/profile/`, `core/Resolver.kt` | 啟動時組好; `Resolver.select` 是唯一入口 (ADR 0002) |
| CORE 7 Policy | `core/Contracts.kt`, `core/planning/SequenceRule.kt`, `capability/policy/` | 型別化的 PolicyPoint (ADR 0003) |
| CORE 8 Site profile | `resources/site-config/site-profiles.yaml`, `core/profile/Profile.kt` | 嚴格 Jackson YAML (ADR 0001) |
| CORE 9 Resolver 與啟動驗證 | `core/Resolver.kt`, `core/profile/ProfileCompiler.kt` | 所有錯誤一次列出, 並標明來自哪一層 |
| O8 Shadow | `src/test/.../shadow/` | 用證明, 不用 allow list (ADR 0005) |

與 spec 介面草圖刻意不同的地方都寫在 ADR, 以及 `docs/design/rationale.md` 和
`docs/design/implementation-notes.md`. agent 應該照這個 repo 做, 不要改回 spec 的草圖.

## 已知限制

- 真實部署的業務時區是 UNKNOWN: TimeSource 讀的是 DB 伺服器的 SYSDATE, 每個廠的 DB 時區要各自確認.
- 這裡的舊碼放在 `src/test`, 是凍結的比對基準. 真實專案裡舊碼還是 main code,
  shadow 比對的寫法照搬, 但要另外決定每個廠 "切換到新程式" 的開關放在哪裡 (ADR 0004).
- 沒有採用的 OPTIONAL 項目 (O1 group 層, O2 診斷 API, O4 island, O10 熱重載, O11 拆 Maven module 等)
  與理由寫在 `docs/migration/planning.md`.
