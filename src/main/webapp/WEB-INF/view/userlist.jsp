<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8" import="model.*,java.util.*"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<%-- 
    名前マスタ一覧画面。
    名前マスタの検索、更新、削除、CSV出力を行う。
--%>
<%
    /* ==================================================
       1. 名前マスタ：一覧データ取得
       --------------------------------------------------
       UserList Servlet 側で
       request.setAttribute("userlist", userlist);
       されている一覧データを受け取る。
    ================================================== */
    List<UserInfo> userlist =
            (List<UserInfo>) request.getAttribute("userlist");

    if (userlist == null) {
        userlist = new ArrayList<UserInfo>();
    }


    /* ==================================================
       2. 編集対象取得
       --------------------------------------------------
       通常の一覧表示では基本的に使用しないが、
       他画面との共通性を考えて残している。
    ================================================== */
    UserInfo userinfo =
            (UserInfo) request.getAttribute("userinfo");

    String id = "";

    if (userinfo != null && userinfo.getId() > 0) {
        id = String.valueOf(userinfo.getId());
    }

    String userid = userinfo == null ? "" : userinfo.getUserid();
    String department = userinfo == null ? "" : userinfo.getDepartment();
    String name = userinfo == null ? "" : userinfo.getName();
    String pin = userinfo == null ? "" : userinfo.getPin();
    String authority = userinfo == null ? "" : userinfo.getAuthority();
    String condition = userinfo == null ? "" : userinfo.getCondition();


    /* ==================================================
       3. メッセージ取得
       --------------------------------------------------
       登録・更新・削除後のメッセージを表示する。
       msg は request または session から取得する。
       表示後は session の msg / err を削除する。
    ================================================== */
    String err = (String) session.getAttribute("err");

    String msg = (String) request.getAttribute("msg");

    if (msg == null) {
        msg = (String) session.getAttribute("msg");
    }

    session.removeAttribute("err");
    session.removeAttribute("msg");


    /* ==================================================
       4. ログインユーザー取得
       --------------------------------------------------
       ヘッダー表示、および削除ボタン表示制御に使用する。
    ================================================== */
    User loginUser = (User) session.getAttribute("loginUser");
    boolean isAdmin = loginUser != null && "管理者".equals(loginUser.getAuthority());


    /* ==================================================
       5. 検索キーワード取得
       --------------------------------------------------
       検索後も検索欄に入力値を残すために使用する。
    ================================================== */
    String searchKeyword = request.getParameter("searchKeyword");

    if (searchKeyword == null) {
        searchKeyword = "";
    }
%>

<!DOCTYPE html>
<html lang="ja">
<head>
<meta charset="UTF-8">

<!-- ==================================================
     画面幅対応
================================================== -->
<meta name="viewport" content="width=device-width, initial-scale=1, shrink-to-fit=no">

<!-- ==================================================
     Bootstrap Icons
================================================== -->
<link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.css" rel="stylesheet">

<!-- ==================================================
     Bootstrap CSS
================================================== -->
<link rel="stylesheet"
      href="https://maxcdn.bootstrapcdn.com/bootstrap/4.0.0-beta/css/bootstrap.min.css"
      integrity="sha384-/Y6pD6FV/Vv2HJnA6t+vslU6fwYXjCFtcEpHbNJ0lyAFsXTsjBbfaDjzALeQsN6M"
      crossorigin="anonymous">

<!-- ==================================================
     一覧画面共通CSS
     --------------------------------------------------
     他のリスト画面と共通で使用するCSS。
================================================== -->
<link rel="stylesheet" type="text/css"
      href="${pageContext.request.contextPath}/css/app-common.css?v=20260630_common">

<title>名前マスタ | 月次生産実績</title>
</head>

<body>
<%-- ログアウトは全画面共通のトークン付きPOST。既存フォームの外へ配置する。 --%>
<jsp:include page="/WEB-INF/view/session-actions.jsp"/>

<!-- ==================================================
     ヘッダー
     --------------------------------------------------
     固定ヘッダー。
     ログイン中ユーザー名を右側に表示する。
================================================== -->

<header>
	<ul> 
	    <!-- loginUser分岐処理 -->
    	<% if(loginUser != null) {%>
    	<li class="contact"><c:out value="${loginUser.name}"/>:ﾛｸﾞｲﾝ中</li>
    	<% } else { %>
    	<li class="contact"><c:out value="localuser"/>:ﾛｸﾞｲﾝ中</li>
    	<% } %>
	</ul>
</header>


<!-- ==================================================
     メインコンテナ
================================================== -->
<div class="container-fluid list-page-container">

    <!-- ==================================================
         メッセージ表示：エラー
    ================================================== -->
    <% if (err != null) { %>
        <div class="alert alert-danger d-flex align-items-start" role="alert">
            <i class="bi bi-info-circle-fill custom-alert-icon"></i>
            <div class="custom-alert-text">
                <%= err %>
            </div>
        </div>
    <% } %>


    <!-- ==================================================
         メッセージ表示：通常メッセージ
    ================================================== -->
    <% if (msg != null) { %>
        <div class="alert alert-success d-flex align-items-start" role="alert">
            <i class="bi bi-info-circle-fill custom-alert-icon"></i>
            <div class="custom-alert-text">
                <%= msg %>
            </div>
        </div>
    <% } %>


    <!-- ==================================================
         画面タイトル
    ================================================== -->
    <h4 class="list-page-title">
        名前ﾏｽﾀ一覧
    </h4>


    <!-- ==================================================
         検索エリア
         --------------------------------------------------
         検索処理は UserList Servlet に送信する。
         既存のUserListが doPost で検索処理をしている想定のため、
         method="post" にしている。
    ================================================== -->
    <div class="search-area">

        <form action="<%= request.getContextPath() %>/UserList"
              method="post">
        <input type="hidden" name="csrf" value="${sessionScope.monthlyCsrf}">

            <input type="hidden" name="action" value="searchKeyword">

            <input type="text"
                   id="searchInput"
                   name="searchKeyword"
                   class="form-control search-input"
                   value="<%= searchKeyword %>"
                   placeholder="ﾕｰｻﾞID・部署・作業者・PIN・権限・状態で検索">

            <button type="submit"
                    class="btn btn-primary search-btn">
                <i class="bi bi-search"></i>
                検索
            </button>

        </form>

    </div>


    <!-- ==================================================
         一覧操作・テーブルフォーム
         --------------------------------------------------
         新規作成、単体削除、選択削除などの操作を行う。
         削除系はPOST送信に統一する。
    ================================================== -->
    <form action="<%= request.getContextPath() %>/UserList"
          method="post">
        <input type="hidden" name="csrf" value="${sessionScope.monthlyCsrf}">

        <!-- ==================================================
             操作ボタンエリア
             --------------------------------------------------
             app-common.css の .list-button-area を使用。
             ボタンを横並びで高さを揃える。
        ================================================== -->
        <div class="list-button-area">

            <!-- 新規作成 -->
            <% if (isAdmin) { %>
                <button type="button"
                        class="btn btn-info list-action-btn"
                        onclick="location.href='<%= request.getContextPath() %>/UserForm'">
                    <i class="bi bi-plus-circle"></i>
                    新規作成
                </button>
            <% } %>

            <!-- 一覧更新 -->
            <button type="button"
                    class="btn btn-secondary list-action-btn"
                    onclick="location.href='<%= request.getContextPath() %>/UserList'">
                <i class="bi bi-arrow-clockwise"></i>
                一覧更新
            </button>

            <!-- 選択項目CSV -->
            <% if (isAdmin) { %>
                <button type="submit"
                        name="action"
                        value="downloadSelected"
                        class="btn btn-success list-action-btn"
                        onclick="return confirmAndDisableSelected();">
                    <i class="bi bi-filetype-csv"></i>
                    選択項目 CSV
                </button>
            <% } %>

            <!-- 選択項目削除 -->
            <% if (isAdmin) { %>
                <button type="submit"
                        name="action"
                        value="deleteSelected"
                        class="btn btn-danger list-action-btn"
                        onclick="return confirmSelectedDelete();">
                    <i class="bi bi-trash"></i>
                    選択項目 削除
                </button>
            <% } %>

        </div>


        <!-- ==================================================
             名前マスタ一覧テーブル
        ================================================== -->
        <% if (userlist != null && !userlist.isEmpty()) { %>

            <div class="list-table-wrap">

                <table class="table table-bordered list-table">

                    <thead>
                        <tr>
                            <!-- 全選択チェック -->
                            <th class="check-cell">
                                <input type="checkbox"
                                       id="selectAll"
                                       onclick="toggleSelectAll(this)">
                            </th>
                            
                            <th>ﾕｰｻﾞID</th>
                            <th>部署</th>
                            <th>作業者</th>
                            <th>PIN</th>
                            <th>権限</th>
                            <th>状態</th>
                            <th class="operation-cell">操作</th>
                        </tr>
                    </thead>

                    <tbody>

                        <%
                            /* ==================================================
                               一覧データ表示
                               --------------------------------------------------
                               userlist の件数分、行を作成する。
                            ================================================== */
                            for (UserInfo w : userlist) {
                        %>

                            <tr>

                                <!-- ==================================================
                                     チェックボックス
                                     --------------------------------------------------
                                     選択削除時に selectedIds として送信する。
                                ================================================== -->
                                <td class="select-cell">
                                    <input type="checkbox"
                                           name="selectedIds"
                                           value="<%= w.getId() %>">
                                </td>


                                <!-- ==================================================
                                     名前マスタ情報
                                ================================================== -->
                                <td><%= w.getUserid() %></td>
                                <td><%= w.getDepartment() %></td>
                                <td><%= w.getName() %></td>
                                <td><%= w.getPin() %></td>
                                <td><%= w.getAuthority() %></td>
                                <td><%= w.getCondition() %></td>


                                <!-- ==================================================
                                     操作ボタン
                                     --------------------------------------------------
                                     更新：
                                       UserFormへGET遷移し、idを渡す。
                                     
                                     削除：
                                       UserListへPOST送信する。
                                       JavaScriptで hidden の deleteId に対象IDをセットする。
                                ================================================== -->
                                <td class="operation-cell">

                                    <!-- 更新ボタン -->
                                    <% if (isAdmin) { %>
                                        <a href="<%= request.getContextPath() %>/UserForm?action=update&id=<%= w.getId() %>"
                                           class="btn btn-primary btn-sm">
                                            <i class="bi bi-pencil-square"></i>
                                            更新
                                        </a>
                                    <% } %>

                                    <!-- 削除ボタン -->
                                    <% if (isAdmin) { %>
                                            <button type="submit" name="action" value="delete" formnovalidate
                                               id="deleteBtn_<%= w.getId() %>"
                                               class="btn btn-danger btn-sm"
                                               onclick="if (!confirm('削除してよろしいですか？')) return false; this.form.elements.id.value='<%= w.getId() %>'; return true;">
                                                <i class="bi bi-filetype-csv"></i>
                                                削除
                                            </button>
                                    <% } %>
                                    
                                    <!-- ==================================================
                                         CSVダウンロード
                                    ================================================== -->
                                    <% if (isAdmin) { %>
                                            <button type="submit" name="action" value="download" formnovalidate
                                               id="downloadBtn_<%= w.getId() %>"
                                               class="btn btn-success btn-sm"
                                               onclick="if (!confirm('ダウンロードしてよろしいですか？')) return false; this.form.elements.id.value='<%= w.getId() %>'; return true;">
                                                <i class="bi bi-filetype-csv"></i>
                                                CSV
                                            </button>

                                    <% } %>

                                </td>

                            </tr>

                        <%
                            }
                        %>

                    </tbody>

                </table>

            </div>

        <% } else { %>

            <!-- ==================================================
                 データなし表示
            ================================================== -->
            <div class="no-data-message">
                表示する名前ﾏｽﾀがありません。
            </div>

        <% } %>


        <!-- ==================================================
             単体削除用 hidden
             --------------------------------------------------
             行内の削除ボタンを押したときに、
             JavaScriptでここへ削除対象IDをセットする。
        ================================================== -->
        <input type="hidden" id="deleteId" name="id" value="">

    </form>

</div>


<!-- ==================================================
     フッター
================================================== -->
<footer>
    <ul class="d-flex justify-content-between align-items-center">
        <li>
            <a href="<%= request.getContextPath() %>/MonthlyProductionResults">
                戻る
            </a>
        </li>
    </ul>
</footer>


<script>
/* ==================================================
1. アラート非表示処理
--------------------------------------------------
入力欄にフォーカスしたら、表示中のメッセージを非表示にする。
================================================== */
const forms = document.getElementsByClassName("form-control");
const alerts = document.getElementsByClassName("alert");

for (let i = 0; i < forms.length; i++) {
 forms[i].addEventListener("focus", () => {
     for (let j = 0; j < alerts.length; j++) {
         alerts[j].style.display = "none";
     }
 });
}


/* ==================================================
2. CSVダウンロード確認
--------------------------------------------------
行単位のCSVボタン押下時に確認する。
OKの場合は、見た目を無効化状態に変更し、
sessionStorage に状態を保存する。
================================================== */
function confirmDownload(message, id) {

 const confirmed = confirm(message);

 if (!confirmed) {
     return false;
 }

 const downloadBtn = document.getElementById("downloadBtn_" + id);

 if (downloadBtn) {
     downloadBtn.classList.add("disabled");
     downloadBtn.classList.remove("btn-success");
     downloadBtn.classList.add("btn-dark");
     downloadBtn.style.backgroundColor = "black";
 }

 sessionStorage.setItem("downloadBtnDisabled_" + id, "true");

 return true;
}


/* ==================================================
3. 全選択 / 全解除
--------------------------------------------------
ヘッダーのチェックボックスを押すと、
一覧内の selectedIds を全選択・全解除する。
================================================== */
function toggleSelectAll(source) {

 const checkboxes = document.getElementsByName("selectedIds");

 for (let i = 0; i < checkboxes.length; i++) {
     checkboxes[i].checked = source.checked;
 }
}


/* ==================================================
4. 選択項目削除チェック
--------------------------------------------------
選択項目削除ボタンを押した際、
1件も選択されていない場合は送信を止める。
================================================== */
function confirmSelectedDelete() {

 const checkedItems =
         document.querySelectorAll("input[name='selectedIds']:checked");

 if (checkedItems.length === 0) {
     alert("削除する項目を選択してください。");
     return false;
 }

 return confirm("選択した項目を削除してよろしいですか？");
}


/* ==================================================
5. 選択項目CSV確認
--------------------------------------------------
選択項目CSVボタンを押した際、
1件も選択されていない場合は送信を止める。
選択された行のCSVボタンも見た目上は無効化する。
================================================== */
function confirmAndDisableSelected() {

 const checkedItems =
         document.querySelectorAll("input[name='selectedIds']:checked");

 if (checkedItems.length === 0) {
     alert("CSV出力する項目を選択してください。");
     return false;
 }

 const confirmed =
         confirm("選択した項目をダウンロードしてよろしいですか？");

 if (!confirmed) {
     return false;
 }

 checkedItems.forEach(function(checkbox) {

     const id = checkbox.value;
     const downloadBtn = document.getElementById("downloadBtn_" + id);

     if (downloadBtn) {
         downloadBtn.classList.add("disabled");
         downloadBtn.classList.remove("btn-success");
         downloadBtn.classList.add("btn-dark");
         downloadBtn.style.backgroundColor = "black";

         sessionStorage.setItem("downloadBtnDisabled_" + id, "true");
     }
 });

 return true;
}

</script>

</body>
</html>
