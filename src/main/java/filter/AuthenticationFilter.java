package filter;

import java.io.IOException;
import javax.servlet.*;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.*;
import model.User;
import util.SessionSecurity;

/** URLの直接指定も含めて認証・管理者権限を検証し、各Servletへ渡す。Tomcat9用。 */
@WebFilter(urlPatterns = {"/MonthlyProductionResults", "/UserList", "/UserForm", "/Logout"})
public class AuthenticationFilter implements Filter {
    @Override public void doFilter(ServletRequest input, ServletResponse output, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) input;
        HttpServletResponse response = (HttpServletResponse) output;
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        // ログアウト後に、ブラウザの戻る操作で認証済み画面を再利用させない。
        response.setHeader("Cache-Control", "no-store");
        User user = SessionSecurity.user(request);
        if (user == null) {
            response.sendRedirect(request.getContextPath() + "/Login?reason=expired");
            return;
        }
        String path = request.getServletPath();
        if ((path.equals("/UserList") || path.equals("/UserForm")) && !user.isAdmin()) {
            response.sendError(403, "名前マスタは管理者のみ利用できます。");
            return;
        }
        if (request.getMethod().equals("POST")) {
            try {
                if (!SessionSecurity.validToken(request, "monthlyCsrf")) {
                    response.sendError(403, "画面の有効期限が切れています。画面を開き直してください。");
                    return;
                }
            } catch (IllegalStateException e) {
                // multipartの容量超過はServlet到達前にも発生するため、明確なエラーにする。
                response.sendError(413, "送信容量の上限を超えています。CSVは10MB以下にしてください。");
                return;
            }
        }
        SessionSecurity.token(request.getSession(false), "monthlyCsrf");
        chain.doFilter(request, response);
    }
}
