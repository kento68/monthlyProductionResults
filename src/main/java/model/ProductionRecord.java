package model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** 各日報DBの実績を、ExcelのImportSheetと同じ意味の項目へまとめた読取専用モデル。 */
public class ProductionRecord {
    public String source = ""; // 取得元アプリ。DB間で同じIDがあっても区別する。
    public String id = ""; // 元の日報IDと明細・左右区分。重複排除には業務値でなくこの識別子を使う。
    public String kind = "工程実績"; // 組立完成品と構成部品は混ぜて合計しない。
    public String order = "", part = "", productName = "", process = "", worker = "", shift = "", machine = "",
            remarks = "";
    public LocalDate date; // KPI・日別推移は作業実績日を使用する。
    public LocalDate productionDate; // 可動率だけは備考内の製造日を優先する原本マクロ仕様。
    public long good, bad;
    public BigDecimal workHours, machineHours, unitPrice; // 未設定はnull。未設定単価を0円にしない。
    public final Map<String, Long> defects = new LinkedHashMap<>(); // 不良分類コードと件数。

    // 強制不良は通常不良と別管理。未入力を0に置換すると入力漏れが見えなくなる。
    public final Map<String, Long> forcedDefects = new LinkedHashMap<>();
    public final java.util.Set<String> missingForcedDefects = new java.util.HashSet<>();
    public boolean forcedDefectsAvailable;

    /** 同じ不良コードが複数欄にある場合も、原本の9欄合計と同様に加算する。 */
    public void addDefect(String code, long quantity) {
        // 日報DBの「1001:不良名称」形式も、原本CSVと同じ4桁コードへ揃える。
        code = util.MonthlyInput.key(code);
        if (code.matches("[0-9]{4}([: ].*)?"))
            code = code.substring(0, 4);
        if (quantity != 0)
            defects.merge(code.isEmpty() ? "未分類" : code, quantity, Math::addExact);
    }
}
