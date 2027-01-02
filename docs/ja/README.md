# Fess: エンタープライズ検索サーバー
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | 日本語 | [简体中文](../zh-CN/README.md) | [Español](../es/README.md) | [Português](../pt-BR/README.md) | [Français](../fr/README.md) | [Deutsch](../de/README.md) | [한국어](../ko/README.md)

Fess は、自分で運用するオープンソースの検索サーバーです。Web サイト、ファイルサーバー、データベース、SaaS アプリケーションをクロールし、Web UI と REST API から検索できます。

![Fess での検索](../images/fess-search.gif)

[デモ（架空の自治体サイト）](https://faqsearch.codelibs.org/) | [ドキュメント](https://fess.codelibs.org/ja/) | [フォーラム](https://discuss.codelibs.org/c/fessja/)

## クイックスタート

[Docker](https://docs.docker.com/get-docker/) と Docker Compose 2.24.4 以降がある環境では、次のコマンドを実行します。

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh |
    FESS_SAMPLE_URL=https://fess.codelibs.org/ja/stable/admin/index.html bash -s -- --sample
```

このコマンドは `./fess-docker` から Fess と OpenSearch を起動し、検索対象ができるように Fess のドキュメントを最大 50 ページクロールして、URL と管理者パスワードを表示します。実行前にスクリプトの内容を確認する方法とオプションについては、[Quick Install](https://github.com/codelibs/docker-fess#quick-install) を参照してください。Linux では、OpenSearch のために `vm.max_map_count` を大きくする必要があります。値が足りない場合、スクリプトは停止し、設定するためのコマンドを表示します。このスクリプトは Linux（WSL2 を含む）と macOS に対応しています。Windows の Docker Desktop を使う場合は、[こちらの手順](https://fess.codelibs.org/ja/setup.html)を参照してください。

## 概要

Fess は、Java ランタイムがある任意のプラットフォームにインストールして実行できるエンタープライズ検索サーバーです。[OpenSearch](https://github.com/opensearch-project/OpenSearch) をベースにしていますが、OpenSearch の予備知識は必要ありません。Fess の設定は、ブラウザから使う管理画面で行います。

内蔵のクローラーが [Web サイト](https://fess.codelibs.org/ja/stable/admin/webconfig-guide.html)や[ファイルシステム](https://fess.codelibs.org/ja/stable/admin/fileconfig-guide.html)から文書を収集し、[データストアプラグイン](#データストア)でデータベース、クラウドストレージ、SaaS アプリケーションなどのソースを追加できます。Microsoft Office、PDF、ZIP アーカイブをはじめ、多くのファイル形式に対応しています。

[Fess Site Search](https://github.com/codelibs/fess-site-search) は、自分の Web サイトに組み込める、Google Site Search の無料の代替手段です。v1 の検索 API を使用するため、[fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) プラグインをインストールしてください。詳しくは [FSS JS Generator のドキュメント](https://fss-generator.codelibs.org/docs/manual)を参照してください。

## 機能

- ファセット、ソート、検索サジェストを備えた全文検索
- Web サイトとファイルシステム（ローカル、SMB、FTP）のクローラー、およびデータベース、クラウドストレージ、SaaS 向けのデータストアプラグイン
- Microsoft Office、PDF、アーカイブなど、多くの文書形式への対応
- ブラウザから使う管理画面と REST API
- ロールと権限に基づく検索結果の絞り込み
- LDAP 認証、およびプラグインによる OpenID Connect、SAML、SPNEGO、Microsoft Entra ID のシングルサインオン
- 多言語対応のユーザーインターフェースとテキスト解析（20 以上の言語）
- [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp) プラグインによる、AI エージェント向けの Model Context Protocol（MCP）サーバー
- データストア、LLM プロバイダー、シングルサインオン、ストレージ、Web API、スクリプト、テーマの[プラグイン](#プラグイン)による拡張

次の AI 機能は[実験的機能（Experimental）](https://fess.codelibs.org/ja/stable/config/experimental-features.html)であり、デフォルトでは無効です。

- [AI検索モード](https://fess.codelibs.org/ja/stable/config/rag-chat.html): 検索結果に基づくチャット形式の回答（RAG）。Ollama、OpenAI、Google Gemini、Amazon Bedrock を使用します
- [セマンティック検索](https://fess.codelibs.org/ja/stable/config/search-semantic.html): コンテンツのチャンク分割とベクトル検索を、キーワード検索と組み合わせます

## インストール

[クイックスタート](#クイックスタート)のスクリプトのほかに、Compose ファイルを自分で実行する方法と、パッケージをインストールする方法があります。

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

初回の実行ではイメージがダウンロードされます。その後、サービスが起動するまで数分待ってください。停止するには、`docker compose -f compose.yaml -f compose-opensearch3.yaml down` を実行します。

Linux では、OpenSearch のために `vm.max_map_count` を大きくする必要があります。[Docker でのインストール](https://fess.codelibs.org/ja/stable/install/install-docker.html)を参照してください。LLM を使う AI検索モードなど、その他の構成については [docker-fess の Compose ファイル](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose)を参照してください。

### ZIP パッケージ

Java 21 が必要です。[リリースページ](https://github.com/codelibs/fess/releases)から ZIP ファイルをダウンロードし、Linux 上で一般ユーザー（`root` 以外）として次のコマンドを実行します。

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup` は、OpenSearch を Fess のディレクトリにダウンロードし、Fess が必要とするプラグインをインストールします。この構成は評価用です。このコマンドは OpenSearch のセキュリティ機能を無効にするため、OpenSearch をネットワークに公開しないでください。

OpenSearch には macOS 向けの公式ビルドがないため、macOS では Docker を使用してください。Windows については[簡単構築ガイド](https://fess.codelibs.org/ja/quick-start.html)を参照してください。DEB パッケージや RPM パッケージを含む本番環境向けの構成については、[インストールガイド](https://fess.codelibs.org/ja/stable/install/index.html)を参照してください。

### 最初の検索

1. 管理画面 <http://localhost:8080/admin/> を開き、`admin` でサインインします。クイックスタートのスクリプトを使った場合は、表示されたパスワードを使用します。それ以外の場合、パスワードは `admin` なので、変更してください。
2. **クローラー** > **ウェブ**（または**ファイルシステム**）を開いてクロール設定を作成し、最初の試行では**最大アクセス数**を小さい値に設定します。クロールは、クロールが許可されているサイトに対してのみ行ってください。
3. **システム** > **スケジューラ**を開き、**Default Crawler** を開始します。[スケジューラのガイド](https://fess.codelibs.org/ja/stable/admin/scheduler-guide.html)を参照してください。
4. クロールが終了したら、<http://localhost:8080/> で検索します。

![管理画面](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## 動作要件

- Java 21（ZIP、RPM、DEB パッケージの場合）
- 検索エンジンのバックエンドとして OpenSearch。Docker Compose の構成では別のコンテナーで実行されます。その他のインストール方法では、別途セットアップします。

対応バージョンとセットアップの詳細は、[インストールガイド](https://fess.codelibs.org/ja/stable/install/index.html)を参照してください。

## 他の検索プロバイダーからの移行

[MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md) を参照してください。

## アップグレード

[UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md) を参照してください。

## プラグイン

プラグインは、管理画面の**システム** > **プラグイン**、ZIP パッケージの `bin/fess-setup install plugin <name>`、または Docker の環境変数 `FESS_PLUGINS` でインストールします。プラグインをインストールしたら、Fess を再起動してください。

### データストア

Fess は、次の[ストレージロケーションと API](https://fess.codelibs.org/ja/stable/admin/dataconfig-guide.html) をクロールできます。

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [データベース](https://github.com/codelibs/fess-ds-db)
 - [Dropbox](https://github.com/codelibs/fess-ds-dropbox)
 - [Git](https://github.com/codelibs/fess-ds-git)
 - [Google Drive](https://github.com/codelibs/fess-ds-gsuite)
 - [JSON](https://github.com/codelibs/fess-ds-json)
 - [Microsoft 365（OneDrive、Teams、OneNote、SharePoint Online）](https://github.com/codelibs/fess-ds-microsoft365)
 - [Notion](https://github.com/codelibs/fess-ds-notion)
 - [Salesforce](https://github.com/codelibs/fess-ds-salesforce)
 - [SharePoint Server](https://github.com/codelibs/fess-ds-sharepoint)
 - [Slack](https://github.com/codelibs/fess-ds-slack)
 - [Wikipedia](https://github.com/codelibs/fess-ds-wikipedia)

Amazon S3 と Google Cloud Storage は、ファイルシステムとしてクロールします。[ストレージ](#ストレージ)を参照してください。

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### シングルサインオン

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### ストレージ

 - [Amazon S3 および S3 互換ストレージ](https://github.com/codelibs/fess-storage-s3): `s3:` のクロールとストレージ管理ページ
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs): `gcs:` のクロールとストレージ管理ページ

### Web API

 - [MCP サーバー](https://github.com/codelibs/fess-webapp-mcp)
 - [v1 REST API](https://github.com/codelibs/fess-webapp-v1-api)

### クローラーとサムネイル

 - [Playwright クローラー](https://github.com/codelibs/fess-crawler-playwright): JavaScript が必要なページをクロールします
 - [Playwright サムネイルジェネレーター](https://github.com/codelibs/fess-thumbnail-playwright)

### テーマ

 - [fess-themes](https://github.com/codelibs/fess-themes): テーマ集。各テーマは独立したシングルページアプリで、管理画面から ZIP をアップロードしてインストールします

### スクリプト

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## 開発

### ソースコードの取得

1. リポジトリをクローンします。
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. お使いの IDE に [Maven](https://maven.apache.org/) プロジェクトとしてインポートします。

Fess のビルドには Java 21 と Maven が必要です。

### OpenSearch プラグインのセットアップ

`antrun:run` を実行して、プラグインを plugins ディレクトリにダウンロードします。

    $ mvn antrun:run

### Fess の実行

IDE で `org.codelibs.fess.FessBoot` を実行またはデバッグし、<http://localhost:8080/> を開きます。

### パッケージのビルド

`package` ゴールを実行して、`target/releases` にリリースファイルを作成します。

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### ソースコードの生成

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### 結合テスト

結合テストには、OpenSearch を使用して稼働している Fess サーバーが必要です。

1. Fess をビルドします。

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. OpenSearch を起動します。Fess には OpenSearch が同梱されていません。次のイメージは [CI ワークフロー](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml)が使用しているものです。

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    応答があるまで待ちます。

        $ curl -s "http://localhost:9200/_cluster/health"

3. Fess サーバーを起動します。

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Fess の準備が整うまで待ちます（最大 60 秒かかることがあります）。準備ができると、JSON のレスポンスを返します。

        $ curl -s "http://localhost:8080/api/v2/health"

4. テストを実行します。

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    テストケースを 1 つだけ実行するには、次のようにします。

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## コントリビューション

コントリビューションを歓迎します。不具合を見つけた場合や機能の要望がある場合は、[Issue](https://github.com/codelibs/fess/issues) を作成してください。質問や議論には[フォーラム](https://discuss.codelibs.org/c/fessja/)を利用してください。修正や改善のプルリクエストを歓迎します。大きな変更の場合は、先に方針を相談することをお勧めします。

コミットする前に、コードとライセンスヘッダーを整形してください。

    $ mvn formatter:format
    $ mvn license:format

### 言語の追加

Fess は国際化されています。ある言語のラベルとメッセージを追加するには、次のプロパティファイルを翻訳し、言語コードを付けた名前（`fess_*_[lang].properties`）に変更します。

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

検索とインデックスの解析については、[doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) に対象言語の `lang_[lang]` がある場合は、それに応じてアナライザーを調整してください。アナライザーの詳細は [OpenSearch のドキュメント](https://opensearch.org/docs/latest/analyzers/search-analyzers/)を参照してください。新しい言語のプルリクエストを歓迎します。

## コミュニティとサポート

- Web サイトとドキュメント: [fess.codelibs.org](https://fess.codelibs.org/ja/)
- 質問と議論: [discuss.codelibs.org](https://discuss.codelibs.org/c/fessja/)
- 不具合の報告と機能の要望: [GitHub Issues](https://github.com/codelibs/fess/issues)

## 使用している技術

- [Lasta Di](https://github.com/lastaflute/lasta-di): DI コンテナー
- [LastaFlute](https://github.com/lastaflute/lastaflute): Web フレームワーク
- [Lasta Job](https://github.com/lastaflute/lasta-job): ジョブスケジューラ
- [Fess Crawler](https://github.com/codelibs/fess-crawler): Web クローラー
- [OpenSearch](https://opensearch.org/): 検索エンジン

## ライセンス

Fess は [Apache License 2.0](../../LICENSE) の下で配布されています。
