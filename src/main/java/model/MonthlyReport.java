package model;

import java.math.BigDecimal;
import java.util.*;

/** 原本のKPI、不良分析、順位、日別推移をJSPへ渡す。未取得と実績0件を区別する。 */
public class MonthlyReport {
    public final Totals total = new Totals("合計");
    public final Map<String, Totals> workers = new LinkedHashMap<>(), parts = new LinkedHashMap<>(),
            machines = new LinkedHashMap<>();
    public final Map<Integer, Totals> days = new TreeMap<>();
    public final Map<String, Long> defects = new LinkedHashMap<>();
    public final Map<String, Totals> defectParts = new LinkedHashMap<>();
    public final Map<String, Totals> defectTotals = new LinkedHashMap<>(); // 不良項目TOP10の数量・ロス。単価不足も項目単位で保持する。
    public final List<ProductionRecord> rows = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();
    public final Map<String, Totals> forcedDefects = new LinkedHashMap<>();
    public final Set<String> missingForcedDefects = new HashSet<>();
    public boolean forcedSchemaMissing, excludeSpecialDefects;
    public final Map<String, Long> partProduction = new LinkedHashMap<>();
    public long internalBad, detailBad;
    public BigDecimal internalLoss = BigDecimal.ZERO;
    public boolean internalPriceMissing;

    /** 数量・時間・ロス金額の集計単位。比率は個別率の平均でなく合計数量から算出する。 */
    public static class Totals {
        public final String label;
        public long good, bad, count;
        public BigDecimal loss = BigDecimal.ZERO, hours = BigDecimal.ZERO;
        public boolean priceMissing, hoursMissing;
        public final Set<BigDecimal> prices = new TreeSet<>(); // 不良項目別の単価。複数単価を1つに見せない。

        public Totals(String label) {
            this.label = label;
        }

        public long produced() {
            return Math.addExact(good, bad);
        }

        public Double rate() {
            return produced() == 0 ? null : (double) bad / produced();
        }

        public void add(ProductionRecord row) {
            good = Math.addExact(good, row.good);
            bad = Math.addExact(bad, row.bad);
            count++;
            if (row.machineHours == null)
                hoursMissing = true;
            else
                hours = hours.add(row.machineHours);
            long quantity = row.defects.values().stream().reduce(0L, Math::addExact);
            if (quantity > 0 && row.unitPrice == null)
                priceMissing = true;
            else if (row.unitPrice != null)
                loss = loss.add(row.unitPrice.multiply(BigDecimal.valueOf(quantity)));
        }
    }

    /** 選択不良率の分母は品番の良品＋全不良。選択不良数だけを分母にしない。 */
    public Double selectedDefectRate(Totals selected) {
        Totals all = parts.get(selected.label.isEmpty() ? "未設定" : selected.label);
        long denominator = partProduction.getOrDefault(selected.label.isEmpty() ? "未設定" : selected.label,
                all == null ? 0L : all.produced());
        return denominator == 0 ? null : (double) selected.bad / denominator;
    }

    /** 10月原本の上位5品番。同率の場合は品番順に固定し、再表示でも順位を安定させる。 */
    public List<Totals> selectedDefectTopRates() {
        return defectParts.values().stream().filter(t -> t.bad > 0 && selectedDefectRate(t) != null)
                .sorted(Comparator.comparingDouble((Totals t) -> selectedDefectRate(t)).reversed()
                        .thenComparing(t -> t.label))
                .limit(5).toList();
    }

    /** 原本の上位3名・3品番。不良率降順、同率は元実績の出現順を維持する。 */
    public List<Totals> top(Map<String, Totals> map, boolean excludeZero) {
        return map.values().stream().filter(t -> t.rate() != null && (!excludeZero || t.bad > 0))
                .sorted(Comparator.comparingDouble((Totals t) -> t.rate()).reversed()).limit(3).toList();
    }
}
