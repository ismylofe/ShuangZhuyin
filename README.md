# 雙注音 — Android 注音輸入法

雙頁注音(可切換大千排列)的 Android 注音輸入法,可輸出繁體或簡體。
純 Java、無第三方函式庫、**完全不連網**(沒有網路權限),APK 約 1.8 MB(詞庫佔大部分)。

**下載:到 [Releases](../../releases) 下載最新的 `ShuangZhuyin-vX.X.apk`**(Android 7.0 以上)。

| 注音第一頁 | 打 ㄆ 後自動切到韻母/聲調頁 | 英文 | 中文符號 | 表情 |
|---|---|---|---|---|
| ![](docs/0_zhuyin_page1.png) | ![](docs/1_zhuyin.png) | ![](docs/2_english.png) | ![](docs/3_zh_symbols.png) | ![](docs/4_emoji.png) |

摺疊機展開畫面(雙頁版第一頁):![](docs/5_fold_unfolded.png)

鍵盤放大 130%:![](docs/6_size_130.png)  我的詞庫:![](docs/7_my_words.png)

(以上為在 JVM 上用 Robolectric 實際渲染的畫面)

## 版本紀錄

- **v2.9**:修正部分手機語音輸入出現簡體字:語音結果若是簡體,自動轉成台灣繁體(設定為简体時則輸出简体)。
- **v2.8(開源版)**:中文符號預設改為**半形**(, . ? ! : ;),符號頁新增「半形/全形」切換鍵,設定頁也可選;
  頂端快速標點跟著切換。改為 GitHub 開源、免費,移除 Google Play 付費/試用相關程式碼。
- **v2.7**:🎤 改在鍵盤內直接辨識語音(邊說邊出字,說完自動送出),修正長句語音在 Facebook 等 App 打不進去;
  需要麥克風權限,拒絕時改用系統語音畫面。最低支援 Android 7.0。
- **v2.3**:展開全部候選字改為分頁(只佔鍵盤高度,下方「上一頁/下一頁/返回」,也可上下滑動換頁),
  修正展開後蓋滿整個螢幕;只打 ㄋㄧ 時,ㄋㄧ 的字全部排完才出現 年、念 等較長的音。
- **v2.2**:修正語音辨識完文字沒打進對話框(很多手機回到 App 時不會重新啟動輸入法,改為辨識完立刻打字並重試幾秒);
  修正 Android 16 規格下按「返回」會直接關掉鍵盤:現在會先收起展開的候選字、表情頁或 🌐 選單。
- **v2.1**:語音輸入不用再切換輸入法:按 🎤 開啟手機的語音辨識(Google),說完文字自動打進原本的欄位,
  鍵盤維持雙注音。不需要麥克風或網路權限。長按 🎤 仍可切換到系統的語音輸入法。
- **v2.0(準備上架 Google Play)**:
  - targetSdk 36(Google Play 2026 年規定),設定頁和鍵盤處理全螢幕到邊(edge-to-edge)。
  - 隱私:除錯紀錄不再記錄打了哪個字母或注音、預設關閉;關閉 Android 雲端自動備份。
  - 新增 `build_aab.sh`(產生 Google Play 用的 AAB)和 `store/`(商店圖片、說明文字、隱私權政策、上架步驟)。
- **v1.8**:候選列上方只留「繁/简」按鈕(設定可關閉);設定改為長按 🌐 開啟小選單:「切換輸入法」「注音鍵盤設定」。
  (系統「選擇輸入法」視窗裡的 ⚙ 是三星鍵盤專屬,第三方輸入法無法加入。)
- **v1.7**:候選列左邊新增「繁/简」按鈕(v1.7 另有 ⚙,v1.8 移到長按 🌐);按「繁/简」會出現「繁體中文 / 简体中文」讓使用者確認。
  第一次使用時(還沒選過)鍵盤上方和設定 App 都會先請使用者選擇輸出繁體或简体。
  ![](docs/8_script_chooser.png) ![](docs/9_bar_tools.png)
- **v1.6**:
  - 自訂大小:設定頁可調「鍵盤高度」(70–150%)和「按鍵與候選字大小」(80–150%),有即時預覽。
  - 打字學習:一個字接一個字分開選,同樣的組合出現第二次會記成新詞(例如 老 → 錢 兩次,之後 ㄌㄠˇㄑㄧㄢˊ 第一個就是「老錢」)。
  - 長按候選字可以忘記它的學習紀錄。
  - 新增「我的詞庫」:自己加詞(聲調可省略)、查看與刪除學過的字詞、用剪貼簿備份與還原。
- **v1.5**:空白鍵在組字中代表「一聲」(ㄒㄧ + 空白 = ㄒㄧˉ → 吸、西、希…;再打 ㄍㄨㄢˇ 就是「吸管」),
  每個音都有聲調後,空白鍵才是選第一個候選字。
  沒打聲調時不再把完整的音當成更長的音的開頭(ㄒㄧ 不會跳成「行」)。
  學新詞:同一段注音裡分次選字(例如 阿 + 凱),會記成新詞「阿凱」,下次直接出現;設定頁「清除學習記錄」一併清除。
- **v1.4**:修正「只能打第一個注音」的真正原因:按住刪除鍵時若鍵盤換頁,連續刪除的計時器不會停止,
  之後每打一個字都會被自動刪掉。(由使用者手機的除錯紀錄找出,已加入重現測試。)
- **v1.3**:預設改回雙頁注音(聲母頁 → 自動切到韻母/聲調頁);設定可切換「大千排列」;
  新增「輸出文字:繁體 / 简体」(OpenCC 對照表,詞組優先轉換)。
  注意:雙頁版面與 Apple 美國專利 US 8,564,541 相同,僅規劃在台灣上架。
- **v1.2**:修正「只能打第一個注音」:App 不回報組字範圍、重新連線輸入法、或送來過時的游標更新時,
  不再誤判成游標移走而清空組字;刪除鍵改用輸入連線刪字;新增「除錯紀錄」(設定頁可複製)。
- **v1.1**:改為單頁大千排列(避開 Apple 專利 US 8,564,541 的「聲母/韻母雙頁切換鍵盤」);
  修正在 Gemini 等 App 裡打字會被清掉的問題(App 重新連線輸入法時,不再刪除組字中的注音,改為接續組字)。
- v1.0:初版(雙頁注音)。

## 安裝與啟用

1. 從 [Releases](../../releases) 下載 APK,在手機上打開安裝(需允許「安裝不明來源應用程式」)。
2. 打開「雙注音」App → ①「在系統設定中啟用」→ 打開「雙注音」開關。
3. ②「切換目前輸入法」→ 選「雙注音」。可在 App 內的測試欄位試打。

## 功能

- **雙頁注音(預設)**:第一頁聲母 + ㄧㄨㄩ;打完聲母/介音自動跳到第二頁(韻母 + ˊˇˋ˙),打聲調後跳回第一頁,⇧ 可手動切換。
- **大千排列(設定可選)**:37 個注音與聲調全部在同一頁,與電腦注音鍵盤相同位置。
- **繁體 / 簡體輸出**:設定可選;候選字直接顯示成選定的字體,例如 ㄊㄞˊㄨㄢ → 台湾。
- **自動分音節**:連續輸入多個音節,不用每個字都選。
- **免聲調、簡拼**:`ㄋㄧㄏㄠ` → 你好;`ㄋㄏ` → 女孩/年後/你會…;只打 `ㄆ` 就出現 品 片 平…
- **整句選字**:`ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧˋㄏㄣˇㄏㄠˇ` → 今天天氣很好。也可只選前段,剩下的繼續選。
- **候選列**:空白鍵選第一個;右側 ∨ 展開全部候選字。
- **聯想詞**:選完「我」→ 們 的 國 覺得…
- **學習**:常選的字詞自動往前排(可在設定清除)。
- **英文 QWERTY**:自動大寫、雙擊 ⇧ 大寫鎖定、連按兩下空白輸入「. 」。
- **123 / #+=** 數字與符號頁:中文符號預設半形,按「半形/全形」鍵切換(會記住);**表情符號**頁(8 類)。
- 🌐 切換中/英(長按:切換其他輸入法);🎤 在鍵盤內語音輸入(使用手機的語音辨識服務)。
- Enter 鍵依欄位顯示 搜尋🔍 / 前往 / 傳送 / 下一項 / 完成 / ↵;組字中變藍色「確認」= 直接送出注音符號。
- 密碼/Email/網址欄位自動用英文;數字欄位自動開數字頁。
- 深色(預設跟隨系統)/淺色主題、震動、按鍵音。

## 架構

```
app/src/main/java/tw/zhuyin/keyboard/
├── ZhuyinIME.java        InputMethodService:狀態機(中/英、頁面、Shift)、按鍵處理、組字與上字
├── Composer.java         注音組字器:聲母/介音/韻母/聲調分類、自動切音節、退格
├── Dictionary.java       詞庫:載入、免聲調/前綴展開、Viterbi 整句選字、聯想、使用者學習
├── Candidate.java        候選項(字詞 / 聯想 / 快速標點)
├── KeyboardView.java     自繪鍵盤(Canvas)、多指觸控、刪除鍵連發、長按
├── Key.java / KeyboardLayout.java / Layouts.java   按鍵模型與 6 種版面
├── Icons.java            向量圖示(⇧ ⌫ 🙂 🌐 🎤 ↵ 🔍),不需圖片資源
├── CandidateBar.java     上方候選列 + 展開按鈕
├── CandidatePanel.java   展開後的全部候選字(流式排版)
├── EmojiPanel.java       表情符號面板
├── ChineseConverter.java 繁→簡轉換(OpenCC 資料,詞組最長匹配)
├── DebugLog.java        除錯紀錄(設定頁可複製)
├── Theme.java / Prefs.java
└── SettingsActivity.java 啟動畫面:啟用步驟、測試欄、設定
tools/build_dict.py       把 McBopomofo 原始資料轉成 assets/dict.txt、assoc.txt
tools/build_ts.py         把 OpenCC 資料轉成 assets/ts.txt
tools/build_st.py         把 OpenCC 資料轉成 assets/st.txt(語音結果簡→繁)
```

**輸入流程**:按鍵 → `KeyboardView` → `ZhuyinIME.onKey` → `Composer.add`(切音節)→
`Dictionary.candidates`(每個音節展開成可能的讀音 → 查表 → 依頻率 + 學習加分排序;
多音節時用 Viterbi 算最佳整句放第一個)→ `CandidateBar` 顯示 → 選字 `commitText`,
剩餘音節繼續組字。

**詞庫格式**(`assets/dict.txt`,約 10.6 萬個讀音、17 萬筆字詞):
`無聲調讀音<TAB>詞<TAB>聲調<TAB>頻率<TAB>詞<TAB>…`,例如
`ㄋㄧ ㄏㄠ	你好	33	121	妳好	33	15`。以無聲調讀音為鍵,所以免聲調輸入只需一次查表,
有打聲調時再過濾。

## 自行編譯

方法一(不需 Android Studio,Ubuntu):
```bash
sudo apt install openjdk-21-jdk-headless aapt dalvik-exchange zipalign apksigner
```
```bash
./build.sh      # 產生 dist/ZhuyinKeyboard.apk
```
```bash
./test.sh       # 注音切音節與選字邏輯測試
```
`tests-robolectric/`:在 JVM 上模擬真實 EditText 打字(正常、App 不回報組字、每鍵重連、觸控)與畫面渲染的測試
(需 Gradle + Robolectric,路徑寫死在 build.gradle,使用前請修改)。

方法二:用 Android Studio 開啟本資料夾,或用 Gradle(需 Android SDK 36):
```bash
gradle :app:assembleRelease
```
要簽章就設定環境變數 `KS_PASS`(必要時加 `KEYSTORE`、`KS_ALIAS`),沒設定則產生未簽章的 APK。

**簽章**:`build.sh` 第一次執行會在 `keystore/` 自動產生自己的金鑰。之後的更新要用同一把金鑰簽,
手機才能覆蓋安裝。金鑰不在這個 repo 裡,請自行保管。

更新詞庫:
```bash
python3 tools/build_dict.py <McBopomofo>/Source/Data app/src/main/assets
```

## 授權

程式碼以 [MIT License](LICENSE) 釋出。

詞庫資料來自 [McBopomofo 小麥注音](https://github.com/openvanilla/McBopomofo)(MIT License),
授權條款見 `app/src/main/assets/McBopomofo-LICENSE.txt`。
簡繁轉換資料來自 [OpenCC](https://github.com/BYVoid/OpenCC)(Apache License 2.0),見 `app/src/main/assets/OpenCC-LICENSE.txt`。
