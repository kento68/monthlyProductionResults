package servlet;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;

import dao.MonthlyProductionDAO;
import model.MonthlyReport;
import model.ProductionRecord;
import model.User;
import service.MonthlyReferenceData;
import service.MonthlyReportService;
import service.OperatingTimeService;
import service.ProductionGroup;
import util.MonthlyInput;

/**
 * 月次生産実績画面の検索・CSV出力・設定保存を担当するServlet。
 *
 * 日報の取得はMonthlyProductionDAO、集計はMonthlyReportServiceへ委譲し、
 * 検証済みの検索条件と表示データをrequest属性でJSPへ渡す。
 * Tomcat9環境のため、Servlet APIはjavax.servlet系を使用する。
 */
@WebServlet("/MonthlyProductionResults")
@MultipartConfig(maxFileSize = 10 * 1024 * 1024, maxRequestSize = 11 * 1024 * 1024)
public class MonthlyProductionResults extends HttpServlet {
    private static final long serialVersionUID = 1L;
    private final MonthlyReferenceData reference = new MonthlyReferenceData();

    /** 未ログインは既存ログイン画面へ戻す。GETは検索とダウンロードのみで保存しない。 */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (!authenticated(request, response))
            return;
        YearMonth month = YearMonth.now(ZoneId.of("Asia/Tokyo"));
        int first = 1, last = month.lengthOfMonth();
        String source = "all", kind = "工程実績", part = "", process = "", defect = "";
        String worker = "", machineFilter = "", group = "all";
        boolean excludeSpecial = "1".equals(request.getParameter("excludeSpecial"));
        try {
            // ------------------------------------------------------------
            // 処理概要：検索フォームの入力値を正規化・検証する
            // 目的　　：全角入力や空欄による検索不一致、期間の指定誤りを防止する
            // 処理内容：MonthlyInputで半角変換・空欄判定・日付範囲を検証する
            // ------------------------------------------------------------
            if (request.getParameter("month") != null)
                month = MonthlyInput.month(request.getParameter("month"));
            first = MonthlyInput.day(request.getParameter("firstDay"), 1, month);
            last = MonthlyInput.day(request.getParameter("lastDay"), month.lengthOfMonth(), month);
            if (first > last)
                throw new IllegalArgumentException("開始日は終了日以前にしてください。");
            group = ProductionGroup.validate(parameter(request, "group", "all", 20));
            source = parameter(request, "source", "all", 20);
            kind = parameter(request, "kind", source.equals("assembly") ? "組立完成品" : "工程実績", 20);
            part = MonthlyInput.text(request.getParameter("part"), 100);
            process = MonthlyInput.text(request.getParameter("process"), 100);
            defect = MonthlyInput.text(request.getParameter("defect"), 30);
            worker = MonthlyInput.text(request.getParameter("worker"), 100);
            machineFilter = MonthlyInput.text(request.getParameter("machine"), 80);
            if (!source.equals("all") && !MonthlyProductionDAO.SOURCES.containsKey(source))
                throw new IllegalArgumentException("取得元が正しくありません。");
            if (!Set.of("工程実績", "組立完成品", "組立構成部品").contains(kind))
                throw new IllegalArgumentException("集計区分が正しくありません。");
            if (group.equals("rubber") && kind.startsWith("組立"))
                throw new IllegalArgumentException("ｺﾞﾑGでは組立を集計できません。");
            Map<String, MonthlyReferenceData.Plan> plans = reference.plans(month.toString());
            request.setAttribute("plans", plans);
            // 所属区分に対応する日報を取得し、AsuPlusの単価・工程名で補完する
            MonthlyProductionDAO dao = new MonthlyProductionDAO();
            List<ProductionRecord> records = dao.find(month, source, group);
            MonthlyReferenceData.ImportData imported = reference.load(month.toString());
            int missing = reference.enrich(records, imported);
            request.setAttribute("importCount", imported.rows());
            final String selectedKind = kind;
            request.setAttribute("parts", records.stream().filter(r -> r.kind.equals(selectedKind))
                    .map(r -> r.part).filter(s -> !s.isEmpty()).distinct().sorted().toList());
            request.setAttribute("processes",
                    records.stream().map(r -> r.process).filter(s -> !s.isEmpty()).distinct().sorted().toList());
            request.setAttribute("workers",
                    records.stream().map(r -> r.worker).filter(s -> !s.isEmpty()).distinct().sorted().toList());
            request.setAttribute("machineOptions", records.stream().filter(r -> !r.machine.isEmpty())
                    .map(r -> r.source + " / " + r.machine).distinct().sorted().toList());
            MonthlyReport report = new MonthlyReportService().summarize(records, month, first, last, part, process,
                    kind, defect, worker, machineFilter, excludeSpecial);
            if (missing > 0)
                report.warnings.add("AsuPlusで手配番号を照合できない実績が " + missing + "件あります。日報DBの品番・工程で表示しています。");
            if (kind.equals("組立完成品"))
                report.warnings.add("完成品は出来高数を表示します。不良数・不良率は構成部品側で確認してください。");
            request.setAttribute("report", report);
            // 前月比は前月の実データと同じ条件で計算する。比較側の障害だけで当月表示を止めない。
            if (!"csv".equals(request.getParameter("action"))) {
                try {
                    YearMonth previousMonth = month.minusMonths(1);
                    List<ProductionRecord> previousRows = dao.find(previousMonth, source, group);
                    reference.enrich(previousRows, reference.load(previousMonth.toString()));
                    int previousLast = last == month.lengthOfMonth() ? previousMonth.lengthOfMonth()
                            : Math.min(last, previousMonth.lengthOfMonth());
                    request.setAttribute("previousReport",
                            new MonthlyReportService().summarize(previousRows, previousMonth,
                                    first, previousLast, part, process, kind, defect, worker, machineFilter,
                                    excludeSpecial));
                } catch (Exception e) {
                    getServletContext().log("前月比較の取得に失敗しました。当月実績は表示します。", e);
                    report.warnings.add("前月データを取得できないため、前月比は未算出です。");
                }
            }
            // 機械稼働率は月次の計画と比較するため、日範囲・品番・工程の部分絞込みを適用しない。
            Map<String, MonthlyReport.Totals> machines = new TreeMap<>();
            for (ProductionRecord row : records)
                if (!row.machine.isEmpty())
                    machines.computeIfAbsent(row.source + " / " + row.machine, MonthlyReport.Totals::new).add(row);
            for (String machine : plans.keySet())
                if (ProductionGroup.includes(group, machine.split(" / ", 2)[0])
                        && (source.equals("all") || machine.startsWith(source + " / ")))
                    machines.computeIfAbsent(machine, MonthlyReport.Totals::new);
            List<MonthlyReport.Totals> sortedMachines = new ArrayList<>(machines.values());
            if (!machineFilter.isEmpty()) {
                final String selectedMachine = machineFilter;
                sortedMachines.removeIf(t -> !MonthlyInput.key(t.label).equals(selectedMachine));
            }
            sortedMachines.sort(Comparator.comparingDouble(t -> {
                MonthlyReferenceData.Plan plan = plans.get(t.label);
                return plan == null || plan.minutes() == 0 || t.hoursMissing ? Double.POSITIVE_INFINITY
                        : t.hours.doubleValue() * 60 / plan.minutes();
            }));
            request.setAttribute("machines", sortedMachines);
            if ("operating".equals(request.getParameter("action"))) {
                try {
                    // 補助計算の日付は必須。未入力を1日へ補完すると意図しない実績を計算するため拒否する。
                    String opDay = MonthlyInput.text(request.getParameter("opDay"), 2);
                    if (opDay.isEmpty())
                        throw new IllegalArgumentException("稼働計算の日は必須です。");
                    int day = MonthlyInput.day(opDay, 1, month);
                    String opPart = MonthlyInput.text(request.getParameter("opPart"), 100),
                            opShift = MonthlyInput.text(request.getParameter("opShift"), 10);
                    String opMachine = MonthlyInput.text(request.getParameter("opMachine"), 50),
                            opWorker = MonthlyInput.text(request.getParameter("opWorker"), 100);
                    if (opPart.isEmpty())
                        throw new IllegalArgumentException("稼働計算の品番は必須です。");
                    List<ProductionRecord> operatingRows = dao.findOperating(month.atDay(day),
                            source.equals("all") && !group.equals("all")
                                    ? (group.equals("rubber") ? "moldingG" : "molding")
                                    : source);
                    reference.enrich(operatingRows, imported);
                    try (InputStream in = getServletContext()
                            .getResourceAsStream("/WEB-INF/monthly/standard-times.csv")) {
                        if (in == null)
                            throw new IOException("設備標準マスタがありません。");
                        OperatingTimeService operating = new OperatingTimeService();
                        request.setAttribute("operatingResult", operating.calculate(operatingRows,
                                operating.standards(new String(in.readAllBytes(), StandardCharsets.UTF_8)),
                                month.atDay(day), opShift, opPart, opMachine, opWorker));
                    }
                } catch (IllegalArgumentException e) {
                    request.setAttribute("operatingError", e.getMessage());
                }
            }
            if ("csv".equals(request.getParameter("action"))) {
                export(response, report, month, kind);
                return;
            }
        } catch (IllegalArgumentException e) {
            response.setStatus(400);
            request.setAttribute("error", e.getMessage());
        } catch (Exception e) {
            getServletContext().log("月次実績の取得に失敗しました。", e);
            response.setStatus(503);
            request.setAttribute("report", null);
            request.setAttribute("error", "実績を取得できませんでした。DB接続・参照権限・テーブル定義、AsuPlus保存ファイルを確認してください。集計値は表示していません。");
        }
        // 検索条件は取得失敗時もJSPへ返し、再入力せずに条件を確認・修正できるようにする
        request.setAttribute("month", month);
        request.setAttribute("firstDay", first);
        request.setAttribute("lastDay", last);
        request.setAttribute("excludeSpecial", excludeSpecial);
        request.setAttribute("group", group);
        request.setAttribute("source", source);
        request.setAttribute("kind", kind);
        request.setAttribute("part", part);
        request.setAttribute("process", process);
        request.setAttribute("defect", defect);
        request.setAttribute("worker", worker);
        request.setAttribute("machine", machineFilter);
        request.setAttribute("defectNames", defectNames());
        if (request.getSession().getAttribute("monthlyCsrf") == null)
            request.getSession().setAttribute("monthlyCsrf", UUID.randomUUID().toString());
        RequestDispatcher dispatcher = request.getRequestDispatcher("/WEB-INF/view/monthlyproductionresults.jsp");
        dispatcher.forward(request, response);
    }

    /** AsuPlus・予定日数の保存は明示的POSTのみ。全入力を検証してからファイルを置換する。 */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        if (!authenticated(request, response))
            return;
        User user = (User) request.getSession().getAttribute("loginUser");
        String month = YearMonth.now().toString();
        try {
            if (!Objects.equals(request.getSession().getAttribute("monthlyCsrf"), request.getParameter("csrf"))
                    || request.getParameter("csrf") == null) {
                response.sendError(403, "画面を更新してから操作してください。");
                return;
            }
            String action = MonthlyInput.text(request.getParameter("action"), 20);
            month = MonthlyInput.month(request.getParameter("month")).toString();
            if (!user.isAdmin()) {
                response.sendError(403, "保存は管理者でログインしてください。");
                return;
            }
            if (action.equals("upload")) {
                Part upload = request.getPart("asuplus");
                if (upload == null || upload.getSize() == 0)
                    throw new IllegalArgumentException("AsuPlus CSVを選択してください。");
                try (InputStream in = upload.getInputStream()) {
                    byte[] bytes = in.readNBytes(10 * 1024 * 1024 + 1);
                    if (bytes.length > 10 * 1024 * 1024)
                        throw new IllegalArgumentException("CSVは10MB以下にしてください。");
                    MonthlyReferenceData.ImportData result = reference.saveCsv(month, bytes);
                    request.getSession().setAttribute("monthlyMessage",
                            month + "のAsuPlus CSVを保存しました（" + result.rows() + "行）。");
                }
            } else if (action.equals("plan")) {
                String source = MonthlyInput.text(request.getParameter("planSource"), 20),
                        machine = MonthlyInput.text(request.getParameter("machine"), 50);
                if (!Set.of("molding", "moldingG").contains(source) || machine.isEmpty())
                    throw new IllegalArgumentException("成形の取得元と機械コードを指定してください。");
                int day = plannedDays(request.getParameter("dayDays")),
                        night = plannedDays(request.getParameter("nightDays"));
                reference.savePlan(month, source + " / " + machine, new MonthlyReferenceData.Plan(day, night));
                request.getSession().setAttribute("monthlyMessage", machine + "の予定稼働日数を保存しました。");
            } else
                throw new IllegalArgumentException("操作が正しくありません。");
        } catch (IllegalArgumentException | IllegalStateException e) {
            request.getSession().setAttribute("monthlyError",
                    e instanceof IllegalStateException ? "アップロード上限を超えています。CSVは10MB以下にしてください。" : e.getMessage());
        } catch (IOException e) {
            getServletContext().log("月次設定を保存できませんでした。", e);
            request.getSession().setAttribute("monthlyError", "ファイルを保存できませんでした。CSV文字コードと保存先の書込権限を確認してください。");
        }
        response.sendRedirect(request.getContextPath() + "/MonthlyProductionResults?month=" + month);
    }

    /** 未入力と0日を区別し、機械別予定日数の整数入力を確認する。 */
    private int plannedDays(String value) {
        String s = MonthlyInput.text(value, 2);
        if (!s.matches("[0-9]{1,2}"))
            throw new IllegalArgumentException("予定稼働日数は必須です。非稼働は0を入力してください。");
        return Integer.parseInt(s);
    }

    /** sessionのログイン情報を確認し、未認証の場合は既存ログイン画面へ戻す。 */
    private boolean authenticated(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getSession(false) == null
                || !(request.getSession(false).getAttribute("loginUser") instanceof User)) {
            response.sendRedirect(request.getContextPath() + "/index.jsp");
            return false;
        }
        return true;
    }

    /** 省略時の初期値を設定してから、検索条件の正規化・不正文字チェックを行う。 */
    private String parameter(HttpServletRequest request, String name, String fallback, int length) {
        return MonthlyInput.text(parameterUnchecked(request, name, fallback), length);
    }

    /** 未送信だけを初期値とし、明示された空欄は呼出側で判定できるよう保持する。 */
    private String parameterUnchecked(HttpServletRequest request, String name, String fallback) {
        return request.getParameter(name) == null ? fallback : request.getParameter(name);
    }

    /** 不良コード名称は原本の48分類をリソースから読む。コード9欄目も名称変換対象にする。 */
    private Map<String, String> defectNames() throws IOException {
        try (InputStream in = getServletContext().getResourceAsStream("/WEB-INF/monthly/defects.csv")) {
            if (in == null)
                throw new IOException("不良名称リソースがありません。");
            List<List<String>> rows = MonthlyReferenceData.csv(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            Map<String, String> names = new LinkedHashMap<>();
            for (int i = 1; i < rows.size(); i++)
                names.put(rows.get(i).get(0), rows.get(i).get(1));
            return names;
        }
    }

    /** 検索中の明細をUTF-8 BOM付きで出力する。数式注入につながる先頭文字を文字列化する。 */
    private void export(HttpServletResponse response, MonthlyReport report, YearMonth month, String kind)
            throws IOException {
        response.setContentType("text/csv; charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=monthly-production-" + month + ".csv");
        PrintWriter writer = response.getWriter();
        writer.write('\uFEFF');
        csvLine(writer, "取得元", "日報ID", "集計区分", "作業日", "手配番号", "品番", "工程名", "作業者", "勤務", "良品数", "不良数", "機械時間(h)", "W単価");
        for (ProductionRecord row : report.rows)
            csvLine(writer, row.source, row.id, row.kind, row.date.toString(), row.order, row.part,
                    row.process, row.worker, row.shift, Long.toString(row.good),
                    kind.equals("組立完成品") ? "" : Long.toString(row.bad),
                    row.machineHours == null ? "" : row.machineHours.toPlainString(),
                    row.unitPrice == null ? "" : row.unitPrice.toPlainString());
    }

    private void csvLine(PrintWriter writer, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0)
                writer.write(',');
            String value = cells[i];
            if (value.matches("^[=+@\\-].*"))
                value = "'" + value;
            writer.write('"');
            writer.write(value.replace("\"", "\"\""));
            writer.write('"');
        }
        writer.write("\r\n");
    }
}
