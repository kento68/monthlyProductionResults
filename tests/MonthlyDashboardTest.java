import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import model.MonthlyReport;
import model.ProductionRecord;
import service.MonthlyReportService;
import util.MonthlyInput;

/** ダッシュボードで追加した絞込みと不良項目別金額を、DBを書き換えず検証する。 */
public class MonthlyDashboardTest {
    private static int checks;
    private static void check(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
        checks++;
    }
    private static ProductionRecord row(String source, String worker, int day, long good, long bad, String price) {
        ProductionRecord r = new ProductionRecord();
        r.source=source; r.worker=worker; r.date=LocalDate.of(2026,9,day);
        r.machine="MC01"; r.part="A-100"; r.process="成形"; r.good=good; r.bad=bad;
        r.unitPrice=price==null ? null : new BigDecimal(price);
        r.addDefect("1001",bad);
        return r;
    }
    public static void main(String[] args) {
        var a=row("molding","田中　太郎",1,90,10,"2.5");
        var b=row("moldingG","田中 太郎",2,180,20,"3");
        var c=row("molding","佐藤 一郎",3,70,30,null);
        var d=row("molding","田中 太郎",20,95,5,"4");
        // 除外分類もTOP10のロスには含め、工程内ロスからだけ除く。
        d.defects.clear(); d.addDefect("1010",5);
        var records=List.of(a,b,c,d);
        var service=new MonthlyReportService(); var month=YearMonth.of(2026,9);
        MonthlyReport all=service.summarize(records,month,1,30,"","","工程実績","");
        check(all.total.good==435 && all.total.bad==65,"従来集計の数量を維持");
        check(all.defectTotals.get("1001").bad==60,"項目別数量を合算");
        check(all.defectTotals.get("1001").priceMissing,"不足単価を項目別に保持");
        check(all.defectTotals.get("1010").loss.compareTo(new BigDecimal("20"))==0,"除外分類のロスもTOP10用に保持");
        check(all.internalBad==60,"工程内の除外分類を維持");
        MonthlyReport worker=service.summarize(records,month,1,30,"","","工程実績","",MonthlyInput.text(" 田中　太郎 ",100),"");
        check(worker.rows.size()==3 && worker.total.good==365,"作業者の正規化と完全一致");
        check(!worker.total.priceMissing && worker.total.loss.compareTo(new BigDecimal("105"))==0,"絞込み後の単価不足判定とロス");
        check(worker.defectTotals.get("1001").loss.compareTo(new BigDecimal("85"))==0,"異なる単価を実績単位で乗算");
        MonthlyReport combined=service.summarize(records,month,1,10,"A-100","成形","工程実績","1001","田中 太郎","molding / MC01");
        check(combined.rows.size()==1 && combined.rows.get(0)==a,"作業者・機械・品番・工程・日付のAND");
        check(combined.days.get(20).good==95,"日別グラフは同じ絞込みで月全日を保持");
        check(combined.days.get(2).good==0,"別取得元の同名機械を混ぜない");
        check(combined.defectParts.get("A-100").loss.compareTo(new BigDecimal("25"))==0,"選択不良の内訳にも絞込み適用");
        check(service.summarize(records,month,1,30,"","","工程実績","","田中","").rows.isEmpty(),"作業者を部分一致にしない");
        check(service.summarize(records,month,1,30,"","","組立完成品","","","").rows.isEmpty(),"完成品と工程実績を混ぜない");
        var zero=row("molding","田中 太郎",1,100,0,null);
        MonthlyReport goodOnly=service.summarize(List.of(zero),month,1,30,"","","工程実績","");
        check(goodOnly.defectTotals.isEmpty() && !goodOnly.total.priceMissing,"不良ゼロなら不要な単価不足を作らない");
        check(service.summarize(List.of(),month,1,30,"","","工程実績","").total.rate()==null,"0件の不良率を捏造しない");
        System.out.println("PASS: "+checks+" dashboard checks");
    }
}
