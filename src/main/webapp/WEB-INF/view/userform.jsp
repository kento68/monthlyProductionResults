<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8" import="model.*,java.util.*"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<%@ page import="java.util.List" %>
<%@ page import="java.util.ArrayList" %>

<%-- 
    名前マスタ入力画面。
    部署・名前・PINを登録し、日報フォームの作業者プルダウン元データとして利用する。
--%>
<%
    // ==================================================
    // 名前マスタ：一覧取得
    // ==================================================
    List<UserInfo> userlist =
            (List<UserInfo>)request.getAttribute("userlist");

    if(userlist == null){
    	userlist = new ArrayList<UserInfo>();
    }

    UserInfo userinfo =
            (UserInfo)request.getAttribute("userinfo");

    String id = "";
    if(userinfo != null && userinfo.getId() > 0){
        id = String.valueOf(userinfo.getId());
    }
    
    String userid = userinfo == null ? "" : userinfo.getUserid();
    String department = userinfo == null ? "" : userinfo.getDepartment();
    String name = userinfo == null ? "" : userinfo.getName();
    String pin = userinfo == null ? "" : userinfo.getPin();
    String authority = userinfo == null ? "" : userinfo.getAuthority();
    String condition = userinfo == null ? "" : userinfo.getCondition();

    
    String err = (String) request.getAttribute("err");
    if (err == null) {
        err = (String) session.getAttribute("err");
    }
    String msg = (String) request.getAttribute("msg");

    if (msg == null) {
        msg = (String) session.getAttribute("msg");
    }

    session.removeAttribute("err");
    session.removeAttribute("msg");

    User loginUser = (User) session.getAttribute("loginUser");

    String searchKeyword = request.getParameter("searchKeyword");
    if(searchKeyword == null){
        searchKeyword = "";
    }
%>

<!DOCTYPE html>
<html lang="ja">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1, shrink-to-fit=no">

<!-- Bootstrap Icons（アイコンフォント）をCDNから読み込み -->
<!-- Bootstrap 4.0.0-beta のCSSをCDNから読み込み -->
<!-- アプリケーション固有のスタイルシート を読み込み（JSPのコンテキストパスを使用） -->
<link href="https://cdn.jsdelivr.net/npm/bootstrap-icons@1.11.3/font/bootstrap-icons.css" rel="stylesheet">
<link rel="stylesheet" href="https://maxcdn.bootstrapcdn.com/bootstrap/4.0.0-beta/css/bootstrap.min.css" integrity="sha384-/Y6pD6FV/Vv2HJnA6t+vslU6fwYXjCFtcEpHbNJ0lyAFsXTsjBbfaDjzALeQsN6M" crossorigin="anonymous">
<link rel="stylesheet" type="text/css" href="${pageContext.request.contextPath}/css/app-common.css?v=20260630_common">

<title>名前マスタ | 月次生産実績</title>
</head>
<body>
<%-- ログアウトは全画面共通のトークン付きPOST。既存フォームの外へ配置する。 --%>
<jsp:include page="/WEB-INF/view/session-actions.jsp"/>

<% if(err !=null){%>
<div class="alert alert-danger d-flex align-items-start" role="alert">
  <i class="bi bi-info-circle-fill custom-alert-icon"></i>　　
  <div class="custom-alert-text">
  <%=err %>
  </div>
</div>
<% } %>
<% if(msg != null) { %>
<div class="alert alert-success d-flex align-items-start" role="alert">
  <i class="bi bi-info-circle-fill custom-alert-icon"></i>　　
  <div class="custom-alert-text">
  <%=msg %>
  </div>
</div>
<% } %>

<div class="container-fluid list-page-container">

<form id="Form" action="<%= request.getContextPath() %>/UserForm" method="post" >
<input type="hidden" name="csrf" value="${sessionScope.monthlyCsrf}">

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
         画面タイトル
    ================================================== -->
    <h4 class="list-page-title">
        名前ﾏｽﾀ 新規入力ﾌｫｰﾑ
    </h4>

<!-- ==================================================
     ① 基本情報
================================================== -->
<fieldset class="form-frame">
  <legend>① 基本情報</legend>

  <div class="frame-note">
    部署・名前(担当者)の基本情報を入力します。
  </div>

  <div class="form-row">
    <div class="form-group col-sm-6">
      <label for="userid" id="userid_label"><b>ﾕｰｻﾞID:</b></label>
      <input type="text" class="form-control" id="userid" name="userid" value="<%=userid%>" maxlength="10" pattern="[A-Za-z0-9]*" placeholder="自動採番されます" disabled>
    </div>

    <div class="form-group col-sm-6">
 	<label for="department" class="required-label" id="department_label"><b>部署:</b></label>
 		<select class="form-control" name="department" value="<%=department%>" required>
 		<option  id="department_comment" value=''>部署を選択してください</option>
        <option value="滋賀事業所 検査・物流G">滋賀事業所 検査・物流G</option>	
        <option value="滋賀事業所 営業G">滋賀事業所 営業G</option>	
        <option value="滋賀事業所 品質管理G">滋賀事業所 品質管理G</option>	
        <option value="滋賀工場 樹脂製造G">滋賀工場 樹脂製造G</option>	
        <option value="滋賀工場 ゴム製造G">滋賀工場 ゴム製造G</option>	
        <option value="本社 技術センター">本社 技術センター</option>	
        <option value="管理者">管理者</option>	
    </select>
 </div>
  </div>

  <div class="form-row">
    <div class="form-group col-sm-6">
      <label for="name" class="required-label" id="name_label"><b>名前(担当者):</b></label>
      <input type="text" class="form-control" id="name" name="name" value="<%=name%>" maxlength="30" pattern="[一-龯々〆ヶヵぁ-んァ-ヶーA-Za-z ]+" placeholder="名前を入力してください" required>
    </div>
  </div>
  
  <div class="form-row">
    <div class="form-group col-sm-6">
 	<label for="pin" class="required-label" id="pin_label"><b>ﾊﾟｽﾜｰﾄﾞ(PIN):</b></label>
 	<input type="text" class="form-control" id="pin" name="pin" value="<%=pin%>" maxlength="4" pattern="[0-9]{1,4}" inputmode="numeric" placeholder="4桁以内のPINを入力してください" required>
 </div>
</div>

<div class="form-row">
 <div class="form-group col-sm-6">
 	<label for="authority" class="required-label" id="authority_label"><b>権限:</b></label>
 		<select class="form-control" name="authority" value="<%=authority%>" required>
 		<option  id="authority_comment" value=''>権限を選択してください</option>
        <option value="管理者">管理者</option>	
        <option value="承認者">承認者</option>	
        <option value="作業者">作業者</option>	
    </select>
 </div>
 
  <div class="form-group col-sm-6">
 	<label for="condition" class="required-label" id="condition_label"><b>権限状態:</b></label>
 		<select class="form-control" name="condition" value="<%=condition%>" required>
 		<option  id="authority_comment" value=''>権限状態を選択してください</option>
        <option value="有効">有効</option>	
        <option value="無効">無効</option>	
    </select>
 </div>
 </div>

</fieldset>

<!-- ==================================================
     ボタン
================================================== -->
<div class="button-area">

  <button type="submit" class="btn btn-primary custom-btn" id="registration" onclick="submitForm(event)">
    <%=id == null || id.equals("") ? "登録" : "更新"%>
  </button>

</div>

<% if(id != null && !id.equals("")) { %>
  <input type="hidden" name="id" value="<%=id%>">
<% } %>
 
<footer class="mt-5">
    <ul class="d-flex justify-content-between align-items-center">
        <li><a href="<%= request.getContextPath() %>/UserList">戻る</a></li>
    </ul>
	
</footer>
 
</form>

<script>

function normalizeFormValue(value) {
    // 入力値共通：全角英数字・全角スペース・危険文字を登録前に整える。
    // 目的：DB登録値の表記ゆれ、検索不一致、画面表示崩れを防ぐ。
    if (!value) {
        return "";
    }

    return value
        .replace(/[\uFF01-\uFF5E]/g, function(s) {
            return String.fromCharCode(s.charCodeAt(0) - 0xFEE0);
        })
        .replace(/\u3000/g, " ")
        .replace(/[<>]/g, "")
        .trim();
}

function normalizeNameValue(value) {
    // 名前項目は日本語を許可するが、姓名間などの連続空白は半角スペース1つに統一する。
    return normalizeFormValue(value).replace(/\s+/g, " ");
}

function normalizeFormInputs(form) {
    // 登録ボタン押下直前に、フォーム内の入力値をまとめて正規化する。
    // JavaScriptを通る通常操作では、ここがDB登録前の最終整形になる。
    const elements = form.querySelectorAll("input[type='text'], input[type='number'], textarea");

    elements.forEach(function(element) {
        if (element.id === "name") {
            element.value = normalizeNameValue(element.value);
        } else {
            element.value = normalizeFormValue(element.value);
        }
    });
}

document.addEventListener("DOMContentLoaded", function() {
    const form = document.getElementById("Form");
    if (!form) {
        return;
    }

    const elements = form.querySelectorAll("input[type='text'], input[type='number'], textarea");
    elements.forEach(function(element) {
        element.addEventListener("blur", function() {
            if (this.id === "name") {
                this.value = normalizeNameValue(this.value);
            } else {
                this.value = normalizeFormValue(this.value);
            }
        });
    });
    
    setValue("userid", "<%=userid%>");
    setValue("department", "<%=department%>");
    setValue("name", "<%=name%>");
    setValue("pin", "<%=pin%>");
    setValue("authority", "<%=authority%>");
    setValue("condition", "<%=condition%>");
});

function submitForm(event) {
    // 登録・更新ボタン処理。
    // HTML標準チェックの前に正規化し、画面側でもサーバー側と同じ入力ルールへ寄せる。
    event.preventDefault();

    const form = document.getElementById("Form");
    normalizeFormInputs(form);

    // disabled項目は送信されないため、送信前に解除する
    document.getElementById('userid').removeAttribute('disabled');
    
    if (!form.checkValidity()) {
        form.reportValidity();
        return;
    }

    form.submit();
}

function setValue(name, value) {
    // エラー時や更新画面表示時に、Servletから戻された値を入力欄へ再設定する。
    const element = document.getElementsByName(name)[0];
    if (element) {
        element.value = value ? value : "";
    }
}

const forms = document.getElementsByClassName("form-control");
const alerts = document.getElementsByClassName("alert");
for (let i = 0; i < forms.length; i++) {
    forms[i].addEventListener("focus", function() {
        for (let j = 0; j < alerts.length; j++) {
            alerts[j].style.display = "none";
        }
    });
}


function setMaxLengthLimit(elementId, maxLength, itemName) {
 // 入力中に最大文字数を超えた場合、超過分を切り捨てて現場入力ミスをその場で通知する。
 const element = document.getElementById(elementId);

 if (!element) {
     return;
 }

 element.addEventListener("input", function () {
     if (this.value.length > maxLength) {
         this.value = this.value.slice(0, maxLength);
         alert(itemName + "は最大" + maxLength + "文字まで入力できます。");
     }
 });
}

setMaxLengthLimit("userid", 10, "ﾕｰｻﾞID");
setMaxLengthLimit("pin", 4, "ﾊﾟｽﾜｰﾄﾞ(PIN)");


</script>
</body>
</html>
