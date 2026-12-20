package service;

import model.ProductionRecord;
import util.MonthlyInput;
import java.math.*;
import java.time.LocalDate;
import java.util.*;

/** 原本の正味稼働計算と追加可動率マクロを移植する。月次の機械稼働率とは別指標として表示する。 */
public class OperatingTimeService {
    public record Standard(BigDecimal seconds, BigDecimal cavities, BigDecimal unitMinutes) { }
    public record Result(long good, BigDecimal hours, BigDecimal unitMinutes, BigDecimal availableMinutes,
                         BigDecimal availability, BigDecimal theoreticalQuantity, BigDecimal shortfall,
                         BigDecimal theoreticalRotations, BigDecimal goodRotations, BigDecimal rotationDifference,
                         BigDecimal goodOperatingRate) { }
    private static final MathContext MC = MathContext.DECIMAL64;

    /** 設備マスタのL列計画時間を優先。未設定の場合は設備秒数÷取り数÷60で補完する。 */
    public Map<String, Standard> standards(String csv) {
        Map<String, Standard> result = new LinkedHashMap<>();
        List<List<String>> rows = MonthlyReferenceData.csv(csv);
        for (int i = 1; i < rows.size(); i++) {
            List<String> c = rows.get(i); BigDecimal seconds = number(c.get(1)).add(number(c.get(2))).add(number(c.get(3)));
            BigDecimal cavities = number(c.get(4)), unit = number(c.get(6));
            if (unit.signum() <= 0 && cavities.signum() > 0) unit = seconds.divide(cavities.multiply(BigDecimal.valueOf(60)), MC);
            result.putIfAbsent(MonthlyInput.partKey(c.get(0)), new Standard(seconds, cavities, unit));
        }
        return result;
    }
    private BigDecimal number(String value) { return value.isBlank() ? BigDecimal.ZERO : new BigDecimal(value); }

    /** 可動率は製造日・日勤夜勤・品番で一致した成形実績を集計する。機械未選択なら全機械を対象にする。 */
    public Result calculate(List<ProductionRecord> rows, Map<String, Standard> standards, LocalDate date,
            String shift, String part, String machine, String worker) {
        if (!Set.of("日勤", "夜勤").contains(shift)) throw new IllegalArgumentException("勤務区分は日勤または夜勤を選択してください。");
        Standard standard = standards.get(MonthlyInput.partKey(part));
        if (standard == null || standard.unitMinutes().signum() <= 0) throw new IllegalArgumentException("この品番の計画稼働時間が設備標準マスタにありません。");
        long good = 0, count = 0; BigDecimal hours = BigDecimal.ZERO; boolean missingHours = false;
        for (ProductionRecord row : rows) {
            if (!Set.of("molding", "moldingG").contains(row.source) || !date.equals(row.productionDate)
                    || !row.shift.equals(shift) || !MonthlyInput.partKey(row.part).equals(MonthlyInput.partKey(part))
                    || (!machine.isEmpty() && !row.machine.equals(machine)) || (!worker.isEmpty() && !row.worker.equals(worker))) continue;
            count++; good = Math.addExact(good, row.good);
            if (row.machineHours == null) missingHours = true; else hours = hours.add(row.machineHours);
        }
        if (count == 0) throw new IllegalArgumentException("指定した製造日・勤務区分・品番に一致する成形実績がありません。");
        BigDecimal available = BigDecimal.valueOf(shift.equals("日勤") ? 480 : 540);
        BigDecimal rate = standard.unitMinutes().multiply(BigDecimal.valueOf(good)).divide(available, MC);
        BigDecimal theoretical = null, shortfall = null, rotations = null, goodRotations = null, difference = null, goodRate = null;
        if (!missingHours && standard.seconds().signum() > 0 && standard.cavities().signum() > 0) {
            rotations = hours.multiply(BigDecimal.valueOf(3600)).divide(standard.seconds(), MC);
            theoretical = rotations.multiply(standard.cavities()); shortfall = theoretical.subtract(BigDecimal.valueOf(good));
            goodRotations = BigDecimal.valueOf(good).divide(standard.cavities(), MC); difference = rotations.subtract(goodRotations);
            if (rotations.signum() > 0) goodRate = goodRotations.divide(rotations, MC);
        }
        return new Result(good, missingHours ? null : hours, standard.unitMinutes(), available, rate,
                theoretical, shortfall, rotations, goodRotations, difference, goodRate);
    }
}
