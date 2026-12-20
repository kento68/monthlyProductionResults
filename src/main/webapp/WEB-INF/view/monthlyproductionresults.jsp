<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" import="java.util.*,java.time.*,java.math.*,model.*,service.*,util.MonthlyInput" %>
<%!
    // DB値･検索条件は必ずｴｽｹｰﾌﾟし、帳票のHTMLとして解釈させない。
    private String h(Object value) { return MonthlyInput.html(value == null ? null : util.FormValueNormalizer.toHalfWidthKatakana(value.toString())); }
    private String num(Object value) { return value == null ? "—" : value instanceof BigDecimal ? String.format(java.util.Locale.JAPAN, "%,.0f", value) : String.format(java.util.Locale.JAPAN, "%,d", ((Number)value).longValue()); }
    private String dec(BigDecimal value) { return value == null ? "未算出" : String.format(java.util.Locale.JAPAN, "%,.1f", value); }
    private String rate(Double value) { return value == null ? "—" : String.format(java.util.Locale.JAPAN, "%.2f%%", value * 100); }
    // 前月の対象ﾃﾞｰﾀがない場合、0%という比較値を作らない。
    private String change(BigDecimal current, BigDecimal previous, boolean points, boolean decreaseGood) {
        if (current == null || previous == null || (!points && previous.signum() == 0)) return "<span class=compare-empty>前月比 —</span>";
        double delta = points ? current.subtract(previous).doubleValue()*100 : current.subtract(previous).divide(previous,8,RoundingMode.HALF_UP).doubleValue()*100;
        boolean favorable = decreaseGood ? delta <= 0 : delta >= 0;
        return "<span class=\""+(favorable ? "positive" : "negative")+"\">"+(delta>0 ? "▲ +" : delta<0 ? "▼ " : "")+String.format(Locale.JAPAN,"%.1f",delta)+(points ? " pt" : "%")+"</span><small>前月比</small>";
    }
    private BigDecimal value(Number n) { return n == null ? null : new BigDecimal(n.toString()); }
    // ｱｲｺﾝはﾛｰｶﾙのSVGｼﾝﾎﾞﾙを参照し、外部ﾗｲﾌﾞﾗﾘや画像通信を不要にする。
    private String icon(String name) { return "<svg class=icon aria-hidden=true><use href=\"#i-"+name+"\"></use></svg>"; }
    private String selected(Object a, Object b) { return Objects.equals(a,b) ? "selected" : ""; }
%>
<%
    // Servletが検証済み条件･集計結果をrequestへ設定する。nullは取得失敗を表し、0件と区別する。
    MonthlyReport report = (MonthlyReport) request.getAttribute("report");
    YearMonth month = (YearMonth) request.getAttribute("month");
    String source = (String) request.getAttribute("source"), kind = (String) request.getAttribute("kind");
    String group = Objects.toString(request.getAttribute("group"), "all");
    boolean finished = "組立完成品".equals(kind);
    User user = (User) session.getAttribute("loginUser");
    Map<String,String> names = (Map<String,String>) request.getAttribute("defectNames");
    Map<String,MonthlyReferenceData.Plan> plans = (Map<String,MonthlyReferenceData.Plan>) request.getAttribute("plans");
    if (plans == null) plans = Map.of();
    List<MonthlyReport.Totals> machines = (List<MonthlyReport.Totals>) request.getAttribute("machines");
    if (machines == null) machines = List.of();
    List<String> parts = (List<String>) request.getAttribute("parts"), processes = (List<String>) request.getAttribute("processes");
    String path = request.getContextPath() + "/MonthlyProductionResults";
    MonthlyReport previous = (MonthlyReport) request.getAttribute("previousReport");
    if (previous != null && previous.rows.isEmpty()) previous = null;
    String worker = Objects.toString(request.getAttribute("worker"), ""), machineFilter = Objects.toString(request.getAttribute("machine"), "");
    List<String> workers = (List<String>) request.getAttribute("workers"), machineOptions = (List<String>) request.getAttribute("machineOptions");
    Object notice = session.getAttribute("monthlyMessage"), savedError = session.getAttribute("monthlyError");
    session.removeAttribute("monthlyMessage"); session.removeAttribute("monthlyError");
%>
<!doctype html>
<html lang="ja">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>月次生産実績 | 滋賀工場</title>
<link rel="stylesheet" href="${pageContext.request.contextPath}/css/monthly-production.css?v=20261022-groups">
<link rel="stylesheet" href="${pageContext.request.contextPath}/css/monthly-workspace.css?v=20261022-groups">
<script defer src="${pageContext.request.contextPath}/js/monthly-production.js?v=20261022-groups">
</script>
</head>
<body class="workspace-layout">
<%-- すべてのﾅﾋﾞｹﾞｰｼｮﾝを実装済み画面･分析ｴﾘｱへ結ぶ。ﾛｸﾞｱｳﾄはﾄｰｸﾝ付きPOST。 --%>
<svg class="icon-definitions" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
<defs>
<symbol id="i-factory" viewBox="0 0 24 24">
<path d="M3 21V10l6 3V7l6 4V3h5v18Z"/>
<path d="M6 17h1m4 0h1m4 0h1"/>
</symbol>
<symbol id="i-grid" viewBox="0 0 24 24">
<rect x="3" y="3" width="7" height="7" rx="1"/>
<rect x="14" y="3" width="7" height="7" rx="1"/>
<rect x="3" y="14" width="7" height="7" rx="1"/>
<rect x="14" y="14" width="7" height="7" rx="1"/>
</symbol>
<symbol id="i-chart" viewBox="0 0 24 24">
<path d="M3 3v18h18M7 16v-5m5 5V6m5 10v-8"/>
</symbol>
<symbol id="i-check" viewBox="0 0 24 24">
<path d="m5 12 5 5L20 6"/>
</symbol>
<symbol id="i-cross" viewBox="0 0 24 24">
<path d="m6 6 12 12M18 6 6 18"/>
</symbol>
<symbol id="i-percent" viewBox="0 0 24 24">
<path d="m5 19 14-14"/>
<circle cx="7" cy="7" r="3"/>
<circle cx="17" cy="17" r="3"/>
</symbol>
<symbol id="i-coins" viewBox="0 0 24 24">
<ellipse cx="12" cy="5" rx="8" ry="3"/>
<path d="M4 5v5c0 4 16 4 16 0V5M4 10v5c0 4 16 4 16 0v-5M4 15v4c0 4 16 4 16 0v-4"/>
</symbol>
<symbol id="i-box" viewBox="0 0 24 24">
<path d="m3 7 9-5 9 5v10l-9 5-9-5Zm0 0 9 5 9-5M12 12v10M7 5l9 5"/>
</symbol>
<symbol id="i-search" viewBox="0 0 24 24">
<circle cx="10" cy="10" r="7"/>
<path d="m15 15 6 6"/>
</symbol>
<symbol id="i-download" viewBox="0 0 24 24">
<path d="M12 3v12m-5-5 5 5 5-5M4 15v6h16v-6"/>
</symbol>
<symbol id="i-settings" viewBox="0 0 24 24">
<path d="m10 3-1 3-3 1-3 3 2 3-1 3 3 3 3-1 3 3 3-2 3-1v-4l2-3-2-3-3 1-3-3Z"/>
<circle cx="12" cy="12" r="3"/>
</symbol>
<symbol id="i-user" viewBox="0 0 24 24">
<circle cx="12" cy="7" r="4"/>
<path d="M4 21v-3c0-7 16-7 16 0v3"/>
</symbol>
<symbol id="i-calendar" viewBox="0 0 24 24">
<rect x="3" y="5" width="18" height="16" rx="2"/>
<path d="M7 2v6m10-6v6M3 11h18m-13 4h2m4 0h2"/>
</symbol>
<symbol id="i-reset" viewBox="0 0 24 24">
<path d="M4 9a8 8 0 1 1 0 7M4 3v6h6"/>
</symbol>
<symbol id="i-clock" viewBox="0 0 24 24">
<circle cx="12" cy="12" r="9"/>
<path d="M12 6v6l4 3"/>
</symbol>
<symbol id="i-list" viewBox="0 0 24 24">
<path d="M8 5h13M8 12h13M8 19h13M3 5h1m-1 7h1m-1 7h1"/>
</symbol>
</defs>
</svg>
<aside id="sideNavigation" class="sidebar no-print">
<a class="brand" href="#dashboard"><%= icon("factory") %><span>製造DX<small>SHIGA FACTORY</small>
</span>
</a>
<div class="nav-caption">月次生産実績</div>
<nav aria-label="ﾒｲﾝﾒﾆｭｰ">
<a class="active" href="#overview" title="概要"><%= icon("grid") %><span>概要</span>
</a>
<a href="#analysis" title="不良分析"><%= icon("chart") %><span>不良分析</span>
</a>
<a href="#comparison" title="作業者･品番"><%= icon("user") %><span>作業者･品番</span>
</a>
<a href="#machineCharts" title="機械稼働"><%= icon("factory") %><span>機械稼働</span>
</a>
<a href="#detailAnalysis" title="実績明細"><%= icon("list") %><span>実績明細</span>
</a>
<a href="#reports" title="原本･日別帳票"><%= icon("list") %><span>原本･日別帳票</span>
</a>
<a href="#operating" title="稼働計算"><%= icon("clock") %><span>稼働計算</span>
</a>
<% if(user.isAdmin()) { %><a href="#settings" title="取込･稼働計画"><%= icon("settings") %><span>取込･稼働計画</span>
</a>
<a href="${pageContext.request.contextPath}/UserList" title="名前ﾏｽﾀ"><%= icon("user") %><span>名前ﾏｽﾀ</span>
</a><% } %>
</nav>
<button id="sidebarClose" class="sidebar-close" type="button">ﾒﾆｭｰを閉じる</button>
<div class="sidebar-bottom">
<span class="status-dot">
</span>月次実績ｼｽﾃﾑ<small>Ver 1.0.0 · SHIGA</small>
</div>
</aside>
<main id="dashboard">
<header class="page-header">
<div class="page-title">
<button id="sidebarToggle" type="button" class="sidebar-toggle" aria-controls="sideNavigation" aria-expanded="true" aria-label="左ﾒﾆｭｰを縮める">☰</button>
<h1>月次生産実績</h1>
<span>Monthly Production Performance</span>
</div>
<div class="header-tools">
<div class="month-picker"><%= icon("calendar") %><button type="button" id="previousMonth" aria-label="前の月">‹</button>
<input form="monthlySearch" id="month" name="month" type="month" min="2000-01" max="2099-12" required aria-label="対象月" value="<%= month %>">
<button type="button" id="nextMonth" aria-label="次の月">›</button>
</div>
<% if(user.isAdmin()) { %><a class="header-link" href="#settings"><%= icon("settings") %>設定</a><% } %>
<details class="account-menu">
<summary>
<span class="avatar"><%= icon("user") %></span>
<span><%= h(user.getName()) %><small><%= user.isAdmin() ? "管理者" : "閲覧ﾕｰｻﾞｰ" %></small>
</span>
<span>⌄</span>
</summary>
<form action="${pageContext.request.contextPath}/Logout" method="post">
<input type="hidden" name="csrf" value="<%= h(session.getAttribute("monthlyCsrf")) %>">
<button type="submit">ﾛｸﾞｱｳﾄ･ﾕｰｻﾞｰ切替</button>
</form>
</details>
</div>
</header>
<% if(notice!=null) { %><div class="notice" role="status"><%= h(notice) %></div><% } %>
<% if(savedError!=null) { %><div class="error" role="alert"><%= h(savedError) %></div><% } %>
<% if(request.getAttribute("error")!=null) { %><div class="error" role="alert"><%= h(request.getAttribute("error")) %></div><% } %>
<%-- 検索条件はﾘﾎﾞﾝとして開閉する。出力･印刷はﾘﾎﾞﾝを閉じても呼び出せる。 --%>
<div class="command-ribbon no-print">
<details id="searchRibbon">
<summary><%= icon("search") %><span>検索条件</span>
<small>ｸﾘｯｸで開閉</small>
</summary>
<%-- GET検索。作業者･機械を含む条件をKPI･明細･CSVへ同じ条件で渡す。 --%>
<form id="monthlySearch" class="filters panel no-print" action="<%= h(path) %>" method="get">
<%-- 所属区分は検索･CSV･前月比較へ共通で送信する。表示方式とは独立した条件。 --%>
<div class="filter-main">
<label>所属区分<select name="group" id="productionGroup">
    <option value="all" <%= selected(group,"all") %>>全区分（統合）</option>
    <option value="rubber" <%= selected(group,"rubber") %>>ｺﾞﾑG：成形G･仕上げ</option>
    <option value="resin" <%= selected(group,"resin") %>>樹脂G：成形･組立</option>
</select>
</label>
<label>取得元<select name="source" id="source">
<option value="all" <%= selected(source,"all") %>>全日報</option><% for(String[] entry:new String[][]{{"molding","成形"},{"moldingG","成形G"},{"finishing","仕上げ"},{"assembly","組立"}}) { %><option value="<%= entry[0] %>" <%= selected(source,entry[0]) %>><%= entry[1] %></option><% } %></select>
</label>
<label>工程<input name="process" id="process" list="processes" maxlength="100" placeholder="すべて" value="<%= h(request.getAttribute("process")) %>">
</label>
<label>品番<input name="part" id="part" list="parts" maxlength="100" placeholder="すべて" value="<%= h(request.getAttribute("part")) %>">
</label>
<label>作業者<input name="worker" id="worker" list="workers" maxlength="100" placeholder="すべて" value="<%= h(worker) %>">
</label>
<label>機械<select name="machine" id="machine">
<option value="">すべて</option><% if(machineOptions!=null) for(String item:machineOptions) { %><option <%= selected(machineFilter,item) %>><%= h(item) %></option><% } %></select>
</label>
<label class="period-filter">期間<span class="period-inputs">
<span><%= month.getMonthValue() %>月</span>
<input name="firstDay" id="firstDay" inputmode="numeric" maxlength="2" required aria-label="開始日" value="<%= request.getAttribute("firstDay") %>">
<span>日 ～</span>
<input name="lastDay" id="lastDay" inputmode="numeric" maxlength="2" required aria-label="終了日" value="<%= request.getAttribute("lastDay") %>">
<span>日</span>
</span>
</label>
</div>
<div class="filter-secondary">
<label>集計区分<select id="kind" name="kind"><% for(String label:List.of("工程実績","組立完成品","組立構成部品")) { %><option <%= selected(kind,label) %>><%= label %></option><% } %></select>
</label>
<div class="week-buttons">
<button type="button" data-week="0">月全体</button><% for(int w=1;w<=6;w++) { %><button type="button" data-week="<%= w %>">第<%= w %>週</button><% } %></div>
<small>品番･工程･作業者は完全一致</small>
<div class="filter-actions">
<button class="primary" type="submit"><%= icon("search") %>検索</button>
<button id="resetFilters" type="button"><%= icon("reset") %>ﾘｾｯﾄ</button>
</div>
</div>
<label>
<input type="checkbox" name="excludeSpecial" value="1" <%= Boolean.TRUE.equals(request.getAttribute("excludeSpecial")) ? "checked" : "" %>>分析から強制廃棄･捨てｼｮｯﾄ･検査ｻﾝﾌﾟﾙ破棄を除外（総KPI･明細は維持）</label>
<input type="hidden" name="defect" id="selectedDefect" value="<%= h(request.getAttribute("defect")) %>">
<% for(String listName:List.of("parts","processes","workers")) { List<String> items=(List<String>)request.getAttribute(listName); %><datalist id="<%= listName %>"><% if(items!=null) for(String item:items) { %><option value="<%= h(item) %>"><% } %></datalist><% } %></form>
</details>
<div class="ribbon-actions">
<button class="success" type="submit" form="monthlySearch" name="action" value="csv" <%= report==null ? "disabled" : "" %>><%= icon("download") %>CSV出力</button>
<button id="printReport" type="button">印刷</button>
<button id="resetLayout" type="button" title="表示と開閉状態を初期状態に戻す">表示を戻す</button>
</div>
</div>
<div class="display-mode no-print" role="group" aria-label="帳票の表示方式">
    <span>表示方式</span>
    <button type="button" data-display-mode="grouped" aria-pressed="true">ｸﾞﾙｰﾌﾟ分け版</button>
    <button type="button" data-display-mode="integrated" aria-pressed="false">統合版（一覧）</button>
    <strong><%= group.equals("rubber") ? "ｺﾞﾑG" : group.equals("resin") ? "樹脂G" : "全区分" %> ／ <%= h(kind) %></strong>
</div>
<div class="workspace-heading">
<div>
<span class="eyebrow">MONTHLY REPORT</span>
<h2 id="workspaceTitle" tabindex="-1">概要</h2>
</div>
<p id="workspaceDescription">月全体の生産状況と良品･不良の内訳を確認します。</p>
</div>
<div class="scope">
<span>
<span class="status-dot">
</span>滋賀工場 <b><%= h(kind) %></b> / <%= month %> / <%= request.getAttribute("firstDay") %>–<%= request.getAttribute("lastDay") %>日</span>
<span id="filterState" aria-live="polite">前月比：同じ条件･対応する日範囲</span>
</div>
<% if(report==null) { %><div class="empty panel"><%= icon("chart") %><h2>集計結果を取得できていません</h2>
<p>接続設定を確認して、もう一度検索してください。</p>
</div><% } else { %>
<% if(!report.warnings.isEmpty()) { %><details class="data-warnings">
<summary>確認事項 <b><%= report.warnings.size() %></b>
<span><%= h(report.warnings.get(0)) %></span>
</summary><% for(String message:report.warnings) { %><p><%= h(message) %></p><% } %></details><% } %>
<% if(report.rows.isEmpty()) { %><div class="notice">指定条件に一致する実績はありません。対象月･取得元･絞り込み条件を確認してください。</div><% } %>
<%-- 数量を読みやすい4列のKPIへ整理。未設定単価･完成品の不良情報･前月実績なしを0と混同させない。 --%>
<section id="overview" class="metric-group panel" data-workspace-view="overview">
<div class="panel-heading">
<h2>生産指標</h2>
</div>
<div class="kpi-grid" aria-label="生産指標">
<%
String[] kpiLabels={finished?"完成品出来高":"総生産数","良品数","総不良数","不良率","総不良ﾛｽ金額","工程内不良数","工程内不良率","工程内不良ﾛｽ金額"};
String[] kpiEnglish={"Total Production","Good Quantity","Total Defects","Defect Rate","Total Defect Loss","In-Process Defects","In-Process Defect Rate","In-Process Defect Loss"};
String[] kpiColors={"blue","green","red","blue","amber","purple","cyan","orange"};
String[] kpiIcons={"settings","check","cross","percent","coins","box","chart","coins"};
Double internalRate=report.total.good+report.internalBad==0 ? null : (double)report.internalBad/(report.total.good+report.internalBad);
Double previousInternal=previous==null||previous.total.good+previous.internalBad==0 ? null : (double)previous.internalBad/(previous.total.good+previous.internalBad);
BigDecimal[] values={value(report.total.produced()),value(report.total.good),finished?null:value(report.total.bad),finished?null:value(report.total.rate()),finished||report.total.priceMissing?null:report.total.loss,finished?null:value(report.internalBad),finished?null:value(internalRate),finished||report.internalPriceMissing?null:report.internalLoss};
BigDecimal[] previousValues=previous==null ? new BigDecimal[8] : new BigDecimal[]{value(previous.total.produced()),value(previous.total.good),finished?null:value(previous.total.bad),finished?null:value(previous.total.rate()),finished||previous.total.priceMissing?null:previous.total.loss,finished?null:value(previous.internalBad),finished?null:value(previousInternal),finished||previous.internalPriceMissing?null:previous.internalLoss};
for(int k=0;k<8;k++) { boolean percentage=k==3||k==6, money=k==4||k==7; %>
<article class="kpi-card <%= kpiColors[k] %> <%= k>=5 ? "secondary-kpi" : "" %>">
<span class="kpi-icon"><%= icon(kpiIcons[k]) %></span>
<div class="kpi-content">
<h2><%= kpiLabels[k] %></h2>
<p><%= kpiEnglish[k] %></p>
<div class="kpi-value"><%= values[k]==null ? (finished ? "—" : "未算出") : percentage ? rate(values[k].doubleValue()) : (money?"¥ ":"")+num(values[k]) %><% if(!percentage&&!money&&values[k]!=null) { %><small>個</small><% } %></div>
<div class="kpi-change"><%= change(values[k],previousValues[k],percentage,k>=2) %></div>
</div>
<span class="mini-bars" aria-hidden="true">
<i>
</i>
<i>
</i>
<i>
</i>
<i>
</i>
</span>
</article>
<% } %></div>
</section>

<section class="primary-charts overview-charts" id="overviewCharts" data-workspace-view="overview" aria-label="不良分析">
<article class="panel trend-panel">
<div class="panel-heading">
<h2 title="日別推移は月全日を表示します。淡色背景が検索期間です。">生産･不良推移 <small>Production & Defect Trend</small>
</h2>
<div class="chart-legend">
<span class="legend-total">総生産</span>
<span class="legend-good">良品</span>
<span class="legend-bad">不良</span>
<span class="legend-rate">不良率</span>
</div>
</div>
<svg id="dailyChart" class="chart" role="img" aria-label="日別の総生産･良品･不良数と不良率。詳細は日別数値一覧。" viewBox="0 0 720 190">
</svg>
</article>
<article class="panel composition-panel">
<div class="panel-heading">
<h2>良品 / 不良 構成 <small>Good vs Defect</small>
</h2>
</div>
<div class="composition">
<div class="donut-wrap">
<svg id="compositionChart" role="img" aria-label="良品と不良の構成比" data-good="<%= report.total.good %>" data-bad="<%= report.total.bad %>" data-finished="<%= finished %>" viewBox="0 0 180 180">
</svg>
<div class="donut-value">
<small><%= finished?"完成品出来高":"総生産数" %></small>
<strong><%= num(report.total.produced()) %></strong>
<small>個</small>
</div>
</div>
<div class="composition-legend">
<p>
<i class="swatch good">
</i>良品数<strong><%= num(report.total.good) %></strong>
<small><%= report.total.produced()==0?"—":rate((double)report.total.good/report.total.produced()) %></small>
</p>
<p>
<i class="swatch bad">
</i>不良数<strong><%= finished?"—":num(report.total.bad) %></strong>
<small><%= finished?"—":rate(report.total.rate()) %></small>
</p>
</div>
</div>
</article>
</section>
<section class="primary-charts defect-charts" id="analysis" data-workspace-view="defects" aria-label="不良分析">
<% for(boolean loss:new boolean[]{false,true}) { List<MonthlyReport.Totals> items=new ArrayList<>(report.defectTotals.values()); boolean missingLoss=loss&&items.stream().anyMatch(t->t.priceMissing); if(loss)items.sort(Comparator.comparing((MonthlyReport.Totals t)->t.loss).reversed());else items.sort(Comparator.comparingLong((MonthlyReport.Totals t)->t.bad).reversed()); %>
<article class="panel horizontal-panel <%= loss?"loss-chart":"defect-chart" %>">
<div class="panel-heading">
<h2><%= loss?"不良ﾛｽ金額":"不良項目" %> TOP10 <small><%= loss?"Defect Loss":"Defect Items" %></small>
</h2>
</div>
<% if(finished||missingLoss||items.isEmpty()) { %><div class="chart-empty"><%= finished?"構成部品の集計で確認できます":missingLoss?"単価未設定のため未算出":"不良実績なし" %></div><% } else { BigDecimal maximum=loss?items.get(0).loss:BigDecimal.valueOf(items.get(0).bad); for(MonthlyReport.Totals t:items.subList(0,Math.min(10,items.size()))) { double width=maximum.signum()==0?0:(loss?t.loss:BigDecimal.valueOf(t.bad)).divide(maximum,8,RoundingMode.HALF_UP).doubleValue()*100; %>
<button class="horizontal-row" type="button" data-defect="<%= h(t.label) %>" title="<%= h(names.getOrDefault(t.label,t.label)) %>の品番別内訳">
<span class="bar-label"><%= h(names.getOrDefault(t.label,t.label)) %></span>
<span class="bar-track">
<i style="width:<%= width %>%">
</i>
</span>
<b><%= loss?"¥ "+num(t.loss):num(t.bad) %></b>
</button><% } } %></article><% } %>
</section>
<section class="secondary-charts" id="comparison" data-workspace-view="comparison" aria-label="作業者･品番･機械比較">
<% for(boolean byWorker:new boolean[]{true,false}) { Map<String,MonthlyReport.Totals> buckets=byWorker?report.workers:report.parts; List<MonthlyReport.Totals> top=finished?List.<MonthlyReport.Totals>of():buckets.values().stream().filter(t->t.rate()!=null).sorted(Comparator.comparingDouble((MonthlyReport.Totals t)->t.rate()).reversed()).limit(10).toList(); %>
<article class="panel">
<div class="panel-heading">
<h2><%= byWorker?"作業者別":"品番別" %> 不良率 <small><%= byWorker?"Defect Rate by Operator":"Defect Rate by Part" %></small>
</h2>
<span class="panel-hint">上位10件</span>
</div>
<div class="vertical-chart" data-color="<%= byWorker?"blue":"green" %>" data-chart-title="<%= byWorker?"作業者別":"品番別" %>不良率">
<svg viewBox="0 0 530 125" role="img">
</svg>
<div class="chart-data" hidden><% for(MonthlyReport.Totals t:top) { %><span data-label="<%= h(t.label) %>" data-value="<%= t.rate()*100 %>" data-filter="<%= byWorker?"worker":"part" %>">
</span><% } %></div>
</div>
</article><% } %>
</section>
<section class="machine-charts" id="machineCharts" data-workspace-view="machines">
<article class="panel">
<div class="panel-heading">
<h2>機械別 稼働率 <small>Operation Rate</small>
</h2>
<a href="#machineDetails" class="panel-hint">月全体 / 全機械を見る ›</a>
</div>
<div class="vertical-chart" data-color="purple" data-chart-title="機械別月次稼働率">
<svg viewBox="0 0 530 125" role="img">
</svg>
<div class="chart-data" hidden><% for(MonthlyReport.Totals t:machines.subList(0,Math.min(10,machines.size()))) { MonthlyReferenceData.Plan plan=plans.get(t.label); %><span data-label="<%= h(t.label) %>" data-value="<%= plan==null||plan.minutes()==0||t.hoursMissing?"":t.hours.doubleValue()*60/plan.minutes()*100 %>">
</span><% } %></div>
</div>
</article>
</section>
<%-- 詳細は元日報単位。1行の機械時間を月次計画と割り算せず、月次稼働率は別表で示す。 --%>
<section class="panel details-panel" id="detailAnalysis" data-workspace-view="details">
<div class="panel-heading">
<h2>詳細分析 <small>Production Records</small>
</h2>
<div class="pagination no-print">
<span id="pageSummary" aria-live="polite">
</span>
<button type="button" id="previousPage" aria-label="前のﾍﾟｰｼﾞ">‹</button>
<span id="pageButtons">
</span>
<button type="button" id="nextPage" aria-label="次のﾍﾟｰｼﾞ">›</button>
<select id="pageSize" aria-label="表示件数">
<option value="10">10件</option>
<option value="25">25件</option>
<option value="50">50件</option>
</select>
</div>
</div>
<div class="table-scroll">
<table id="detailTable">
<thead>
<tr>
<th>No.</th>
<th>
<button data-sort="1">作業日 ↕</button>
</th>
<th>取得元</th>
<th>
<button data-sort="3">作業者 ↕</button>
</th>
<th>
<button data-sort="4">品番 ↕</button>
</th>
<th>工程</th>
<th>
<button data-sort="6" data-numeric="true">良品数 ↕</button>
</th>
<th>
<button data-sort="7" data-numeric="true">不良数 ↕</button>
</th>
<th>不良率</th>
<th>機械</th>
<th>機械時間(h)</th>
<th>不良ﾛｽ金額</th>
<th>備考</th>
</tr>
</thead>
<tbody>
<% int rowIndex=0; for(ProductionRecord r:report.rows) { long defectQty=r.defects.values().stream().mapToLong(Long::longValue).sum(); %><tr <%= rowIndex>=10?"hidden":"" %>>
<td><%= ++rowIndex %></td>
<td><%= r.date %></td>
<td><%= h(dao.MonthlyProductionDAO.SOURCES.get(r.source)) %></td>
<td><%= h(r.worker) %></td>
<td><%= h(r.part) %></td>
<td><%= h(r.process) %></td>
<td data-value="<%= r.good %>"><%= num(r.good) %></td>
<td data-value="<%= r.bad %>" class="bad-number"><%= finished?"—":num(r.bad) %></td>
<td class="rate-number"><%= finished?"—":rate(r.good+r.bad==0?null:(double)r.bad/(r.good+r.bad)) %></td>
<td><%= h(r.machine.isEmpty()?"—":r.machine) %></td>
<td><%= dec(r.machineHours) %></td>
<td><%= finished?"—":defectQty==0?"¥ 0":r.unitPrice==null?"未算出":"¥ "+num(r.unitPrice.multiply(BigDecimal.valueOf(defectQty))) %></td>
<td title="<%= h(r.remarks) %>"><%= h(r.remarks.isEmpty()?"—":r.remarks) %></td>
</tr><% } %>
</tbody>
</table><% if(report.rows.isEmpty()) { %><p class="chart-empty">表示できる明細はありません</p><% } %></div>
</section>
<div class="supplementary">
<details class="panel" id="machineDetails" data-workspace-view="machines">
<summary>機械別稼働時間･予定日数 <small>月全体 / 品番･工程･作業者･日範囲の絞込みは適用しません</small>
</summary>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>取得元 / 機械</th>
<th>実績(h)</th>
<th>計画(h)</th>
<th>稼働率</th>
<th>計画</th>
</tr>
</thead>
<tbody><% for(MonthlyReport.Totals t:machines) { MonthlyReferenceData.Plan plan=plans.get(t.label); String[] mk=t.label.split(" / ",2); %><tr>
<th><%= h(t.label) %></th>
<td><%= t.hoursMissing?"未算出":dec(t.hours) %></td>
<td><%= plan==null?"未設定":dec(BigDecimal.valueOf(plan.minutes()/60.0)) %></td>
<td><%= rate(plan==null||plan.minutes()==0||t.hoursMissing?null:t.hours.doubleValue()*60/plan.minutes()) %></td>
<td><% if(user.isAdmin()) { %><button class="edit-plan" type="button" data-source="<%= h(mk[0]) %>" data-machine="<%= h(mk[1]) %>" data-day="<%= plan==null?"":plan.dayDays() %>" data-night="<%= plan==null?"":plan.nightDays() %>">計画を編集</button><% } else { %>管理者が設定<% } %></td>
</tr><% } %></tbody>
</table>
</div>
</details>
<%-- 原本の48分類を16行×3ﾌﾞﾛｯｸで再現。不良名称を押すと上位5品番へ進む。 --%>
<details id="defectAnalysis" class="panel" data-workspace-view="defects">
<summary>不良分類一覧 <small>原本の48分類 / 項目を選択して品番別に分析</small>
</summary>
<div class="defect-columns"><% for (int block=0;block<3;block++) { %><table>
<thead>
<tr>
<th>ｺｰﾄﾞ / 不良項目</th>
<th>不良数</th>
<th>割合</th>
</tr>
</thead>
<tbody>
<% for (int offset=1;offset<=16;offset++) { String code=Integer.toString(1000+block*16+offset); long qty=report.defects.getOrDefault(code,0L); long denominator=names.keySet().stream().mapToLong(k -> report.defects.getOrDefault(k,0L)).sum(); %>
<tr class="<%= code.equals(request.getAttribute("defect")) ? "selected-defect" : "" %>" data-defect-code="<%= code %>" data-defect-qty="<%= finished ? 0 : qty %>">
<td>
<button class="defect-link" type="button" data-defect="<%= code %>">
<small><%= code %></small><%= h(names.get(code)) %></button>
</td>
<td><%= finished ? "—" : num(qty) %></td>
<td><%= finished ? "—" : rate(denominator == 0 ? null : (double)qty/denominator) %></td>
</tr>
<% } %></tbody>
</table><% } %></div>
<% for (Map.Entry<String,Long> entry : report.defects.entrySet()) if (!names.containsKey(entry.getKey())) { %><p class="warning">未登録の不良分類 <%= h(entry.getKey()) %>：<%= num(entry.getValue()) %> 個</p><% } %>
</details>
<%-- 強制不良5分類は通常48分類と別表示。列未導入･未入力･0件を区別する。 --%>
<details class="panel" id="forcedDefects" data-workspace-view="defects">
<summary>強制不良一覧 <small>通常不良のKPIへは加算しません</small>
</summary>
<% if (report.forcedSchemaMissing) { %><p class="warning">対象日報に強制不良の保存欄がないため、全体集計は未算出です。</p><% } %>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>ｺｰﾄﾞ / 不良項目</th>
<th>数量</th>
<th>ﾛｽ金額</th>
</tr>
</thead>
<tbody>
<% String[] forcedNames = {"成形条件","取出し機調整","金型の調整","成形機要因","立ち上げﾛｽ"};
for (int index = 0; index < forcedNames.length; index++) {
    String code = Integer.toString(2001 + index);
    MonthlyReport.Totals forced = report.forcedDefects.get(code);
    boolean missingForced = report.forcedSchemaMissing || report.missingForcedDefects.contains(code);
%><tr>
<th>
<button class="defect-link" type="button" data-defect="<%= code %>" <%= missingForced ? "disabled" : "" %>><%= code %> / <%= forcedNames[index] %></button>
</th>
<td><%= missingForced ? "未入力／未取得" : forced == null ? "該当なし" : num(forced.bad) %></td>
<td><%= missingForced || (forced != null && forced.priceMissing) ? "未算出" : forced == null ? "—" : num(forced.loss)+" 円" %></td>
</tr>
<% } %></tbody>
</table>
</div>
</details>
<details class="panel" id="defectFocus" data-workspace-view="defects" <%= Objects.toString(request.getAttribute("defect"),"").isEmpty()?"":"open" %>>
<summary>選択した不良の品番別分析 <small>不良率･ﾛｽ金額 上位5品番</small>
</summary>
<%-- 10月原本：選択項目の不良率順位。金額順位とは別に表示する。 --%>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>不良率順位</th>
<th>品番</th>
<th>選択不良数</th>
<th>選択不良率</th>
</tr>
</thead>
<tbody>
<% int selectedRank = 0; for (MonthlyReport.Totals selectedTotal : report.selectedDefectTopRates()) { %>
<tr>
<td><%= ++selectedRank %></td>
<th><%= h(selectedTotal.label) %></th>
<td><%= num(selectedTotal.bad) %></td>
<td><%= rate(report.selectedDefectRate(selectedTotal)) %></td>
</tr>
<% } if (selectedRank == 0) { %><tr>
<td colspan="4">該当なし</td>
</tr><% } %>
</tbody>
</table>
</div>
<p class="note">選択不良率＝選択項目の不良数÷（品番の良品数＋全不良数）</p>
<p class="selected-label"><%= h(names.getOrDefault(request.getAttribute("defect"), Objects.toString(request.getAttribute("defect"), "不良項目を選択してください"))) %></p>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>品番</th>
<th>不良数</th>
<th>不良ﾛｽ金額</th>
<th>数量加重平均単価</th>
</tr>
</thead>
<tbody>
<% boolean missingCost=report.defectParts.values().stream().anyMatch(t -> t.priceMissing); List<MonthlyReport.Totals> defectTop=missingCost ? List.<MonthlyReport.Totals>of() : report.defectParts.values().stream().sorted(Comparator.comparing((MonthlyReport.Totals t)->t.loss).reversed().thenComparing(t -> t.label)).limit(5).toList();
for(MonthlyReport.Totals t:defectTop) { %><tr>
<th><%= h(t.label) %></th>
<td><%= num(t.bad) %></td>
<td><%= num(t.loss) %> 円</td>
<td><%= t.bad == 0 ? "—" : dec(t.loss.divide(BigDecimal.valueOf(t.bad), 4, RoundingMode.HALF_UP)) %></td>
</tr><% } %>
<% if(defectTop.isEmpty()) { %><tr>
<td colspan="4" class="muted"><%= missingCost ? "単価未設定のため順位は未算出" : "該当なし" %></td>
</tr><% } %></tbody>
</table>
</div>
<p class="note">選択不良のﾛｽ合計：<%= finished ? "—" : missingCost ? "未算出" : num(report.defectParts.values().stream().map(t -> t.loss).reduce(BigDecimal.ZERO, BigDecimal::add)) + " 円" %>（全品番）</p>
<p class="note">現在の検索条件で集計。単価が不足する場合は金額順を確定しません。</p>
</details>
<details class="panel" id="reports" data-workspace-view="reports">
<summary>日別数値一覧 <small>日別ｸﾞﾗﾌの元ﾃﾞｰﾀ</small>
</summary>
<div class="table-scroll">
<table id="dailyValues" data-first="<%= request.getAttribute("firstDay") %>" data-last="<%= request.getAttribute("lastDay") %>">
<thead>
<tr>
<th>日</th><% for(Map.Entry<Integer,MonthlyReport.Totals> day:report.days.entrySet()) { %><th><%= day.getKey() %></th><% } %></tr>
</thead>
<tbody>
<tr>
<th>良品数</th><% for(MonthlyReport.Totals t:report.days.values()) { %><td data-good="<%= t.good %>"><%= num(t.good) %></td><% } %></tr>
<tr>
<th>不良数</th><% for(MonthlyReport.Totals t:report.days.values()) { %><td data-bad="<%= t.bad %>"><%= finished ? "—" : num(t.bad) %></td><% } %></tr>
<tr>
<th>不良率</th><% for(MonthlyReport.Totals t:report.days.values()) { %><td data-rate="<%= finished || t.rate()==null ? "" : t.rate()*100 %>"><%= finished ? "—" : rate(t.rate()) %></td><% } %></tr>
</tbody>
</table>
</div>
</details>
<details class="panel" id="partMatrix" data-workspace-view="reports">
<summary>品番別不良一覧</summary>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>ｺｰﾄﾞ / 不良項目</th><% for(String label:report.parts.keySet()) { %><th><%= h(label) %></th><% } %></tr>
</thead>
<tbody>
<% Map<String,Map<String,Long>> matrix=new LinkedHashMap<>(); for(ProductionRecord row:report.rows) for(Map.Entry<String,Long> entry:row.defects.entrySet()) matrix.computeIfAbsent(entry.getKey(), k -> new LinkedHashMap<>()).merge(row.part.isEmpty()?"未設定":row.part,entry.getValue(),Long::sum);
for(Map.Entry<String,String> entry:names.entrySet()) { %><tr>
<th><%= h(entry.getKey()+" / "+entry.getValue()) %></th><% for(String label:report.parts.keySet()) { %><td><%= finished ? "—" : num(matrix.getOrDefault(entry.getKey(),Collections.emptyMap()).getOrDefault(label,0L)) %></td><% } %></tr><% } %>
</tbody>
</table>
</div>
</details>
<%-- 原本2は作業者を横軸とする。既存の品番別一覧も残して用途を分ける。 --%>
<details class="panel" id="workerMatrix" data-workspace-view="reports">
<summary>作業者別不良一覧（原本2･通常不良全分類）</summary>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>ｺｰﾄﾞ / 不良項目</th>
<% for (String label : report.workers.keySet()) { %><th><%= h(label) %></th><% } %><th>合計</th>
<th>割合</th>
</tr>
</thead>
<tbody>
<% MonthlyReport rawWorkerReport = new MonthlyReportService().summarize(report.rows,month,1,month.lengthOfMonth(),"","",kind,"");
Map<String,Map<String,Long>> workerMatrix = new LinkedHashMap<>();
for (ProductionRecord row : report.rows) for (Map.Entry<String,Long> item : row.defects.entrySet()) {
    workerMatrix.computeIfAbsent(item.getKey(), k -> new LinkedHashMap<>()).merge(row.worker.isEmpty() ? "未設定" : row.worker, item.getValue(), Math::addExact);
}
for (Map.Entry<String,String> item : names.entrySet()) { long quantity = rawWorkerReport.defects.getOrDefault(item.getKey(),0L); %>
<tr>
<th><%= h(item.getKey()+" / "+item.getValue()) %></th>
<% for (String label : report.workers.keySet()) { %><td><%= finished ? "—" : num(workerMatrix.getOrDefault(item.getKey(), Collections.emptyMap()).getOrDefault(label,0L)) %></td><% } %>
<td><%= finished ? "—" : num(quantity) %></td>
<td><%= finished ? "—" : rate(report.detailBad == 0 ? null : (double)quantity/report.detailBad) %></td>
</tr>
<% } %>
<tr>
<th>不良合計</th><% for (MonthlyReport.Totals total : rawWorkerReport.workers.values()) { %><td><%= finished ? "—" : num(total.bad) %></td><% } %><td><%= finished ? "—" : num(report.total.bad) %></td>
<td>—</td>
</tr>
<tr>
<th>良品合計</th><% for (MonthlyReport.Totals total : rawWorkerReport.workers.values()) { %><td><%= num(total.good) %></td><% } %><td><%= num(report.total.good) %></td>
<td>—</td>
</tr>
<tr>
<th>不良率</th><% for (MonthlyReport.Totals total : rawWorkerReport.workers.values()) { %><td><%= finished ? "—" : rate(total.rate()) %></td><% } %><td><%= finished ? "—" : rate(report.total.rate()) %></td>
<td>—</td>
</tr>
</tbody>
</table>
</div>
</details>
</div><% } %>
<%-- 原本の補助ﾌｫｰﾑ。備考の製造日を優先する計算と、月次の機械稼働率を明確に区別する。 --%>
<details id="operating" data-workspace-view="operating" class="panel" <%= "operating".equals(request.getParameter("action")) ? "open" : "" %>>
<summary>正味稼働計算･日別可動率（成形）</summary>
<form action="<%= h(path) %>" method="get" class="filters no-print">
<input type="hidden" name="month" value="<%= month %>">
<input type="hidden" name="group" value="<%= h(group) %>">
<input type="hidden" name="source" value="<%= h(source) %>">
<input type="hidden" name="kind" value="<%= h(kind) %>">
<input type="hidden" name="action" value="operating">
<input type="hidden" name="worker" value="<%= h(worker) %>">
<input type="hidden" name="machine" value="<%= h(machineFilter) %>">
<input type="hidden" name="part" value="<%= h(request.getAttribute("part")) %>">
<input type="hidden" name="process" value="<%= h(request.getAttribute("process")) %>">
<input type="hidden" name="firstDay" value="<%= request.getAttribute("firstDay") %>">
<input type="hidden" name="lastDay" value="<%= request.getAttribute("lastDay") %>">
<label>製造日（日）<input name="opDay" inputmode="numeric" maxlength="2" required value="<%= h(request.getParameter("opDay")) %>">
</label>
<label>勤務区分<select name="opShift">
<option <%= selected(request.getParameter("opShift"),"日勤") %>>日勤</option>
<option <%= selected(request.getParameter("opShift"),"夜勤") %>>夜勤</option>
</select>
</label>
<label>品番<input name="opPart" list="parts" maxlength="100" required value="<%= h(request.getParameter("opPart")) %>">
</label>
<label>機械ｺｰﾄﾞ（任意）<input name="opMachine" maxlength="50" value="<%= h(request.getParameter("opMachine")) %>">
</label>
<label>作業者（任意）<input name="opWorker" maxlength="100" value="<%= h(request.getParameter("opWorker")) %>">
</label>
<button type="submit" class="primary">稼働計算</button>
</form>
<p class="note">対象：<%= month %>。備考に製造日があれば優先します。品番は空白･ﾊｲﾌﾝ･英字大小を吸収して照合。作業者･機械は完全一致です。日別可動率＝1個当たり計画時間×良品数÷稼働可能時間（日勤480分･夜勤540分）。未選択の機械は合算する原本仕様です。</p>
<% if(request.getAttribute("operatingError")!=null) { %><p class="warning"><%= h(request.getAttribute("operatingError")) %></p><% } %>
<% OperatingTimeService.Result operating=(OperatingTimeService.Result)request.getAttribute("operatingResult"); if(operating!=null) { %>
<div class="table-scroll">
<table>
<thead>
<tr>
<th>良品数</th>
<th>機械時間(h)</th>
<th>計画時間(分/個)</th>
<th>稼働可能時間(分)</th>
<th>可動率</th>
</tr>
</thead>
<tbody>
<tr>
<td><%= num(operating.good()) %></td>
<td><%= dec(operating.hours()) %></td>
<td><%= dec(operating.unitMinutes()) %></td>
<td><%= dec(operating.availableMinutes()) %></td>
<td><%= rate(operating.availability().doubleValue()) %></td>
</tr>
</tbody>
</table>
<table>
<thead>
<tr>
<th>理論生産数</th>
<th>不足数</th>
<th>理論回転数</th>
<th>良品基準回転数</th>
<th>回転数差</th>
<th>良品基準稼働率</th>
</tr>
</thead>
<tbody>
<tr>
<td><%= dec(operating.theoreticalQuantity()) %></td>
<td><%= dec(operating.shortfall()) %></td>
<td><%= dec(operating.theoreticalRotations()) %></td>
<td><%= dec(operating.goodRotations()) %></td>
<td><%= dec(operating.rotationDifference()) %></td>
<td><%= rate(operating.goodOperatingRate()==null ? null : operating.goodOperatingRate().doubleValue()) %></td>
</tr>
</tbody>
</table>
</div><% } %>
</details>

<%-- 管理者が年月を指定してAsuPlusと機械計画を保存する。CSRFﾄｰｸﾝはsessionと照合する。 --%>
<% if(user.isAdmin()) { %><details id="settings" data-workspace-view="settings" class="panel settings no-print">
<summary>AsuPlus取込･機械別稼働計画</summary>
<div class="settings-grid">
<form action="<%= h(path) %>" method="post" enctype="multipart/form-data" class="save-form">
<h3>AsuPlus CSV</h3>
<p>月単位で保存し、同月の再取込で置き換えます。UTF-8 / Shift-JIS対応、10MBまで。</p>
<input type="hidden" name="csrf" value="<%= h(session.getAttribute("monthlyCsrf")) %>">
<input type="hidden" name="action" value="upload">
<label>保存対象月<input type="month" name="month" value="<%= month %>" required>
</label>
<label>CSVﾌｧｲﾙ<input type="file" name="asuplus" accept=".csv" required>
</label>
<button type="submit" class="primary">CSVを取り込む</button>
</form>
<form id="planForm" action="<%= h(path) %>" method="post" class="save-form">
<h3>機械別の予定稼働日数</h3>
<p>未稼働の機械も登録できます。日数0は非稼働計画、空欄は保存できません。</p>
<input type="hidden" name="csrf" value="<%= h(session.getAttribute("monthlyCsrf")) %>">
<input type="hidden" name="action" value="plan">
<label>対象月<input type="month" name="month" value="<%= month %>" required>
</label>
<label>取得元<select name="planSource" id="planSource">
<option value="molding">成形</option>
<option value="moldingG">成形G</option>
</select>
</label>
<label>機械ｺｰﾄﾞ<input id="planMachine" name="machine" maxlength="50" required>
</label>
<label>日勤予定日数<input id="planDay" name="dayDays" inputmode="numeric" maxlength="2" required>
</label>
<label>夜勤予定日数<input id="planNight" name="nightDays" inputmode="numeric" maxlength="2" required>
</label>
<button type="submit" class="primary">この機械の計画を保存</button>
</form>
</div>
</details><% } %>
<footer>
<span>滋賀工場 · 月次生産実績</span>
<span>工程実績 / 組立完成品 / 構成部品は別集計 · QR実績は今後連携</span>
</footer>
</main>
</body>
</html>
