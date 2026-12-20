package servlet;

import java.io.IOException;
import java.util.List;

import javax.servlet.RequestDispatcher;
import javax.servlet.ServletException;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.HttpSession;

import dao.UserDAO;
import model.User;
import model.UserInfo;
import util.FormValueNormalizer;

/*
 * 名前マスタ入力フォーム用Servlet。
 * 名前は登録前に正規化し、必須・使用可能文字・文字数・重複をサーバー側で検証する。
 */
@WebServlet("/UserForm")
public class UserForm extends HttpServlet {
    private static final long serialVersionUID = 1L;

    private static final int NAME_MAX_LENGTH = 30;
    private static final int USERID_MAX_LENGTH = 10;
    private static final int PIN_MAX_LENGTH = 4;
    private static final String NAME_PATTERN = "^[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}々〆ヶヵーA-Za-z ]+$";
    private static final String USERID_PATTERN = "^[A-Za-z0-9]+$";
    private static final String PIN_PATTERN = "^[0-9]+$";

    // DAOの接続状態を別リクエストと共有せず、同時操作時の混線を防止する。
    private UserDAO userDAO() { return new UserDAO(); }

    // ------------------------------------------------------------
    // 処理概要：URLまたはhidden項目のIDを数値へ変換する
    // 目的　　：URL直接変更や不正POSTでNumberFormatExceptionが発生することを防止する
    // 注意点　：不正値は0として扱い、新規登録または一覧戻しの判定に使用する
    // ------------------------------------------------------------
    private int parseId(String id) {
        if (id == null || id.trim().equals("")) {
            return 0;
        }

        try {
            return Integer.parseInt(id.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    // 名前項目は日本語を許可するため、共通正規化後に連続空白だけ半角1つへ統一する。
    private String normalizeName(String value) {
        return FormValueNormalizer.normalize(value).replaceAll("\\s+", " ");
    }

    // 名前は必須項目として扱い、画面表示に使えない文字や長すぎる値をDB登録前に止める。
    private boolean isValidName(String name) {
        return name != null
                && !name.equals("")
                && name.length() <= NAME_MAX_LENGTH
                && name.matches(NAME_PATTERN);
    }

    // ユーザーIDは任意入力を許可するが、入力された場合は半角英数字と最大桁数を守らせる。
    private boolean isValidUserid(String userid) {
        return userid != null
                && userid.length() <= USERID_MAX_LENGTH
                && (userid.equals("") || userid.matches(USERID_PATTERN));
    }

    // PINはログイン認証とCSV出力の作業者コードに使うため、半角数字4桁以内の必須項目として検証する。
    private boolean isValidPin(String pin) {
        return pin != null
                && !pin.equals("")
                && pin.length() <= PIN_MAX_LENGTH
                && pin.matches(PIN_PATTERN);
    }

    // フォーム再表示時に、既存ユーザー一覧とログインユーザーをJSPへ渡す。
    private void setCommonAttributes(HttpServletRequest request) {
        List<UserInfo> userlist = userDAO().findAll();
        request.setAttribute("userlist", userlist);

        HttpSession session = request.getSession();
        User loginUser = (User) session.getAttribute("loginUser");
        request.setAttribute("loginUser", loginUser);
    }

    private void forwardForm(
            HttpServletRequest request,
            HttpServletResponse response
    ) throws ServletException, IOException {

        RequestDispatcher rd = request.getRequestDispatcher("/WEB-INF/view/userform.jsp");
        rd.forward(request, response);
    }

    private void forwardFormWithError(
            HttpServletRequest request,
            HttpServletResponse response,
            UserInfo userinfo,
            String errorMessage
    ) throws ServletException, IOException {

        request.setAttribute("userinfo", userinfo);
        request.setAttribute("err", errorMessage);
        setCommonAttributes(request);
        forwardForm(request, response);
    }

    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        String action = request.getParameter("action");
        String id = request.getParameter("id");

        System.out.println("DEBUG  : doGetaction = " + action);

        if ("update".equals(action) && id != null && !id.isEmpty()) {
            int userId = parseId(id);
            if (userId <= 0) {
                HttpSession session = request.getSession();
                session.setAttribute("err", "編集対象を確認できませんでした。");
                response.sendRedirect(request.getContextPath() + "/UserList");
                return;
            }

            UserInfo userinfo = userDAO().findOne(userId);
            request.setAttribute("userinfo", userinfo);
            request.setAttribute("msg", "項目を編集してください。");
        }

        setCommonAttributes(request);
        forwardForm(request, response);
    }

    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        String id = request.getParameter("id");
        int userId = parseId(id);

        System.out.println("DEBUG  : doPostid = " + id);
        
        String userid = FormValueNormalizer.normalize(request.getParameter("userid"));
        String department = FormValueNormalizer.normalize(request.getParameter("department"));
        String name = normalizeName(request.getParameter("name"));
        String pin = FormValueNormalizer.normalize(request.getParameter("pin"));
        String authority = FormValueNormalizer.normalize(request.getParameter("authority"));
        String condition = FormValueNormalizer.normalize(request.getParameter("condition"));

        UserInfo inputUserinfo = userId > 0
                ? new UserInfo(userId, userid, department, name, pin, authority, condition)
                : new UserInfo(userid, department, name, pin, authority, condition);

        // ------------------------------------------------------------
        // 処理概要：ユーザーIDをSQL定義に合わせて検証する
        // 目的　　：新規登録時はDBトリガーの自動採番を使い、更新時は既存IDの空欄化を防止する
        // 注意点　：user_master.users.userid は varchar(10) UNIQUE のため10文字以内に制限する
        // ------------------------------------------------------------
        if (!isValidUserid(userid) || (userId > 0 && userid.equals(""))) {
            forwardFormWithError(
                    request,
                    response,
                    inputUserinfo,
                    "ユーザーIDは半角英数字" + USERID_MAX_LENGTH + "文字以内で入力してください。新規登録時は未入力なら自動採番されます。"
            );
            return;
        }

        if (!userid.equals("") && userDAO().existsUserid(userid, userId)) {
            forwardFormWithError(
                    request,
                    response,
                    inputUserinfo,
                    "同じユーザーIDが既に登録されています。別のユーザーIDを入力してください。"
            );
            return;
        }

        if (!isValidName(name)) {
            forwardFormWithError(
                    request,
                    response,
                    inputUserinfo,
                    "名前は必須です。漢字・ひらがな・カタカナ・半角英字・半角スペースのみ、"
                            + NAME_MAX_LENGTH + "文字以内で入力してください。"
            );
            return;
        }

        if (userDAO().existsName(name, userId)) {
            forwardFormWithError(
                    request,
                    response,
                    inputUserinfo,
                    "同じ名前が既に登録されています。表記を確認してください。"
            );
            return;
        }

        if (!isValidPin(pin)) {
            forwardFormWithError(
                    request,
                    response,
                    inputUserinfo,
                    "PINは必須です。半角数字" + PIN_MAX_LENGTH + "桁以内で入力してください。"
            );
            return;
        }

        if (department.equals("") || authority.equals("") || condition.equals("")) {
            forwardFormWithError(
                    request,
                    response,
                    inputUserinfo,
                    "部署、権限、権限状態は必須です。選択内容を確認してください。"
            );
            return;
        }

        HttpSession session = request.getSession();

        if (userId > 0) {
            System.out.println("DEBUG  : update userId = " + userId);
            userDAO().updateOne(inputUserinfo);
            session.setAttribute("msg", "1件更新しました。");
        } else {
            System.out.println("DEBUG  : insert user");
            userDAO().insertOne(inputUserinfo);
            session.setAttribute("msg", "1件登録しました。");
        }

        setCommonAttributes(request);

        RequestDispatcher rd = request.getRequestDispatcher("/WEB-INF/view/userlist.jsp");
        rd.forward(request, response);
    }
}
