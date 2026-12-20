package service;

import model.ProductionRecord;
import util.MonthlyInput;
import java.io.*;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;

/** AsuPlus CSVと月別・機械別計画の永続化。元の日報DBと原本Excelには書き込まない。 */
public class MonthlyReferenceData {
    public record Order(String part, String name, String process, BigDecimal price) { }
    public record ImportData(Map<String, Order> orders, Map<String, String> workers, int rows) { }
    public record Plan(int dayDays, int nightDays) {
        /** 日勤480分・夜勤540分は原本ActualOperatingTimeの勤務設定を引き継ぐ。 */
        public long minutes() { return dayDays * 480L + nightDays * 540L; }
    }
    private final Path directory;
    public MonthlyReferenceData() {
        this(Path.of(System.getProperty("monthly.results.dataDir",
                Path.of(System.getProperty("catalina.base", System.getProperty("java.io.tmpdir")), "data", "monthlyProductionResults").toString())));
    }
    public MonthlyReferenceData(Path directory) { this.directory = directory; }

    /** UTF-8を厳密判定し、失敗時のみWindows-31Jへ切り替える。文字化け状態で保存しない。 */
    public static String decode(byte[] bytes) throws CharacterCodingException {
        for (Charset charset : List.of(StandardCharsets.UTF_8, Charset.forName("Windows-31J"))) {
            try { return charset.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().replaceFirst("^\uFEFF", ""); }
            catch (CharacterCodingException e) { if (charset.name().equalsIgnoreCase("windows-31j")) throw e; }
        }
        throw new CharacterCodingException();
    }

    /** 引用符内のカンマ・改行・二重引用符を扱うCSV読込。列ずれや閉じ忘れは拒否する。 */
    public static List<List<String>> csv(String text) {
        List<List<String>> rows = new ArrayList<>(); List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder(); boolean quoted = false, closed = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else { quoted = false; closed = true; }
                } else cell.append(c);
            } else if (c == ',') { row.add(cell.toString()); cell.setLength(0); closed = false; }
            else if (c == '\r' || c == '\n') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); rows.add(row); row = new ArrayList<>(); cell.setLength(0); closed = false;
            } else if (c == '"' && cell.length() == 0 && !closed) quoted = true;
            else if (closed || c == '"') throw new IllegalArgumentException("CSVの引用符が正しくありません。");
            else cell.append(c);
        }
        if (quoted) throw new IllegalArgumentException("CSVの引用符が閉じられていません。");
        if (cell.length() > 0 || !row.isEmpty() || closed) { row.add(cell.toString()); rows.add(row); }
        return rows;
    }

    /** AsuPlusのヘッダー名で照合する。異なる単価や品番の同一手配Noは誤計上防止のため拒否する。 */
    public ImportData parse(byte[] bytes) throws IOException {
        List<List<String>> rows = csv(decode(bytes));
        if (rows.isEmpty()) throw new IllegalArgumentException("CSVが空です。");
        List<String> header = rows.get(0).stream().map(MonthlyInput::key).toList();
        int order = column(header, "W手配番号", "手配番号", "手配No"), part = column(header, "W品名ｺｰﾄﾞ", "品番", "品名ｺｰﾄﾞ"),
                name = column(header, "W品名(品名仕様)", "品名", "品名(品名仕様)"), process = column(header, "W工程名", "工程名", "工程内容名"),
                price = column(header, "W単価"), workerNo = optionalColumn(header, "W作業担当者ｺｰﾄﾞ", "作業者ｺｰﾄﾞ", "作業担当者ｺｰﾄﾞ", "作業者番号"),
                workerName = optionalColumn(header, "W作業担当者名", "作業者名", "作業担当者名");
        Map<String, Order> orders = new LinkedHashMap<>(); Map<String, String> workers = new LinkedHashMap<>(); int count = 0;
        for (int i = 1; i < rows.size(); i++) {
            List<String> cells = rows.get(i);
            if (cells.stream().allMatch(String::isBlank)) continue;
            if (cells.size() != header.size()) throw new IllegalArgumentException("CSV " + (i + 1) + "行目の列数がヘッダーと一致しません。");
            String no = MonthlyInput.text(cells.get(order), 20);
            if (!no.matches("[0-9]{1,20}")) throw new IllegalArgumentException("CSV " + (i + 1) + "行目の手配番号が不正です。");
            no = new java.math.BigInteger(no).toString();
            String priceText = MonthlyInput.text(cells.get(price), 30).replace(",", "");
            BigDecimal amount = null;
            if (!priceText.isEmpty()) {
                if (!priceText.matches("[0-9]+(\\.[0-9]{1,8})?")) throw new IllegalArgumentException("CSV " + (i + 1) + "行目のW単価が不正です。");
                amount = new BigDecimal(priceText).stripTrailingZeros();
            }
            Order value = new Order(MonthlyInput.text(cells.get(part), 100), MonthlyInput.text(cells.get(name), 200), MonthlyInput.text(cells.get(process), 100), amount);
            if (value.part().isEmpty() || value.process().isEmpty()) throw new IllegalArgumentException("CSV " + (i + 1) + "行目の品番・工程名は必須です。");
            Order old = orders.putIfAbsent(no, value);
            if (old != null && !old.equals(value)) throw new IllegalArgumentException("手配番号 " + no + " に異なる品番・工程・単価があります。照合元を確認してください。");
            if (workerNo >= 0 && workerName >= 0) {
                String code = MonthlyInput.text(cells.get(workerNo), 20), worker = MonthlyInput.text(cells.get(workerName), 100);
                if (code.matches("[0-9]+") && !worker.isEmpty()) {
                    code = new java.math.BigInteger(code).toString();
                    String previous = workers.putIfAbsent(code, worker);
                    if (previous != null && !previous.equals(worker)) throw new IllegalArgumentException("作業者番号 " + code + " の名前が一致しません。");
                }
            }
            count++;
        }
        if (orders.isEmpty()) throw new IllegalArgumentException("CSVに取込可能な実績がありません。");
        return new ImportData(Collections.unmodifiableMap(orders), Collections.unmodifiableMap(workers), count);
    }
    private int optionalColumn(List<String> header, String... names) {
        for (String name : names) { int i = header.indexOf(MonthlyInput.key(name)); if (i >= 0) return i; }
        return -1;
    }
    private int column(List<String> header, String... names) {
        int index = optionalColumn(header, names);
        if (index < 0) throw new IllegalArgumentException("CSVに必要な列「" + names[0] + "」がありません。");
        return index;
    }

    /** 月ごとにAsuPlusを保存。全件検証に成功した場合だけ置換し、失敗時は旧ファイルを保持する。 */
    public synchronized ImportData saveCsv(String month, byte[] bytes) throws IOException {
        MonthlyInput.month(month); ImportData data = parse(bytes);
        atomicWrite(directory.resolve("asuplus-" + month + ".csv"), bytes); return data;
    }
    public ImportData load(String month) throws IOException {
        MonthlyInput.month(month); Path file = directory.resolve("asuplus-" + month + ".csv");
        return Files.exists(file) ? parse(Files.readAllBytes(file)) : new ImportData(Map.of(), Map.of(), 0);
    }

    /** 単価と詳細工程名を手配Noで補完。構成部品へ完成品単価を誤用しないよう、品番一致も確認する。 */
    public int enrich(List<ProductionRecord> rows, ImportData data) {
        int missing = 0;
        for (ProductionRecord row : rows) {
            String order = row.order.matches("[0-9]+") ? new java.math.BigInteger(row.order).toString() : row.order;
            Order match = data.orders().get(order);
            if (match != null) {
                if (row.kind.equals("組立構成部品")) {
                    if (MonthlyInput.partKey(row.part).equals(MonthlyInput.partKey(match.part()))) row.unitPrice = match.price();
                } else {
                    // 原本の手配No照合に従って品番・品名・工程を補完する。
                    row.part = match.part(); row.productName = match.name(); row.process = match.process(); row.unitPrice = match.price();
                }
            } else if (!row.kind.equals("組立構成部品")) missing++;
            String worker = row.worker.matches("[0-9]+") ? new java.math.BigInteger(row.worker).toString() : row.worker;
            row.worker = data.workers().getOrDefault(worker, row.worker);
        }
        return missing;
    }

    /** 計画は「取得元/機械コード」単位で保存。稼働0日も有効な計画値として保持する。 */
    public synchronized void savePlan(String month, String machine, Plan plan) throws IOException {
        var ym = MonthlyInput.month(month);
        if (plan.dayDays() < 0 || plan.nightDays() < 0 || plan.dayDays() > ym.lengthOfMonth() || plan.nightDays() > ym.lengthOfMonth())
            throw new IllegalArgumentException("予定稼働日数は0～月末日数で入力してください。");
        Properties properties = planProperties(month);
        properties.setProperty(machine, plan.dayDays() + "," + plan.nightDays());
        ByteArrayOutputStream out = new ByteArrayOutputStream(); properties.store(out, "Monthly machine plans");
        atomicWrite(directory.resolve("plans-" + month + ".properties"), out.toByteArray());
    }
    public Map<String, Plan> plans(String month) throws IOException {
        Properties properties = planProperties(month); Map<String, Plan> result = new TreeMap<>();
        for (String machine : properties.stringPropertyNames()) {
            String[] days = properties.getProperty(machine).split(",");
            try { result.put(machine, new Plan(Integer.parseInt(days[0]), Integer.parseInt(days[1]))); }
            catch (RuntimeException e) { throw new IOException("機械稼働計画ファイルが不正です。", e); }
        }
        return result;
    }
    private Properties planProperties(String month) throws IOException {
        MonthlyInput.month(month); Properties properties = new Properties(); Path file = directory.resolve("plans-" + month + ".properties");
        if (Files.exists(file)) try (InputStream in = Files.newInputStream(file)) { properties.load(in); }
        return properties;
    }
    private void atomicWrite(Path target, byte[] bytes) throws IOException {
        Files.createDirectories(directory); Path temp = Files.createTempFile(directory, "monthly-", ".tmp");
        try { Files.write(temp, bytes); Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
        finally { Files.deleteIfExists(temp); }
    }
}
