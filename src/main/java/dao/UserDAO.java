package dao;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.naming.Context;
import javax.naming.InitialContext;
import javax.naming.NamingException;
import javax.sql.DataSource;

import model.UserInfo;

/*
 * 名前マスタのDAO。
 * 部署・名前・PINの登録/検索/削除と、名前マスタCSV出力をまとめて管理する。
 */
public class UserDAO {

    private Connection db;
    private PreparedStatement ps;
    private ResultSet rs;

    // CSVの出力先。環境ごとの既定フォルダへ出力し、画面側の処理仕様は共通化する。
    private static final String DOWNLOAD_DIRECTORY =
            ".";

    // JNDIでTomcatのDataSourceを取得する。DB接続名はcontext.xmlの jdbc/jsp と対応する。
    private void getConnection() throws NamingException, SQLException {
        Context context = new InitialContext();
        DataSource ds = (DataSource) context.lookup("java:comp/env/jdbc/jsp");
        this.db = ds.getConnection();
    }

    // ResultSet、PreparedStatement、Connectionを必ず閉じる共通後処理。
    private void disconnect() {
        // ResultSetやStatementのcloseに失敗しても、後続の接続返却を必ず試みる。
        // 接続がプールへ戻らないと、更新ボタン押下後のリクエストが接続待ちになる。
        try {
            if (rs != null) {
                rs.close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            rs = null;
        }

        try {
            if (ps != null) {
                ps.close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            ps = null;
        }

        try {
            if (db != null) {
                db.close();
            }
        } catch (SQLException e) {
            e.printStackTrace();
        } finally {
            // DAOを同じリクエスト内で再利用する場合も、以前の接続を参照させない。
            db = null;
        }
    }

    // 名前マスタを全件取得する。一覧画面と作業者プルダウンの選択肢で使用する。
    public List<UserInfo> findAll() {
        List<UserInfo> userinfolist = new ArrayList<>();

        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "SELECT * FROM user_master.users ORDER BY userid ASC, department ASC, name ASC, pin ASC, authority ASC, `condition` ASC, id ASC"
            );

            rs = ps.executeQuery();

            while (rs.next()) {
                int id = rs.getInt("id");
                String userid = rs.getString("userid");
                String department = rs.getString("department");
                String name = rs.getString("name");
                String pin = rs.getString("pin");
                String authority = rs.getString("authority");
                String condition = rs.getString("condition");

                UserInfo userinfo = new UserInfo(
                        id, userid, department, name, pin, authority, condition
                );

                userinfolist.add(userinfo);
            }

        } catch (SQLException e) {
            e.printStackTrace();
        } catch (NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return userinfolist;
    }

    // ------------------------------------------------------------
    // 処理概要：ログイン画面のユーザー選択候補を取得する
    // 目的　　：有効ユーザーだけをプルダウンに表示し、無効ユーザーのログイン選択を防止する
    // 注意点　：PINは画面へ表示しないが、Modelの整合性を保つため空文字として保持する
    // ------------------------------------------------------------
    public List<UserInfo> findLoginCandidates() throws SQLException, NamingException {
        List<UserInfo> userinfolist = new ArrayList<>();

        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "SELECT id, userid, department, name, authority, `condition` FROM user_master.users " +
                    "WHERE `condition` = '有効' ORDER BY userid ASC, department ASC, name ASC, id ASC"
            );

            rs = ps.executeQuery();

            while (rs.next()) {
                UserInfo userinfo = new UserInfo(
                        rs.getInt("id"),
                        rs.getString("userid"),
                        rs.getString("department"),
                        rs.getString("name"),
                        "",
                        rs.getString("authority"),
                        rs.getString("condition")
                );

                userinfolist.add(userinfo);
            }

        } finally {
            this.disconnect();
        }

        return userinfolist;
    }

    // ------------------------------------------------------------
    // 処理概要：ログイン画面で選択されたユーザーIDとPINに一致するユーザーを取得する
    // 目的　　：名前の重複に影響されないよう、UNIQUE制約のあるuseridでログイン判定する
    // 注意点　：pinはchar(4)のため、DB側の末尾空白をTRIMして比較する
    // ------------------------------------------------------------
    public UserInfo findByUseridAndPin(String userid, String pin) throws SQLException, NamingException {
        UserInfo userinfo = null;

        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "SELECT id, userid, department, name, authority, `condition` FROM user_master.users " +
                    "WHERE userid = ? AND TRIM(pin) = ? AND `condition` = '有効' LIMIT 1"
            );
            ps.setString(1, userid);
            ps.setString(2, pin);

            rs = ps.executeQuery();

            if (rs.next()) {
                userinfo = new UserInfo(
                        rs.getInt("id"),
                        rs.getString("userid"),
                        rs.getString("department"),
                        rs.getString("name"),
                        "", // 認証後のModelにはPINを返さない。
                        rs.getString("authority"),
                        rs.getString("condition")
                );
            }

        } finally {
            this.disconnect();
        }

        return userinfo;
    }

    // ------------------------------------------------------------
    // 処理概要：作業者名に紐づくPINを取得する
    // 目的　　：仕上げ日報CSVでは画面表示用の名前ではなく、連携用のPINを出力する
    // 注意点　：名前が重複している場合は既存の並びに合わせ、最小idのユーザーを優先する
    // ------------------------------------------------------------
    public String findPinByName(String name) {
        String pin = "";

        if (name == null || name.trim().equals("")) {
            return pin;
        }

        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "SELECT TRIM(pin) AS pin FROM user_master.users " +
                    "WHERE TRIM(name) = ? ORDER BY id ASC LIMIT 1"
            );
            ps.setString(1, name.trim());

            rs = ps.executeQuery();

            if (rs.next()) {
                pin = rs.getString("pin");
            }

        } catch (SQLException e) {
            e.printStackTrace();
        } catch (NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return pin == null ? "" : pin;
    }

    // 名前マスタを1件登録する。useridが空欄の場合はDBトリガーで自動採番される。
    public boolean insertOne(UserInfo userinfo) {
        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "INSERT INTO user_master.users(userid, department, name, pin, authority, `condition`) VALUES(?, ?, ?, ?, ?, ?)"
            );
            
            ps.setString(1, userinfo.getUserid());
            ps.setString(2, userinfo.getDepartment());
            ps.setString(3, userinfo.getName());
            ps.setString(4, userinfo.getPin());
            ps.setString(5, userinfo.getAuthority());
            ps.setString(6, userinfo.getCondition());

            int result = ps.executeUpdate();

            if (result != 1) {
                return false;
            }

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } catch (NamingException e) {
            e.printStackTrace();
            return false;
        } finally {
            this.disconnect();
        }

        return true;
    }

    // ID指定で名前マスタを1件取得する。更新画面表示やCSV単件出力で使用する。
    public UserInfo findOne(int id) {
        UserInfo userinfo = null;

        try {
            this.getConnection();

            ps = db.prepareStatement("SELECT * FROM user_master.users WHERE id = ?");
            ps.setInt(1, id);
            rs = ps.executeQuery();

            if (rs.next()) {
                String userid = rs.getString("userid");
                String department = rs.getString("department");
                String name = rs.getString("name");
                String pin = rs.getString("pin");
                String authority = rs.getString("authority");
                String condition = rs.getString("condition");

                userinfo = new UserInfo(
                        id, userid, department, name, pin, authority, condition
                );
            }

        } catch (SQLException e) {
            e.printStackTrace();
        } catch (NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return userinfo;
    }

    // ID指定で名前マスタを更新する。部署・名前・PINをまとめて置き換える。
    public boolean updateOne(UserInfo userinfo) {
        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "UPDATE user_master.users SET userid=?, department=?, name=?, pin=?, authority=?, `condition`=? " +
                    "WHERE id=?"
            );

            ps.setString(1, userinfo.getUserid());
            ps.setString(2, userinfo.getDepartment());
            ps.setString(3, userinfo.getName());
            ps.setString(4, userinfo.getPin());
            ps.setString(5, userinfo.getAuthority());
            ps.setString(6, userinfo.getCondition());
            ps.setInt(7, userinfo.getId());

            int result = ps.executeUpdate();

            if (result != 1) {
                return false;
            }

        } catch (SQLException e) {
            e.printStackTrace();
            return false;
        } catch (NamingException e) {
            e.printStackTrace();
            return false;
        } finally {
            this.disconnect();
        }

        return true;
    }

    // 部署・名前・PINを部分一致検索する。一覧画面の検索欄から呼ばれる。
    // 名前の重複確認。更新時は自分自身のIDを除外して判定する。
    public boolean existsName(String name, int excludeId) {
        boolean exists = false;

        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "SELECT COUNT(*) FROM user_master.users " +
                    "WHERE name = ? AND id <> ?"
            );

            ps.setString(1, name);
            ps.setInt(2, excludeId);

            rs = ps.executeQuery();

            if (rs.next()) {
                exists = rs.getInt(1) > 0;
            }

        } catch (SQLException e) {
            e.printStackTrace();
        } catch (NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return exists;
    }

    // ------------------------------------------------------------
    // 処理概要：ユーザーIDの重複を確認する
    // 目的　　：同じログイン用ユーザーIDの重複登録を防止する
    // 注意点　：更新時は自分自身のIDを除外して判定する
    // ------------------------------------------------------------
    public boolean existsUserid(String userid, int excludeId) {
        boolean exists = false;

        try {
            this.getConnection();

            ps = db.prepareStatement(
                    "SELECT COUNT(*) FROM user_master.users " +
                    "WHERE userid = ? AND id <> ?"
            );

            ps.setString(1, userid);
            ps.setInt(2, excludeId);

            rs = ps.executeQuery();

            if (rs.next()) {
                exists = rs.getInt(1) > 0;
            }

        } catch (SQLException e) {
            e.printStackTrace();
        } catch (NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return exists;
    }

    // 部署・名前・PINを部分一致検索する。
    public List<UserInfo> searchOne(String search) {
        List<UserInfo> userinfolist = new ArrayList<>();

        try {
            this.getConnection();

            String[] columns = {
                    "userid", "department", "name", "pin", "authority", "`condition`"
            };

            StringBuilder sql = new StringBuilder("SELECT * FROM user_master.users WHERE ");
            sql.append(String.join(" LIKE ? OR ", columns)).append(" LIKE ?");
            sql.append(" ORDER BY  userid ASC, department ASC, name ASC, pin ASC, authority ASC, `condition` ASC");

            ps = db.prepareStatement(sql.toString());

            String pattern = "%" + search + "%";
            for (int i = 1; i <= columns.length; i++) {
                ps.setString(i, pattern);
            }

            rs = ps.executeQuery();

            while (rs.next()) {
                int id = rs.getInt("id");
                String userid = rs.getString("userid");
                String department = rs.getString("department");
                String name = rs.getString("name");
                String pin = rs.getString("pin");
                String authority = rs.getString("authority");
                String condition = rs.getString("condition");

                UserInfo userinfo = new UserInfo(
                        id, userid, department, name, pin, authority, condition
                );

                userinfolist.add(userinfo);
            }

        } catch (SQLException | NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return userinfolist;
    }

    // ID指定で名前マスタを1件削除する。一覧の単体削除/選択削除で使用する。
    public boolean deleteOne(int id) {
        try {
            this.getConnection();

            ps = db.prepareStatement("DELETE FROM user_master.users WHERE id=?");
            ps.setInt(1, id);

            int result = ps.executeUpdate();

            if (result != 1) {
                return false;
            }

        } catch (SQLException e) {
            e.printStackTrace();
        } catch (NamingException e) {
            e.printStackTrace();
        } finally {
            this.disconnect();
        }

        return true;
    }

    // ID指定の1件だけをCSV出力する。実際のファイル作成はwriteUsersCsvへ集約する。
    public boolean downloadOne(int id) {
        List<UserInfo> users = new ArrayList<>();

        UserInfo userinfo = findOne(id);

        if (userinfo != null) {
            users.add(userinfo);
        }

        return writeUsersCsv(users);
    }

    // 選択された複数IDをまとめてCSV出力する。存在しないIDは読み飛ばす。
    public boolean downloadSelected(String[] selectedIds) {
        List<UserInfo> users = new ArrayList<>();

        if (selectedIds != null) {
            for (String idStr : selectedIds) {
                try {
                    UserInfo userinfo = findOne(Integer.parseInt(idStr));

                    if (userinfo != null) {
                        users.add(userinfo);
                    }
                } catch (NumberFormatException e) {
                    System.err.println("ERROR : ID変換エラー = " + idStr);
                }
            }
        }

        return writeUsersCsv(users);
    }

    // 名前マスタCSVをサーバー側の既定フォルダへShift-JISで出力する。
    private boolean writeUsersCsv(List<UserInfo> users) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss");
        String currentDateAndTime = sdf.format(new Date());
        String fileName = "UserList " + currentDateAndTime + ".csv";

        //<!-- UM425QA-KIR915W -->
        //<!-- DESKTOP-KBUH9GC -->
        //<!-- String filePath = "."+ fileName; -->

        //<!-- Raspberry Pi(127.0.0.1 ) -->
        //<!-- Raspberry Pi(127.0.0.1 ) -->
        //<!-- Raspberry Pi(127.0.0.1 ) -->
        //<!-- String filePath = "/var/samba/Data_Transfer/DailyFinishingWork_tomcat/Download_Files/"+ fileName; -->

        try (PrintWriter csvWriter = new PrintWriter(buildDownloadFilePath(fileName), "Shift-JIS")) {
            writeCsvRow(csvWriter, "ﾕｰｻﾞID", "部署", "名前(担当者)", "ﾊﾟｽﾜｰﾄﾞ", "権限", "状態");

            // 1ユーザー1行で出力する。Excelで開きやすいようShift-JISを使う。
            for (UserInfo user : users) {
                writeCsvRow(
                        csvWriter,
                        user.getUserid(),
                        user.getDepartment(),
                        user.getName(),
                        user.getPin(),
                        user.getAuthority(),
                        user.getCondition()
                );
            }

        } catch (IOException e) {
            e.printStackTrace();
            return false;
        }

        return true;
    }

    // CSV出力先フォルダを確認し、存在しない場合は作成してからファイルパスを返す。
    private String buildDownloadFilePath(String fileName) throws IOException {
        File downloadDirectory = new File(DOWNLOAD_DIRECTORY);

        if (!downloadDirectory.exists() && !downloadDirectory.mkdirs()) {
            throw new IOException("CSV出力先フォルダを作成できません: " + DOWNLOAD_DIRECTORY);
        }

        if (!downloadDirectory.isDirectory()) {
            throw new IOException("CSV出力先がフォルダではありません: " + DOWNLOAD_DIRECTORY);
        }

        return new File(downloadDirectory, fileName).getAbsolutePath();
    }

    // CSV 1行分を書き込む。カンマ区切りや改行はここで統一する。
    private void writeCsvRow(PrintWriter writer, String... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                writer.append(",");
            }

            writer.append(toCsvValue(values[i]));
        }

        writer.append("\r\n");
    }

    // CSVで崩れやすいカンマ/ダブルクォート/改行を安全にエスケープする。
    private String toCsvValue(String value) {
        if (value == null) {
            return "";
        }

        String escaped = value.replace("\"", "\"\"");

        if (escaped.contains(",") || escaped.contains("\"") || escaped.contains("\r") || escaped.contains("\n")) {
            return "\"" + escaped + "\"";
        }

        return escaped;
    }
}
