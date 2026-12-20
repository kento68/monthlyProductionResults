<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" import="model.UserInfo,java.util.*"%>
<%!
    /**
     * ログイン画面に入力値を再表示するためのHTMLエスケープ処理。
     * JSPへ直接文字列を出力するため、画面崩れやHTML解釈を防止する。
     */
    private String escapeHtml(String value) {
        if (value == null) {
            return "";
        }
        return value
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
%>
<%
    // Login Servletから戻されたエラー表示、選択済みユーザー、プルダウン候補を受け取る
    String err = (String) request.getAttribute("err");
    String name = (String) request.getAttribute("name");
    List<UserInfo> loginUserList = (List<UserInfo>) request.getAttribute("loginUserList");
    // 候補はLogin Servletが取得する。表示JSPからDBへ直接接続しない。
    if (loginUserList == null) loginUserList = Collections.emptyList();
    String notice = (String) request.getAttribute("notice");

%>
<!DOCTYPE html>
<html lang="ja">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>ログイン | 滋賀工場 月次生産実績</title>
  <%-- 初期表示を速くするため、外部CDNのフォント読込は行わずローカルCSSのみ使用する --%>
  <%-- select追加後のCSSがブラウザキャッシュで古いまま残らないよう、ログイン画面だけ版数を付けて読み込む --%>
  <link rel="stylesheet" type="text/css" href="${pageContext.request.contextPath}/css/login.css?v=20260926_login">
</head>
<body>
    <%-- ログイン入力フォーム。送信先はTomcat9上のLogin Servlet。 --%>
    <div id="login">
      <h1>滋賀工場 月次生産実績</h1>
      <p class="login-guide">ユーザーを選択してログインしてください。</p>
      <% if (notice != null) { %><p class="login-notice" role="status"><%= escapeHtml(notice) %></p><% } %>
      <% if (err != null) { %>
        <%-- Login Servletで設定した認証エラー、必須チェックエラーを表示する --%>
        <div class="login-error" role="alert"><%= escapeHtml(err) %></div>
      <% } %>

      <form action="${pageContext.request.contextPath}/Login" method="post" name="form-login" id="loginForm">
        <%-- Login Servletがセッションと照合する。認証後はセッション自体を更新する。 --%>
        <input type="hidden" name="csrf" value="<%= escapeHtml((String) session.getAttribute("loginCsrf")) %>">
        <div class="login-field">
          <span class="fontawesome-user"></span>
          <%-- dailyAssemblyWorkと同じ思想で、ログイン対象ユーザーは手入力ではなく選択式にする --%>
          <select id="user" name="name" aria-label="ユーザー" autocomplete="username" required>
            <option value="">ユーザー名を選択</option>
            <option value="共通ユーザー" <%= "共通ユーザー".equals(name) ? "selected" : "" %>>共通ユーザー</option>
            <% for (UserInfo userinfo : loginUserList) { %>
              <option value="<%= escapeHtml(userinfo.getUserid()) %>"
                      <%= Objects.equals(userinfo.getUserid(), name) ? "selected" : "" %>>
                <%= escapeHtml(userinfo.getUserid()) %> <%= escapeHtml(userinfo.getName()) %>
              </option>
            <% } %>
          </select>
        </div>

        <div class="login-field">
          <span class="fontawesome-lock"></span>
          <input type="password" id="pass" placeholder="PIN（数字4桁以内）" name="pass" aria-label="PIN" inputmode="numeric" autocomplete="current-password">
        </div>

        <input type="submit" value="ログイン">
      </form>
      <p class="login-guide">共通ユーザーはPIN不要・閲覧専用です。<br>設定変更と名前マスタは管理者でログインしてください。</p>
    </div>

    <jsp:include page="/footer.jsp"/>

    <script src="${pageContext.request.contextPath}/js/login.js?v=20260926"></script>
</body>
</html>
