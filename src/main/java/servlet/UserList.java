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
import model.UserInfo;

/*
 * 名前マスタ一覧用Servlet。
 * 一覧表示、検索、削除、CSV出力を扱い、CSVの実体処理はUserDAOへ委譲する。
 */
@WebServlet("/UserList")
public class UserList extends HttpServlet {
    private static final long serialVersionUID = 1L;

    // DAOの接続状態を別リクエストと共有せず、同時操作時の混線を防止する。
    private UserDAO userDAO() { return new UserDAO(); }

    // ------------------------------------------------------------
    // 処理概要：URLパラメータのIDを数値へ変換する
    // 目的　　：URL直接変更などで不正なIDが渡された場合に実行時エラーを防止する
    // 注意点　：不正値は0として扱い、呼び出し側で処理を中止する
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

    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");

        /* GETは一覧表示のみ。変更を伴う操作はトークン付きPOSTへ統一する。 */
        String action = request.getParameter("action");

        System.out.println("DEBUG  : doGetaction = " + action);

        // GETではファイル保存・削除を実行しない。既存の古いリンクも変更操作として拒否する。
        if ("download".equals(action) || "delete".equals(action)) {
            response.setHeader("Allow", "POST");
            response.sendError(405, "一覧画面のボタンから操作してください。");
            return;
        }

        showList(request, response, userDAO().findAll());
    }

    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");

        /* POSTはボタン操作ごとに、画面遷移・一括処理・検索を切り分ける。 */
        String id = request.getParameter("id");
        String action = request.getParameter("action");
        String[] selectedIds = request.getParameterValues("selectedIds");
        String searchKeyword = request.getParameter("searchKeyword");

        System.out.println("DEBUG  : doPostaction = " + action);
        System.out.println("DEBUG  : searchKeyword = " + searchKeyword);

        if ("download".equals(action)) {
            /* CSVの作成処理はUserDAOへ集約し、Servletは対象IDと画面遷移だけを担当する。 */
            int userId = parseId(id);
            if (userId > 0) {
                userDAO().downloadOne(userId);

                HttpSession session = request.getSession();
                session.setAttribute("msg", "1件ダウンロードしました。");
            } else {
                HttpSession session = request.getSession();
                session.setAttribute("err", "対象データを確認できませんでした。");
            }

            response.sendRedirect(request.getContextPath() + "/UserList");
            return;
        }

        if ("delete".equals(action)) {
            /* 管理者権限・CSRF確認済みのPOSTによる単票削除。 */
            int userId = parseId(id);
            if (userId > 0) {
                userDAO().deleteOne(userId);

                HttpSession session = request.getSession();
                session.setAttribute("msg", "1件削除しました。");
            } else {
                HttpSession session = request.getSession();
                session.setAttribute("err", "削除対象を確認できませんでした。");
            }

            response.sendRedirect(request.getContextPath() + "/UserList");
            return;
        }

        try {
            if ("userform".equals(action)) {
                /* 新規作成ボタン押下時は、空のフォームを表示する。 */
                request.setAttribute("userlist", null);

                RequestDispatcher rd =
                        request.getRequestDispatcher("/WEB-INF/view/userform.jsp");
                rd.forward(request, response);
                return;
            }

            if ("userlist".equals(action)) {
                /* 一覧へ戻る操作。常に最新の名前マスタを読み直す。 */
                showList(request, response, userDAO().findAll());
                return;
            }

            if ("deleteSelected".equals(action)) {
                /* チェックボックス選択分をまとめて削除する。 */
                deleteSelectedUsers(selectedIds);

                List<UserInfo> userlist = userDAO().findAll();
                request.setAttribute("msg", getSelectedCount(selectedIds) + "件削除しました。");
                showList(request, response, userlist);
                return;
            }

            if ("downloadSelected".equals(action)) {
                /* チェックボックス選択分のCSV出力をDAOへ依頼する。 */
                userDAO().downloadSelected(selectedIds);

                List<UserInfo> userlist = userDAO().findAll();
                request.setAttribute("msg", getSelectedCount(selectedIds) + "件ダウンロードしました。");
                showList(request, response, userlist);
                return;
            }

            if ("searchKeyword".equals(action)) {
                /* 検索欄が空なら全件、入力ありならDAOの検索結果を表示する。 */
                List<UserInfo> userlist;

                if (searchKeyword != null && !searchKeyword.trim().isEmpty()) {
                    System.out.println("RUN  : searchOne実行");
                    userlist = userDAO().searchOne(searchKeyword);
                } else {
                    System.out.println("RUN  : findAll実行");
                    userlist = userDAO().findAll();
                }

                request.setAttribute("searchKeyword", searchKeyword);
                showList(request, response, userlist);
                return;
            }

            showList(request, response, userDAO().findAll());

        } catch (Exception e) {
            e.printStackTrace();

            request.setAttribute("err", "処理中にエラーが発生しました。");
            showList(request, response, userDAO().findAll());
        }
    }

    /* 一覧表示のforwardを1か所にまとめ、各分岐でJSP指定が散らばらないようにする。 */
    private void showList(HttpServletRequest request, HttpServletResponse response, List<UserInfo> userlist)
            throws ServletException, IOException {

        request.setAttribute("userlist", userlist);

        RequestDispatcher rd =
                request.getRequestDispatcher("/WEB-INF/view/userlist.jsp");
        rd.forward(request, response);
    }

    /* 複数削除は選択IDごとに数値変換してからDAOへ渡す。 */
    private void deleteSelectedUsers(String[] selectedIds) {
        if (selectedIds == null) {
            return;
        }

        for (String idStr : selectedIds) {
            try {
                int userId = Integer.parseInt(idStr);
                System.out.println("RUN  : userinfo deleteOne実行 id = " + userId);
                userDAO().deleteOne(userId);
            } catch (NumberFormatException e) {
                System.err.println("ERROR : ID変換エラー = " + idStr);
            }
        }
    }

    /* メッセージ表示用に、未選択時も0件として数えられるようにする。 */
    private int getSelectedCount(String[] selectedIds) {
        return selectedIds == null ? 0 : selectedIds.length;
    }

}
