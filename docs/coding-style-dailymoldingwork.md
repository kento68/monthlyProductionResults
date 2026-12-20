# dailyMoldingWorkに合わせるコード記述方針

このプロジェクトのコード記述・構成・仕様判断では、同じworkspaceのdailyMoldingWorkを参照する。
月次集計に必要な違いは残し、既存機能を維持しながら、保守時の読み方を近づける。

## 参照した実装

- servlet/Login.java：request・response・sessionの命名、日本語の処理説明、javax.servlet
- servlet/BacklogList.java：ServletからDAOを呼び出し、request属性をJSPへ渡す流れ
- dao/BacklogDAO.java：明示的なimport、PreparedStatement、DBカラムとの対応
- WEB-INF/view/backloglist.jsp：表示データ受取、検索条件保持、画面ブロックの説明
- util/ForcedDefectInput.java：空欄と0の区別、登録前の正規化と整合確認
- js/forced-defect-breakdown.js：目的単位の関数、日本語コメント、数量と入力状態の区別

## 継続する書き方

1. Servletの引数はrequest・responseとし、session・loginUser・daoなど役割が分かる名前を使う。
2. Javaのimportは必要なクラスを明示し、java、javax、プロジェクト内クラスの順に分ける。
3. 取得・検証・集計・表示データ設定の区切りを、日本語コメントで説明する。
4. 業務上重要なローカル変数は型を明示し、JSP・Model・DAOとの対応を読み取りやすくする。
5. URL、formパラメータ、request/session属性、既存のID・class名は維持する。
6. 入力はサーバー側でも正規化・検証し、空欄・0・未取得を区別する。
7. Java17、Tomcat9、javax.servlet、既存JNDI接続を維持する。
8. 画面と入力処理は既存の月次画面を活かし、変更箇所から順に記述を揃える。

## 月次アプリ固有の仕様

所属区分、組立完成品／構成部品の分離、AsuPlus補完、機械ごとの予定日数、検索条件の扱いは、確認済みの月次仕様を優先する。
日報の登録・更新処理を月次集計へ持ち込まず、DB取得失敗を0件に置き換えない。
DAOの接続はローカル変数とtry-with-resourcesで管理し、月次の複数DB取得のトランザクション整合性を保つ。
参照アプリにある個別仕様や古い書式を無条件に複製せず、目的に合う書き方を採用する。

## 今回の変更

MonthlyProductionResults Servlet、MonthlyProductionDAO、MonthlyReportService、ProductionGroupを整理。
変数名・import・型表記・日本語コメント・通常の条件分岐を揃えた。
画面配置、検索条件、集計式、認証、SQLの取得範囲は変更していない。
