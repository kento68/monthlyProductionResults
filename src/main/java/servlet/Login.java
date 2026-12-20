package servlet;

import dao.UserDAO;
import model.User;
import model.UserInfo;
import util.MonthlyInput;
import util.SessionSecurity;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Collections;
import javax.naming.NamingException;
import javax.servlet.*;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.*;

/** 既存index.jspのLogin送信先。認証後は月次画面へ進む。Tomcat9のjavax.servletを使用する。 */
@WebServlet("/Login")
public class Login extends HttpServlet {
    private static final long serialVersionUID = 1L;
    @Override protected void doGet(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        response.setHeader("Cache-Control", "no-store");
        if (SessionSecurity.user(request) != null) {
            response.sendRedirect(request.getContextPath() + "/MonthlyProductionResults");
            return;
        }
        if ("expired".equals(request.getParameter("reason"))) request.setAttribute("notice", "ログインしてください。一定時間操作がない場合は再ログインが必要です。");
        if ("logout".equals(request.getParameter("reason"))) request.setAttribute("notice", "ログアウトしました。");
        showLogin(request, response, true);
    }
    /** 入力をサーバーでも検証し、有効ユーザーだけsessionへ保持する。PIN自体はsessionへ保存しない。 */
    @Override protected void doPost(HttpServletRequest request, HttpServletResponse response) throws ServletException, IOException {
        request.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        if (SessionSecurity.user(request) != null) {
            response.sendRedirect(request.getContextPath() + "/MonthlyProductionResults");
            return;
        }
        if (!SessionSecurity.validToken(request, "loginCsrf")) {
            response.setStatus(403);
            request.setAttribute("err", "ログイン画面の有効期限が切れています。ユーザーを選択して、もう一度ログインしてください。");
            showLogin(request, response, true);
            return;
        }
        try {
            String id = MonthlyInput.text(request.getParameter("name"), 100), pin = MonthlyInput.text(request.getParameter("pass"), 4);
            User user;
            if (id.equals("共通ﾕｰｻﾞｰ")) user = new User("共通ユーザー", "", "作業者");
            else {
                if (!id.matches("[A-Za-z0-9]{1,10}") || !pin.matches("[0-9]{1,4}")) throw new IllegalArgumentException("ユーザーを選択し、PINを入力してください。");
                UserInfo info = createUserDAO().findByUseridAndPin(id, pin);
                if (info == null) throw new IllegalArgumentException("ログイン情報を確認してください。");
                user = new User(info.getName(), "", info.getAuthority());
            }
            HttpSession old = request.getSession(false); if (old != null) old.invalidate();
            HttpSession session = request.getSession(true);
            session.setMaxInactiveInterval(30 * 60);
            session.setAttribute("loginUser", user);
            SessionSecurity.token(session, "monthlyCsrf");
            response.sendRedirect(request.getContextPath() + "/MonthlyProductionResults");
        } catch (IllegalArgumentException e) {
            response.setStatus(400);
            request.setAttribute("err", e.getMessage()); request.setAttribute("name", request.getParameter("name"));
            showLogin(request, response, true);
        } catch (SQLException | NamingException e) {
            getServletContext().log("ログイン認証のDB接続に失敗しました。", e);
            response.setStatus(503);
            request.setAttribute("err", "ユーザーマスタへ接続できません。接続設定を確認して再読み込みしてください。");
            // 接続失敗直後に候補取得で同じ接続待ちを繰り返さない。
            showLogin(request, response, false);
        }
    }

    /** JSPは表示に専念させ、候補取得失敗と有効ユーザー0件を区別する。 */
    private void showLogin(HttpServletRequest request, HttpServletResponse response, boolean loadCandidates)
            throws ServletException, IOException {
        SessionSecurity.token(request.getSession(true), "loginCsrf");
        request.setAttribute("loginUserList", Collections.emptyList());
        if (loadCandidates) {
            try { request.setAttribute("loginUserList", createUserDAO().findLoginCandidates()); }
            catch (SQLException | NamingException e) {
                getServletContext().log("ログイン候補の取得に失敗しました。", e);
                response.setStatus(503);
                request.setAttribute("err", "ユーザーマスタへ接続できません。接続設定を確認して再読み込みしてください。");
            }
        }
        request.getRequestDispatcher("/WEB-INF/view/login.jsp").forward(request, response);
    }

    /** 接続状態を持つDAOを要求ごとに生成し、同時ログインで共有しない。 */
    protected UserDAO createUserDAO() { return new UserDAO(); }
}
