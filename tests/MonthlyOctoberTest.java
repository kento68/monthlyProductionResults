import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import model.ProductionRecord;
import service.MonthlyReportService;
import service.ProductionGroup;

/** 10月原本との差分を固定値で検証する。DB・保存ファイルは変更しない。 */
public class MonthlyOctoberTest {
    private static int checks;
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }
    public static void main(String[] args) {
        check(ProductionGroup.includes("rubber", "moldingG"), "rubber moldingG");
        check(ProductionGroup.includes("rubber", "finishing"), "rubber finishing");
        check(!ProductionGroup.includes("rubber", "assembly"), "no rubber assembly");
        check(ProductionGroup.includes("resin", "molding"), "resin molding");
        check(ProductionGroup.includes("resin", "assembly"), "resin assembly");
        check(!ProductionGroup.includes("resin", "finishing"), "no resin finishing");
        try { ProductionGroup.validate("invalid"); throw new AssertionError("invalid group"); }
        catch (IllegalArgumentException expected) { checks++; }
        var month = YearMonth.of(2026,10);
        var row = new ProductionRecord();
        row.source="molding"; row.date=month.atDay(1); row.part="A"; row.worker="W";
        row.good=80; row.bad=20; row.unitPrice=new BigDecimal("2");
        row.addDefect("1001",15); row.addDefect("1010",5);
        row.forcedDefectsAvailable=true; row.forcedDefects.put("2001",7L);
        var service=new MonthlyReportService();
        var result=service.summarize(List.of(row),month,1,31,"","","工程実績","1001","","",true);
        check(result.total.bad==20 && result.total.produced()==100,"KPI unchanged");
        check(result.days.get(1).bad==15 && result.workers.get("W").bad==15,"analysis excludes 5");
        check(result.selectedDefectRate(result.defectParts.get("A"))==0.15,"selected denominator stays 100");
        check(result.forcedDefects.get("2001").bad==7,"forced kept separate");
        check(result.total.loss.compareTo(new BigDecimal("40"))==0,"forced not added to normal loss");
        check(row.bad==20 && row.defects.get("1010")==5,"source not mutated");
        var forced=service.summarize(List.of(row),month,1,31,"","","工程実績","2001");
        check(forced.defectParts.get("A").bad==7,"forced selected");
        row.missingForcedDefects.add("2001");
        var missing=service.summarize(List.of(row),month,1,31,"","","工程実績","2001");
        check(missing.defectParts.isEmpty(),"incomplete ranking suppressed");
        row.missingForcedDefects.clear(); row.forcedDefectsAvailable=false;
        missing=service.summarize(List.of(row),month,1,31,"","","工程実績","2001");
        check(missing.forcedSchemaMissing && missing.defectParts.isEmpty(),"missing schema suppressed");
        System.out.println("PASS: "+checks+" October checks");
    }
}
