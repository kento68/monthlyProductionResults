package util;

import java.util.UUID;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;
import model.User;

/** ログイン状態とフォームの送信元確認を共通化する。PINはセッションへ保存しない。 */
public final class SessionSecurity {
    private SessionSecurity() { }

    /** セッション期限切れ時に新しいセッションを勝手に作らず、未認証として返す。 */
    public static User user(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Object value = session == null ? null : session.getAttribute("loginUser");
        return value instanceof User ? (User) value : null;
    }

    /** セッションごとにトークンを発行する。同時に複数タブを開いても同じ値を使う。 */
    public static String token(HttpSession session, String key) {
        synchronized (session) {
            Object value = session.getAttribute(key);
            if (!(value instanceof String)) {
                value = UUID.randomUUID().toString();
                session.setAttribute(key, value);
            }
            return (String) value;
        }
    }

    /** null同士の一致で通過しないよう、既存トークンとPOST値の両方を確認する。 */
    public static boolean validToken(HttpServletRequest request, String key) {
        HttpSession session = request.getSession(false);
        Object expected = session == null ? null : session.getAttribute(key);
        return expected instanceof String && expected.equals(request.getParameter("csrf"));
    }
}
