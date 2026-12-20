# 実績取得エラーの修正（2026-09-26）

## 原因と修正

MySQLへの接続自体は可能だったが、JNDIのURLが存在しない `monthlyproductionresults` スキーマを指定しており、`SQLState=42000 / Error 1049 / Unknown database` で停止していた。

`src/main/webapp/META-INF/context.xml` の既定スキーマを、実在確認した `dailymoldingwork` へ変更した。

- 変更前：`jdbc:mysql://localhost:3307/monthlyproductionresults`
- 変更後：`jdbc:mysql://localhost:3307/dailymoldingwork`

接続名 `jdbc/jsp`、ホスト、ポート、認証情報は維持。各DAOは `dailymoldingwork.products` などスキーマを明示しているため、既定スキーマを変更しても4日報DBと `user_master` の参照先は変わらない。専用DBや新規テーブルの作成は不要。

## 実DBでの確認

修正後の設定を使い、読取専用接続で月次DAO・AsuPlus補完・集計サービスを実行した。2026年9月1～30日の結果は以下のとおり。

| 集計対象 | 取得件数 |
|---|---:|
| 成形 | 0 |
| 成形G | 0 |
| 仕上げ／工程実績 | 111 |
| 組立完成品 | 13 |
| 組立構成部品 | 45 |

4日報DBとuser_masterが参照可能。成形・成形Gは当月データが0件のため、必要な全カラムの存在もメタデータから確認した。全日報取得後の3集計区分も例外なく計算できた。DB更新は行っていない。

## Eclipse／Tomcatへの反映

1. Eclipseで `monthlyProductionResults` を選択してF5（更新）。
2. `Tomcat9_Java17` を停止し、公開（Publish）する。
3. Tomcat9を起動して再ログインする。

JNDI接続プールの設定変更なので、ブラウザー更新だけでなくTomcatの再起動が必要。稼働中サーバーの停止・再公開はこの検証では行っていない。
