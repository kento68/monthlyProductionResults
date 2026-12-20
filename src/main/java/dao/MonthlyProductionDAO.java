package dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Time;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;

import model.ProductionRecord;
import service.ProductionGroup;
import util.MonthlyInput;

/** 指定4DBを参照する月次専用DAO。元の日報へのINSERT/UPDATE/DELETEは行わない。 */
public class MonthlyProductionDAO {
    public static final Map<String, String> SOURCES = Collections.unmodifiableMap(new LinkedHashMap<>(Map.of(
            "molding", "成形", "moldingG", "成形G", "finishing", "仕上げ", "assembly", "組立")));

    /** 検索要求時だけJNDIへ接続する。Servlet起動時のDB接続は行わない。 */
    public List<ProductionRecord> find(YearMonth month, String source) throws NamingException, SQLException {
        return find(month, source, "all");
    }

    /** 指定区分のDBだけを同一接続・同一スナップショットで参照する。 */
    public List<ProductionRecord> find(YearMonth month, String source, String group)
            throws NamingException, SQLException {
        ProductionGroup.validate(group);
        DataSource ds = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/jsp");
        try (Connection db = ds.getConnection()) {
            return find(db, month, source, group);
        }
    }

    /** 1回の集計中の親子データを整合させ、必ず接続の設定を元に戻す。取得失敗を0件扱いしない。 */
    public List<ProductionRecord> find(Connection db, YearMonth month, String source) throws SQLException {
        return find(db, month, source, "all");
    }

    /** 区分に属さない取得元は検索前に拒否し、誤った0件表示を防ぐ。 */
    public List<ProductionRecord> find(Connection db, YearMonth month, String source, String group)
            throws SQLException {
        ProductionGroup.validate(group);
        if (!source.equals("all") && !ProductionGroup.includes(group, source))
            throw new IllegalArgumentException("所属区分と取得元が一致しません。");
        if (!source.equals("all") && !SOURCES.containsKey(source))
            throw new IllegalArgumentException("取得元が正しくありません。");
        List<ProductionRecord> rows = new ArrayList<>();
        boolean auto = db.getAutoCommit(), readOnly = db.isReadOnly();
        int isolation = db.getTransactionIsolation();
        try {
            db.setReadOnly(true);
            db.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            db.setAutoCommit(false);
            if (ProductionGroup.includes(group, "molding")
                    && (source.equals("all") || source.equals("molding")))
                molding(db, month, false, rows);
            if (ProductionGroup.includes(group, "moldingG")
                    && (source.equals("all") || source.equals("moldingG")))
                molding(db, month, true, rows);
            if (ProductionGroup.includes(group, "finishing")
                    && (source.equals("all") || source.equals("finishing")))
                finishing(db, month, rows);
            if (ProductionGroup.includes(group, "assembly")
                    && (source.equals("all") || source.equals("assembly")))
                assembly(db, month, rows);
            db.commit();
        } catch (SQLException | RuntimeException e) {
            db.rollback();
            throw e;
        } finally {
            db.setAutoCommit(auto);
            db.setTransactionIsolation(isolation);
            db.setReadOnly(readOnly);
        }
        rows.sort(Comparator.comparing((ProductionRecord r) -> r.date).thenComparing(r -> r.source)
                .thenComparing(r -> r.id));
        return rows;
    }

    /** 日付条件は月初以上・翌月初未満。値は必ずPreparedStatementで渡す。 */
    private PreparedStatement query(Connection db, String sql, YearMonth month) throws SQLException {
        var ps = db.prepareStatement(sql);
        ps.setDate(1, java.sql.Date.valueOf(month.atDay(1)));
        ps.setDate(2, java.sql.Date.valueOf(month.plusMonths(1).atDay(1)));
        ps.setQueryTimeout(60);
        return ps;
    }

    /** 成形は左右を別の実績として読み、各側固有の不良コードを使う。Gは1行1実績。 */
    private void molding(Connection db, YearMonth month, boolean g, List<ProductionRecord> rows) throws SQLException {
        molding(db, month, g, rows, false);
    }

    /** 可動率検索は備考内の製造日が対象月外の日報も候補に含め、Java側で厳密照合する。 */
    public List<ProductionRecord> findOperating(LocalDate date, String source) throws NamingException, SQLException {
        if (!Set.of("all", "molding", "moldingG").contains(source))
            throw new IllegalArgumentException("稼働計算は成形・成形Gを指定してください。");
        DataSource ds = (DataSource) new InitialContext().lookup("java:comp/env/jdbc/jsp");
        List<ProductionRecord> rows = new ArrayList<>();
        try (Connection db = ds.getConnection()) {
            if (!source.equals("moldingG"))
                molding(db, YearMonth.from(date), false, rows, true);
            if (!source.equals("molding"))
                molding(db, YearMonth.from(date), true, rows, true);
        }
        return rows;
    }

    private void molding(Connection db, YearMonth month, boolean g, List<ProductionRecord> rows,
            boolean productionDateSearch) throws SQLException {
        String schema = g ? "dailymoldingworkg" : "dailymoldingwork";
        String sql = "SELECT * FROM " + schema
                + ".products WHERE (workperformancedate >= ? AND workperformancedate < ?)"
                + (productionDateSearch ? " OR remarks LIKE ? OR remarks LIKE ?" : "") + " ORDER BY id";
        try (var ps = query(db, sql, month)) {
            if (productionDateSearch) {
                String year = Integer.toString(month.getYear());
                StringBuilder full = new StringBuilder();
                for (char digit : year.toCharArray())
                    full.append((char) (digit + 0xFEE0));
                ps.setString(3, "%" + year + "%");
                ps.setString(4, "%" + full + "%");
            }
            try (var rs = ps.executeQuery()) {
                Set<String> availableColumns = new HashSet<>();
                for (int column = 1; column <= rs.getMetaData().getColumnCount(); column++) {
                    availableColumns.add(rs.getMetaData().getColumnLabel(column).toLowerCase(Locale.ROOT));
                }
                while (rs.next()) {
                    for (String side : g ? new String[] { "" } : new String[] { "", "_R" }) {
                        // 右側未使用は手配No・品番・数量・時間のすべてが空/0の場合だけ除外する。
                        String order = s(rs, "arrangementnumber" + side), part = s(rs, "partnumber" + side);
                        long good = n(rs, "numbernodefectiveproducts" + side), bad = n(rs, "totalnumberdefects" + side);
                        BigDecimal hours = decimal(rs, "machinetime" + side);
                        ProductionRecord row = base(rs, g ? "moldingG" : "molding",
                                s(rs, "id") + (side.isEmpty() ? ":L" : ":R"));
                        row.order = order;
                        row.part = part;
                        row.good = good;
                        row.bad = bad;
                        row.machine = s(rs, "machinecode");
                        row.machineHours = hours;
                        row.workHours = decimal(rs, "workmantime" + side);
                        row.remarks = s(rs, "remarks");
                        row.productionDate = MonthlyInput.productionDate(row.remarks, row.date);
                        if (g) {
                            row.productName = s(rs, "partname");
                            Time start = rs.getTime("workstarttime"), end = rs.getTime("workendtime");
                            if (start != null && end != null) {
                                long seconds = Duration.between(start.toLocalTime(), end.toLocalTime()).getSeconds();
                                if (seconds < 0)
                                    seconds += 86400;
                                row.workHours = BigDecimal.valueOf(seconds).divide(BigDecimal.valueOf(3600), 4,
                                        java.math.RoundingMode.HALF_EVEN);
                            }
                        }
                        for (int i = 1; i <= 9; i++)
                            row.addDefect(s(rs, "defectclassificationcode" + i + side),
                                    n(rs, "numberdefects" + i + side));
                        // 導入前のDBでも通常実績は読めるよう、強制不良5組の列の有無を確認する。
                        row.forcedDefectsAvailable = true;
                        for (int i = 1; i <= 5; i++) {
                            String codeColumn = "forceddefectclassificationcode" + i + side;
                            String quantityColumn = "forcednumberdefects" + i + side;
                            if (!availableColumns.contains(codeColumn.toLowerCase(Locale.ROOT))
                                    || !availableColumns.contains(quantityColumn.toLowerCase(Locale.ROOT))) {
                                row.forcedDefectsAvailable = false;
                                continue;
                            }
                            String code = s(rs, codeColumn);
                            if (code.matches("[0-9]{4}([: ].*)?"))
                                code = code.substring(0, 4);
                            if (code.isEmpty())
                                continue;
                            BigDecimal quantity = decimal(rs, quantityColumn);
                            if (quantity == null)
                                row.missingForcedDefects.add(code);
                            else {
                                try {
                                    row.forcedDefects.merge(code, quantity.longValueExact(), Math::addExact);
                                } catch (ArithmeticException e) {
                                    throw new SQLException("強制不良数が整数範囲外です: " + quantityColumn, e);
                                }
                            }
                        }
                        // 不良内訳や作業時間だけが記録された右側も残し、欠落・合計不一致を確認できるようにする。
                        if (side.equals("_R") && (order.isEmpty() || order.equals("0")) && part.isEmpty()
                                && good == 0 && bad == 0 && (hours == null || hours.signum() == 0)
                                && (row.workHours == null || row.workHours.signum() == 0) && row.defects.isEmpty()
                                && row.forcedDefects.isEmpty() && row.missingForcedDefects.isEmpty())
                            continue;
                        rows.add(row);
                    }
                }
            }
        }
    }

    /** 仕上げは親の作業日と明細の品番・作業者・不良6欄を結ぶ。親数量の重複加算はしない。 */
    private void finishing(Connection db, YearMonth month, List<ProductionRecord> rows) throws SQLException {
        String sql = "SELECT f.*, b.workperformancedate, b.workmannumber, b.workinghours, b.arrangementnumber "
                + "FROM dailyfinishingwork.baseworkinfo b JOIN dailyfinishingwork.finishinginfo f ON f.baseworkinfo_id=b.id "
                + "WHERE b.workperformancedate >= ? AND b.workperformancedate < ? ORDER BY b.id,f.id";
        try (var ps = query(db, sql, month); var rs = ps.executeQuery()) {
            while (rs.next()) {
                ProductionRecord row = base(rs, "finishing", s(rs, "baseworkinfo_id") + ":" + s(rs, "id"));
                row.part = s(rs, "partnumber");
                row.productName = s(rs, "productname");
                row.process = s(rs, "workdetails");
                if (!s(rs, "worker").isEmpty())
                    row.worker = s(rs, "worker");
                row.good = n(rs, "goodquantity");
                row.bad = n(rs, "totalnumberdefects");
                row.workHours = decimal(rs, "worktime");
                for (int i = 1; i <= 6; i++)
                    row.addDefect(s(rs, "defectclassificationcode" + i), n(rs, "numberdefects" + i));
                rows.add(row);
            }
        }
    }

    /** 組立完成品はproductionoutput、構成部品は作業前準備と完了/不良を親ID＋列で対応させる。 */
    private void assembly(Connection db, YearMonth month, List<ProductionRecord> rows) throws SQLException {
        Map<String, ProductionRecord> parents = new LinkedHashMap<>();
        try (var ps = query(db,
                "SELECT * FROM dailyassemblywork.baseworkinfo WHERE workperformancedate >= ? AND workperformancedate < ? ORDER BY id",
                month); var rs = ps.executeQuery()) {
            while (rs.next()) {
                ProductionRecord row = base(rs, "assembly", s(rs, "id"));
                row.kind = "組立完成品";
                row.part = s(rs, "partnumber");
                row.productName = s(rs, "productname");
                row.process = "組立";
                row.good = n(rs, "productionoutput");
                row.workHours = decimal(rs, "totaltime");
                parents.put(row.id, row);
                rows.add(row);
            }
        }
        // 子テーブル同士を直接多重JOINせず、それぞれ読んで一意な列キーへ対応させる。
        Map<String, ProductionRecord> components = new LinkedHashMap<>();
        Set<String> prepared = new HashSet<>(), completed = new HashSet<>(), defective = new HashSet<>();
        for (String table : new String[] { "workpreparationinfo", "workcompletioninfo", "assemblydefectinfo" }) {
            String sql = "SELECT c.* FROM dailyassemblywork." + table
                    + " c JOIN dailyassemblywork.baseworkinfo b ON c.baseworkinfo_id=b.id "
                    + "WHERE b.workperformancedate >= ? AND b.workperformancedate < ? ORDER BY c.id";
            try (var ps = query(db, sql, month); var rs = ps.executeQuery()) {
                while (rs.next()) {
                    String parentId = s(rs, "baseworkinfo_id"), column = s(rs, "columnlabel"),
                            key = parentId + ":" + column;
                    ProductionRecord parent = parents.get(parentId);
                    ProductionRecord row = components.get(key);
                    if (row == null) {
                        row = new ProductionRecord();
                        row.source = "assembly";
                        row.id = key;
                        row.kind = "組立構成部品";
                        row.date = parent.date;
                        row.productionDate = parent.date;
                        row.order = parent.order;
                        row.worker = parent.worker;
                        row.shift = parent.shift;
                        row.process = "組立部品";
                        components.put(key, row);
                    }
                    if (table.equals("workpreparationinfo")) {
                        if (!prepared.add(key))
                            throw new SQLException("組立準備に親ID・列の重複があります: " + key);
                        row.part = s(rs, "componentpartnumber");
                        row.productName = s(rs, "componentproductname");
                    } else if (table.equals("workcompletioninfo")) {
                        if (!completed.add(key))
                            throw new SQLException("組立完了に親ID・列の重複があります: " + key);
                        row.good = n(rs, "goodquantity");
                        row.bad = n(rs, "defectivequantity");
                    } else {
                        if (!defective.add(key))
                            throw new SQLException("組立不良に親ID・列の重複があります: " + key);
                        for (String group : new String[] { "A", "B" })
                            for (int i = 1; i <= 3; i++)
                                row.addDefect(s(rs, "defectclassificationcode" + group + i),
                                        n(rs, "numberdefects" + group + i));
                    }
                }
            }
        }
        for (ProductionRecord row : components.values()) {
            if (!row.part.isEmpty() || row.good != 0 || row.bad != 0 || !row.defects.isEmpty())
                rows.add(row);
        }
    }

    /** 各DB共通の日付・担当者・手配番号・勤務を作成する。日付未設定は集計中止とする。 */
    private ProductionRecord base(ResultSet rs, String source, String id) throws SQLException {
        ProductionRecord row = new ProductionRecord();
        row.source = source;
        row.id = id;
        java.sql.Date date = rs.getDate("workperformancedate");
        if (date == null)
            throw new SQLException("実績日のない日報があります: " + source + "/" + id);
        row.date = date.toLocalDate();
        row.productionDate = row.date;
        row.order = s(rs, "arrangementnumber");
        row.worker = s(rs, "workmannumber");
        row.shift = s(rs, "workinghours");
        return row;
    }

    private String s(ResultSet rs, String column) throws SQLException {
        return MonthlyInput.key(rs.getString(column));
    }

    private long n(ResultSet rs, String column) throws SQLException {
        BigDecimal value = decimal(rs, column);
        if (value == null)
            return 0;
        try {
            return value.longValueExact();
        } catch (ArithmeticException e) {
            throw new SQLException("数量が整数ではありません: " + column, e);
        }
    }

    /** 文字列型の不良欄も検証する。空欄のみ0扱いとし、不正文字をMySQLの暗黙変換で0にしない。 */
    private BigDecimal decimal(ResultSet rs, String column) throws SQLException {
        try {
            // 数値欄は文字を削除してから解釈しない。例：1;2を12として集計することを防ぐ。
            String value = MonthlyInput.text(rs.getString(column), 100);
            if (value.isEmpty())
                return null;
            BigDecimal number = new BigDecimal(value);
            if (number.signum() < 0)
                throw new NumberFormatException();
            return number;
        } catch (IllegalArgumentException e) {
            throw new SQLException("数値項目が不正です: " + column, e);
        }
    }
}
