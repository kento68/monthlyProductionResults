package service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;

import model.MonthlyReport;
import model.ProductionRecord;
import util.MonthlyInput;

/** ExcelのSUMPRODUCT/SUMIFSをJavaへ移植する。DAOの取得失敗はこのクラスへ空リストで渡さない。 */
public class MonthlyReportService {
    private static final Set<String> EXCLUDED = Set.of("1010", "1043", "1047");

    /** 全条件はAND、品番・工程は正規化後の完全一致。日別推移は原本同様に対象月全日を保持する。 */
    public MonthlyReport summarize(List<ProductionRecord> records, YearMonth month, int first, int last,
            String part, String process, String kind, String defect) {
        return summarize(records, month, first, last, part, process, kind, defect, "", "");
    }

    /** 作業者・取得元付き機械コードもAND完全一致。グラフ・詳細・CSVを同じ対象に揃える。 */
    public MonthlyReport summarize(List<ProductionRecord> records, YearMonth month, int first, int last,
            String part, String process, String kind, String defect, String worker, String machine) {
        MonthlyReport result = new MonthlyReport();
        for (int day = 1; day <= month.lengthOfMonth(); day++)
            result.days.put(day, new MonthlyReport.Totals(Integer.toString(day)));
        for (ProductionRecord row : records) {
            if (!row.kind.equals(kind) || !YearMonth.from(row.date).equals(month)
                    || (!part.isEmpty() && !MonthlyInput.key(row.part).equals(part))
                    || (!process.isEmpty() && !MonthlyInput.key(row.process).equals(process))
                    || (!worker.isEmpty() && !MonthlyInput.key(row.worker).equals(worker))
                    || (!machine.isEmpty() && !MonthlyInput.key(row.source + " / " + row.machine).equals(machine)))
                continue;
            result.days.get(row.date.getDayOfMonth()).add(row);
            if (row.date.getDayOfMonth() < first || row.date.getDayOfMonth() > last)
                continue;
            result.rows.add(row);
            result.total.add(row);
            result.workers.computeIfAbsent(row.worker.isEmpty() ? "未設定" : row.worker, MonthlyReport.Totals::new)
                    .add(row);
            result.parts.computeIfAbsent(row.part.isEmpty() ? "未設定" : row.part, MonthlyReport.Totals::new).add(row);
            if (!row.machine.isEmpty())
                result.machines.computeIfAbsent(row.source + " / " + row.machine, MonthlyReport.Totals::new).add(row);
            // 強制不良は原本の別頁として集計し、通常KPIへ二重加算しない。
            if (row.source.equals("molding") || row.source.equals("moldingG")) {
                result.forcedSchemaMissing |= !row.forcedDefectsAvailable;
            }
            result.missingForcedDefects.addAll(row.missingForcedDefects);
            for (Map.Entry<String, Long> entry : row.forcedDefects.entrySet()) {
                MonthlyReport.Totals bucket = result.forcedDefects.computeIfAbsent(entry.getKey(),
                        MonthlyReport.Totals::new);
                bucket.bad = Math.addExact(bucket.bad, entry.getValue());
                if (entry.getValue() > 0 && row.unitPrice == null)
                    bucket.priceMissing = true;
                else if (row.unitPrice != null)
                    bucket.loss = bucket.loss.add(row.unitPrice.multiply(BigDecimal.valueOf(entry.getValue())));
                if (entry.getKey().equals(defect)) {
                    MonthlyReport.Totals selected = result.defectParts.computeIfAbsent(row.part,
                            MonthlyReport.Totals::new);
                    selected.bad = Math.addExact(selected.bad, entry.getValue());
                    if (entry.getValue() > 0 && row.unitPrice == null)
                        selected.priceMissing = true;
                    else if (row.unitPrice != null)
                        selected.loss = selected.loss.add(row.unitPrice.multiply(BigDecimal.valueOf(entry.getValue())));
                }
            }
            for (Map.Entry<String, Long> entry : row.defects.entrySet()) {
                result.defects.merge(entry.getKey(), entry.getValue(), Math::addExact);
                MonthlyReport.Totals item = result.defectTotals.computeIfAbsent(entry.getKey(),
                        MonthlyReport.Totals::new);
                item.bad = Math.addExact(item.bad, entry.getValue());
                if (row.unitPrice == null)
                    item.priceMissing = true;
                else
                    item.loss = item.loss.add(row.unitPrice.multiply(BigDecimal.valueOf(entry.getValue())));
                result.detailBad = Math.addExact(result.detailBad, entry.getValue());
                if (!EXCLUDED.contains(entry.getKey())) {
                    result.internalBad = Math.addExact(result.internalBad, entry.getValue());
                    if (row.unitPrice == null)
                        result.internalPriceMissing = true;
                    else
                        result.internalLoss = result.internalLoss
                                .add(row.unitPrice.multiply(BigDecimal.valueOf(entry.getValue())));
                }
                if (entry.getKey().equals(defect)) {
                    MonthlyReport.Totals bucket = result.defectParts.computeIfAbsent(row.part,
                            MonthlyReport.Totals::new);
                    bucket.bad = Math.addExact(bucket.bad, entry.getValue());
                    if (row.unitPrice == null)
                        bucket.priceMissing = true;
                    else {
                        bucket.loss = bucket.loss.add(row.unitPrice.multiply(BigDecimal.valueOf(entry.getValue())));
                        bucket.prices.add(row.unitPrice);
                    }
                }
            }
        }
        if (result.total.bad != result.detailBad)
            result.warnings
                    .add("合計不良数と不良内訳に差があります（合計 " + result.total.bad + "、内訳 " + result.detailBad + "）。元の日報を確認してください。");
        if (result.total.priceMissing)
            result.warnings.add("単価未設定の不良実績があります。AsuPlus CSVを取り込んでください。ロス金額は未算出と表示します。");
        // 未取得を含む強制不良を、完全な数量・順位として公開しない。
        if (defect.startsWith("2") && (result.forcedSchemaMissing || result.missingForcedDefects.contains(defect))) {
            result.defectParts.clear();
            result.warnings.add("選択した強制不良に未入力・未取得があるため、品番順位は未算出です。");
        }
        return result;
    }

    /** 原本の3分類表示切替。総KPIと日報明細は変えず、分析だけを除外後の数量にする。 */
    public MonthlyReport summarize(List<ProductionRecord> records, YearMonth month, int first, int last,
            String part, String process, String kind, String defect, String worker, String machine, boolean exclude) {
        MonthlyReport result = summarize(records, month, first, last, part, process, kind, defect, worker, machine);
        if (!exclude)
            return result;
        result.excludeSpecialDefects = true;
        result.parts.forEach((label, total) -> result.partProduction.put(label, total.produced()));
        // 日別は月全体を表示するため、選択期間外の同条件実績も分析用の除外を行う。
        MonthlyReport full = first == 1 && last == month.lengthOfMonth() ? result
                : summarize(records, month, 1, month.lengthOfMonth(), part, process, kind, defect, worker, machine);
        for (ProductionRecord row : full.rows) {
            long excluded = row.defects.entrySet().stream().filter(e -> EXCLUDED.contains(e.getKey()))
                    .map(Map.Entry::getValue).reduce(0L, Math::addExact);
            // 内訳と合計の不一致があっても負の不良数は作らず、既存警告で確認を促す。
            excluded = Math.min(row.bad, excluded);
            result.days.get(row.date.getDayOfMonth()).bad -= excluded;
            if (row.date.getDayOfMonth() < first || row.date.getDayOfMonth() > last)
                continue;
            result.workers.get(row.worker.isEmpty() ? "未設定" : row.worker).bad -= excluded;
            result.parts.get(row.part.isEmpty() ? "未設定" : row.part).bad -= excluded;
        }
        EXCLUDED.forEach(code -> {
            result.defects.remove(code);
            result.defectTotals.remove(code);
        });
        if (EXCLUDED.contains(defect))
            result.defectParts.clear();
        return result;
    }
}
