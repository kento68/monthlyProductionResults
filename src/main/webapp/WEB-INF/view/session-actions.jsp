<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%-- 各保護画面からincludeする。別ユーザーへの切替はログアウト後に行う。 --%>
<link rel="stylesheet" href="${pageContext.request.contextPath}/css/session.css">
<nav class="session-actions no-print" aria-label="ログイン操作">
    <a href="${pageContext.request.contextPath}/MonthlyProductionResults">月次実績へ</a>
    <form action="${pageContext.request.contextPath}/Logout" method="post">
        <input type="hidden" name="csrf" value="${sessionScope.monthlyCsrf}">
        <button type="submit">ログアウト・ユーザー切替</button>
    </form>
</nav>
