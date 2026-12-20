# Loginの404とTomcat配備先（2026-09-26）

## 確認した原因

エラー画面はApache Tomcat/10.1.2。Eclipseのサーバー登録情報では、`monthlyProductionResults` が `Tomcat10_Java17` に割り当てられており、`Tomcat9_Java17` には登録されていなかった。

一方、プロジェクトのTargeted Runtime・クラスパスはTomcat9/Java17で、Servletは `javax.servlet.*`。Tomcat10.1の `jakarta.servlet.*` 環境とは互換ではない。Tomcat10側の配備フォルダに `WEB-INF/classes/servlet/Login.class` があることも確認した。

このため、ソースをJakartaへ変更せず、配備先をプロジェクト指定のTomcat9へ修正する。

## Eclipseでの変更手順

1. 「サーバー」ビューの `Tomcat10_Java17` を停止する。
2. `Tomcat10_Java17` を右クリック→「追加および除去」で `monthlyProductionResults` を除去する。これはサーバー割り当ての解除であり、プロジェクトを削除する操作ではない。
3. `Tomcat9_Java17` を右クリック→「追加および除去」で `monthlyProductionResults` を追加する。他の登録済みアプリはそのままにする。
4. `Tomcat9_Java17` を公開して起動する。両サーバーは8080番ポートなので、同時に起動しない。
5. `http://localhost:8080/monthlyProductionResults/Login` を開く。

「実行」→「サーバーで実行」でサーバー選択が出た場合も `Tomcat9_Java17` を選択する。

## 確認範囲

サーバー登録、Connectorのポート、配備先のLogin.classまで読取確認済み。Eclipse画面の操作はこの環境から直接実行できないため、上記のサーバー割り当て変更・公開・起動は未実施。稼働中Eclipseの内部メタデータを直接書き換える操作は行っていない。

404解消後にユーザーマスタ接続エラーが出る場合は、Servletへ到達した後の別問題。既存MySQL接続先 `localhost:3307` の確認へ進む。
