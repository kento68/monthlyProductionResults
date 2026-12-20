import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.SQLException;
import java.util.*;
import java.util.regex.*;
import javax.servlet.*;
import javax.servlet.http.*;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.*;
import dao.UserDAO;
import model.*;

/**
 * Tomcat9上でログイン・権限・CSRF・ログアウトを検証する独立テスト。
 * 認証DAOだけ固定データへ差し替え、本番DBに接続・更新しない。
 * --previewはブラウザ確認用。テストソースはWebアプリに配備しない。
 */
public class LoginFlowTest {
    private static boolean candidateFailure;
    private static int checks;
    private static String base;
    private static CookieManager cookies;
    private static HttpClient client;

    /** 有効ユーザー・無効ユーザー・接続失敗を再現するテスト専用DAO。 */
    static class FakeDAO extends UserDAO {
        @Override public List<UserInfo> findLoginCandidates() throws SQLException {
            if (candidateFailure) throw new SQLException("テスト用の接続失敗");
            return List.of(info("U001", "管理者"), info("U002", "作業者"));
        }
        @Override public UserInfo findByUseridAndPin(String id, String pin) throws SQLException {
            if (id.equals("DBFAIL")) throw new SQLException("テスト用の接続失敗");
            if (!pin.equals("0012")) return null;
            if (id.equals("U001")) return info(id, "管理者");
            if (id.equals("U002")) return info(id, "作業者");
            return null; // 無効ユーザーも返さないDB契約を再現する。
        }
        private UserInfo info(String id, String authority) {
            return new UserInfo(1, id, "検証", "検証用" + authority, "", authority, "有効");
        }
    }

    /** 本番の認証Servletをそのまま使い、DB取得のみ差し替える。 */
    static class TestLogin extends servlet.Login {
        @Override protected UserDAO createUserDAO() { return new FakeDAO(); }
    }

    static void freshClient() {
        cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        client = HttpClient.newBuilder().cookieHandler(cookies).followRedirects(HttpClient.Redirect.NEVER).build();
    }
    static HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }
    static HttpResponse<String> post(String path, String... pairs) throws Exception {
        StringJoiner form = new StringJoiner("&");
        for (int i = 0; i < pairs.length; i += 2)
            form.add(URLEncoder.encode(pairs[i], StandardCharsets.UTF_8) + "=" + URLEncoder.encode(pairs[i + 1], StandardCharsets.UTF_8));
        return client.send(HttpRequest.newBuilder(URI.create(base + path)).header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form.toString())).build(), HttpResponse.BodyHandlers.ofString());
    }
    static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++;
    }
    static String token(String html) {
        Matcher m = Pattern.compile("name=\"csrf\" value=\"([^\"]+)\"").matcher(html);
        if (!m.find()) throw new AssertionError("CSRFトークンがありません");
        return m.group(1);
    }
    static String sessionId() { return cookies.getCookieStore().getCookies().stream().filter(c -> c.getName().equals("JSESSIONID")).findFirst().orElseThrow().getValue(); }
    static String login(String id) throws Exception {
        String csrf = token(get("/Login").body());
        check(post("/Login", "csrf", csrf, "name", id, "pass", "0012").statusCode() == 302, "ログイン成功:" + id);
        return token(get("/MonthlyProductionResults").body());
    }

    public static void main(String[] args) throws Exception {
        boolean preview = Arrays.asList(args).contains("--preview");
        Tomcat tomcat = new Tomcat();
        tomcat.setBaseDir(Path.of("tmp/login-test-tomcat").toAbsolutePath().toString());
        tomcat.setPort(preview ? 18090 : 0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        var context = tomcat.addWebapp("/monthlyProductionResults", Path.of("src/main/webapp").toAbsolutePath().toString());
        context.setParentClassLoader(LoginFlowTest.class.getClassLoader());
        Tomcat.addServlet(context, "testLogin", new TestLogin()); context.addServletMappingDecoded("/Login", "testLogin");
        Tomcat.addServlet(context, "logout", new servlet.Logout()); context.addServletMappingDecoded("/Logout", "logout");
        Tomcat.addServlet(context, "master", new servlet.UserList()); context.addServletMappingDecoded("/UserList", "master");
        Tomcat.addServlet(context, "form", new HttpServlet() {
            @Override protected void service(HttpServletRequest req, HttpServletResponse res) throws IOException { res.getWriter().print("AUTHORIZED"); }
        }); context.addServletMappingDecoded("/UserForm", "form");
        // 月次DB取得は対象外。ログインしたセッションの値と共通ログアウトUIだけを検証する。
        Tomcat.addServlet(context, "monthly", new HttpServlet() {
            @Override protected void doGet(HttpServletRequest req, HttpServletResponse res) throws ServletException, IOException {
                res.setContentType("text/html;charset=UTF-8");
                User user = (User) req.getSession().getAttribute("loginUser");
                if ("expire".equals(req.getParameter("mode"))) { req.getSession().invalidate(); return; }
                if ("list".equals(req.getParameter("mode")) || "form".equals(req.getParameter("mode"))) {
                    req.setAttribute("userlist", List.of(new FakeDAO().info("U001", "管理者")));
                    req.getRequestDispatcher("/WEB-INF/view/user" + req.getParameter("mode") + ".jsp").forward(req, res); return;
                }
                res.getWriter().print("<!doctype html><html lang='ja'><head><meta charset='UTF-8'><title>ログイン検証</title></head><body><h1>ログイン確認用の画面です（実DB未使用）</h1>");
                res.getWriter().print("<p>" + user.getName() + ":" + user.getAuthority() + ":PIN=" + user.getPass() + ":timeout=" + req.getSession().getMaxInactiveInterval() + "</p>");
                req.getRequestDispatcher("/WEB-INF/view/session-actions.jsp").include(req, res);
                res.getWriter().print("</body></html>");
            }
        }); context.addServletMappingDecoded("/MonthlyProductionResults", "monthly");
        FilterDef def = new FilterDef(); def.setFilterName("auth"); def.setFilter(new filter.AuthenticationFilter()); context.addFilterDef(def);
        FilterMap map = new FilterMap(); map.setFilterName("auth");
        for (String path : List.of("/MonthlyProductionResults", "/UserList", "/UserForm", "/Logout")) map.addURLPattern(path);
        context.addFilterMap(map);
        try {
            tomcat.start(); base = "http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/monthlyProductionResults";
            if (preview) { System.out.println("PREVIEW_READY " + base + "/Login"); tomcat.getServer().await(); return; }
            freshClient();
            check(get("/UserList").statusCode() == 302, "未認証の一覧を拒否");
            check(post("/UserForm", "name", "test").statusCode() == 302, "未認証の登録を拒否");
            var page = get("/index.jsp");
            check(page.statusCode() == 200 && page.body().contains("検証用管理者"), "既存入口から候補表示");
            check(!page.body().contains("0012"), "画面にPINを出さない");
            String csrf = token(page.body()), before = sessionId();
            check(post("/Login", "name", "U001", "pass", "0012").statusCode() == 403, "ログインCSRF拒否");
            check(post("/Login", "csrf", csrf, "name", "U001", "pass", "12").statusCode() == 400, "先頭0を落としたPINは不一致");
            check(post("/Login", "csrf", csrf, "name", "DISABLED", "pass", "0012").statusCode() == 400, "無効ユーザー拒否");
            check(post("/Login", "csrf", csrf, "name", "U001", "pass", "12;3").statusCode() == 400, "不正文字を除去せず拒否");
            check(post("/Login", "csrf", csrf, "name", "　Ｕ００１　", "pass", "　００１２　").statusCode() == 302, "全角・空白・先頭0を正規化");
            check(!sessionId().equals(before), "認証後のセッション再作成");
            page = get("/MonthlyProductionResults"); String appToken = token(page.body());
            check(page.body().contains("管理者:PIN=:timeout=1800"), "PIN非保持・30分期限");
            check(get("/Login").statusCode() == 302, "ログイン済みは実績へ");
            check(get("/UserForm").statusCode() == 200, "管理者のマスタ画面許可");
            check(get("/UserList?action=delete&id=1").statusCode() == 405, "GET削除拒否");
            check(post("/UserForm", "csrf", "invalid").statusCode() == 403, "登録CSRF拒否");
            check(post("/UserForm", "csrf", appToken).statusCode() == 200, "正しい登録トークン通過");
            check(get("/MonthlyProductionResults?mode=list").statusCode() == 200, "名前マスタ一覧JSPコンパイル");
            check(get("/MonthlyProductionResults?mode=form").statusCode() == 200, "名前マスタフォームJSPコンパイル");
            check(get("/Logout").statusCode() == 405, "GETでログアウトしない");
            check(post("/Logout").statusCode() == 403, "ログアウトCSRF拒否");
            check(post("/Logout", "csrf", appToken).statusCode() == 302, "ログアウト成功");
            check(get("/UserForm").statusCode() == 302, "ログアウト後の再アクセス拒否");
            check(get("/Login?reason=logout").body().contains("ログアウトしました"), "ログアウト完了表示");
            freshClient(); appToken = login("U002");
            check(get("/UserList").statusCode() == 403, "作業者のマスタ一覧拒否");
            check(post("/UserForm", "csrf", appToken).statusCode() == 403, "作業者の登録拒否");
            get("/MonthlyProductionResults?mode=expire");
            check(get("/MonthlyProductionResults").statusCode() == 302, "期限切れセッションを拒否");
            freshClient(); csrf = token(get("/Login").body());
            check(post("/Login", "csrf", csrf, "name", "共通ユーザー").statusCode() == 302, "共通ユーザーPIN不要");
            check(get("/UserList").statusCode() == 403, "共通ユーザーは閲覧のみ");
            freshClient(); csrf = token(get("/Login").body());
            page = post("/Login", "csrf", csrf, "name", "DBFAIL", "pass", "0012");
            check(page.statusCode() == 503 && page.body().contains("ユーザーマスタへ接続できません"), "認証DB障害を明示");
            candidateFailure = true;
            check(get("/Login").statusCode() == 503, "候補取得障害を空一覧と区別");
            System.out.println("PASS: " + checks + " login / authorization checks (no database writes)");
        } finally { tomcat.stop(); tomcat.destroy(); }
    }
}
