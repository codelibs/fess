# Fess: 企业搜索服务器
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | [日本語](../ja/README.md) | 简体中文 | [Español](../es/README.md) | [Português](../pt-BR/README.md) | [Français](../fr/README.md) | [Deutsch](../de/README.md) | [한국어](../ko/README.md)

Fess 是一款由您自行部署运行的开源搜索服务器。它可以爬取网站、文件服务器、数据库和 SaaS 应用，并通过 Web UI 和 REST API 进行搜索。

![在 Fess 中搜索](../images/fess-search.gif)

[演示](https://search.n2sm.co.jp/) | [文档](https://fess.codelibs.org/zh-cn/) | [论坛](https://discuss.codelibs.org/c/FessEN/)

## 快速开始

需要 [Docker](https://docs.docker.com/get-docker/) 和 Docker Compose 2.24.4 或更高版本：

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh |
    FESS_SAMPLE_URL=https://fess.codelibs.org/zh-cn/stable/admin/index.html bash -s -- --sample
```

该命令会在 `./fess-docker` 中启动 Fess 和 OpenSearch，爬取最多 50 页 Fess 文档，以便有内容可供搜索，并打印访问 URL 和管理员密码。如需在运行前阅读脚本，或了解脚本的选项，请参阅 [Quick Install](https://github.com/codelibs/docker-fess#quick-install)。在 Linux 上，OpenSearch 需要更大的 `vm.max_map_count`；如果该值不足，脚本会停止并打印用于设置它的命令。

## 概述

Fess 是一款企业搜索服务器，可以在任何带有 Java 运行时的平台上安装和运行。它基于 [OpenSearch](https://github.com/opensearch-project/OpenSearch) 构建，但不需要事先了解 OpenSearch：Fess 通过基于浏览器的管理界面进行配置。

内置爬虫可从[网站](https://fess.codelibs.org/zh-cn/stable/admin/webconfig-guide.html)和[文件系统](https://fess.codelibs.org/zh-cn/stable/admin/fileconfig-guide.html)收集文档，[数据存储插件](#数据存储)则可添加数据库、云存储和 SaaS 应用等数据源。支持多种文件格式，包括 Microsoft Office、PDF 和 ZIP 归档文件。

[Fess Site Search](https://github.com/codelibs/fess-site-search) 是 Google Site Search 的免费替代方案，可以嵌入到您自己的网站中。它使用 v1 搜索 API，因此请安装 [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) 插件。详情请参阅 [FSS JS Generator 文档](https://fss-generator.codelibs.org/docs/manual)。

## 功能

- 支持分面、排序和搜索建议的全文搜索
- 用于网站和文件系统（本地、SMB、FTP）的爬虫，以及用于数据库、云存储和 SaaS 的数据存储插件
- 支持多种文档格式，包括 Microsoft Office、PDF 和归档文件
- 基于浏览器的管理界面和 REST API
- 基于角色和权限过滤搜索结果
- LDAP 认证，以及通过插件实现的 OpenID Connect、SAML、SPNEGO 和 Microsoft Entra ID 单点登录
- 多语言用户界面和文本分析（支持 20 多种语言）
- 通过 [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp) 插件为 AI 代理提供 Model Context Protocol（MCP）服务器
- 可通过数据存储、LLM 提供商、单点登录、存储、Web API、脚本和主题等[插件](#插件)进行扩展

以下 AI 功能属于[实验性（Experimental）功能](https://fess.codelibs.org/zh-cn/stable/config/experimental-features.html)，默认处于禁用状态：

- [AI搜索模式](https://fess.codelibs.org/zh-cn/stable/config/rag-chat.html)：基于搜索结果生成聊天式回答（RAG），使用 Ollama、OpenAI、Google Gemini 或 Amazon Bedrock
- [语义搜索](https://fess.codelibs.org/zh-cn/stable/config/search-semantic.html)：将内容分块和向量搜索与关键词搜索相结合

## 安装

除了使用[快速开始](#快速开始)中的脚本外，您也可以自行运行 Compose 文件或安装软件包。

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

首次运行会下载镜像。之后请等待几分钟，让各服务启动完成。要停止服务，请运行 `docker compose -f compose.yaml -f compose-opensearch3.yaml down`。

在 Linux 上，OpenSearch 需要更大的 `vm.max_map_count`；请参阅[使用 Docker 安装](https://fess.codelibs.org/zh-cn/stable/install/install-docker.html)。其他部署方式（包括结合 LLM 的 AI搜索模式），请参阅 [docker-fess 中的 Compose 文件](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose)。

### ZIP 软件包

需要 Java 21。从[发布页面](https://github.com/codelibs/fess/releases)下载 ZIP 文件，然后在 Linux 上以普通用户（不要使用 `root`）执行以下命令：

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup` 会将 OpenSearch 下载到 Fess 目录中，并安装 Fess 所需的插件。此配置仅用于评估：该命令会关闭 OpenSearch 的安全功能，因此请勿将 OpenSearch 暴露到网络上。

OpenSearch 没有面向 macOS 的官方构建版本，因此在 macOS 上请使用 Docker。Windows 用户请参阅[快速构建指南](https://fess.codelibs.org/zh-cn/quick-start.html)。用于生产环境的部署（包括 DEB 和 RPM 软件包），请参阅[安装指南](https://fess.codelibs.org/zh-cn/stable/install/index.html)。

### 首次搜索

1. 打开管理界面 <http://localhost:8080/admin/>，以 `admin` 身份登录。如果使用了快速开始脚本，请使用脚本打印的密码；否则密码为 `admin`，请修改该密码。
2. 进入**爬虫** > **Web**（或**文件系统**），创建一个爬取配置，并为首次测试设置较小的**最大访问数**。仅爬取您获准爬取的网站。
3. 进入**系统** > **调度器**，启动 **Default Crawler**。请参阅[调度器指南](https://fess.codelibs.org/zh-cn/stable/admin/scheduler-guide.html)。
4. 爬取完成后，在 <http://localhost:8080/> 进行搜索。

![管理界面](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## 系统要求

- Java 21（用于 ZIP、RPM 和 DEB 软件包）
- 以 OpenSearch 作为搜索引擎后端。Docker Compose 部署方式在单独的容器中运行它；其他安装方式需要您另行部署。

支持的版本和部署详情请参阅[安装指南](https://fess.codelibs.org/zh-cn/stable/install/index.html)。

## 从其他搜索产品迁移

请参阅 [MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md)。

## 升级

请参阅 [UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md)。

## 插件

可以通过以下方式安装插件：在管理界面中进入**系统** > **插件**；在 ZIP 软件包中运行 `bin/fess-setup install plugin <name>`；或在 Docker 中设置环境变量 `FESS_PLUGINS`。安装插件后请重启 Fess。

### 数据存储

Fess 可以爬取以下[存储位置和 API](https://fess.codelibs.org/zh-cn/stable/admin/dataconfig-guide.html)：

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [数据库](https://github.com/codelibs/fess-ds-db)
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

Amazon S3 和 Google Cloud Storage 按文件系统方式爬取；请参阅[存储](#存储)。

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### 单点登录

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### 存储

 - [Amazon S3 及 S3 兼容存储](https://github.com/codelibs/fess-storage-s3)：`s3:` 爬取和存储管理页面
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs)：`gcs:` 爬取和存储管理页面

### Web API

 - [MCP 服务器](https://github.com/codelibs/fess-webapp-mcp)
 - [v1 REST API](https://github.com/codelibs/fess-webapp-v1-api)

### 爬虫和缩略图

 - [Playwright 爬虫](https://github.com/codelibs/fess-crawler-playwright)：爬取需要 JavaScript 的页面
 - [Playwright 缩略图生成器](https://github.com/codelibs/fess-thumbnail-playwright)

### 主题

 - [fess-themes](https://github.com/codelibs/fess-themes)：主题合集，每个主题都是一个独立的单页应用，通过在管理界面上传 ZIP 文件进行安装

### 脚本

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## 开发

### 获取源代码

1. 克隆代码仓库：
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. 在您的 IDE 中将其作为 [Maven](https://maven.apache.org/) 项目导入。

构建 Fess 需要 Java 21 和 Maven。

### 配置 OpenSearch 插件

运行 `antrun:run`，将插件下载到 plugins 目录：

    $ mvn antrun:run

### 运行 Fess

在 IDE 中运行或调试 `org.codelibs.fess.FessBoot`，然后打开 <http://localhost:8080/>。

### 构建软件包

运行 `package` 目标，在 `target/releases` 中生成发布文件：

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### 生成源代码

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### 集成测试

集成测试需要一个已连接 OpenSearch 并正在运行的 Fess 服务器。

1. 构建 Fess：

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. 启动 OpenSearch。Fess 不捆绑 OpenSearch；以下是 [CI 工作流](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml)使用的镜像：

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    等待它开始响应：

        $ curl -s "http://localhost:9200/_cluster/health"

3. 启动 Fess 服务器：

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    等待 Fess 就绪（最多可能需要 60 秒）。就绪后会返回 JSON 响应：

        $ curl -s "http://localhost:8080/api/v2/health"

4. 运行测试：

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    如需只运行单个测试用例：

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## 参与贡献

欢迎参与贡献。如果您发现了缺陷或有功能需求，请提交 [issue](https://github.com/codelibs/fess/issues)。提问和讨论请使用[论坛](https://discuss.codelibs.org/c/FessEN/)。欢迎提交修复和改进的 Pull Request；对于较大的改动，建议先讨论实现方案。

提交代码前，请格式化代码和许可证头：

    $ mvn formatter:format
    $ mvn license:format

### 添加语言

Fess 支持国际化。要为某种语言添加标签和消息，请翻译下列属性文件，并使用您的语言代码重命名（`fess_*_[lang].properties`）：

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

在搜索和索引分析方面，如果 [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) 中包含您所用语言的 `lang_[lang]`，请相应地调整分析器。有关分析器的详细信息，请参阅 [OpenSearch 文档](https://opensearch.org/docs/latest/analyzers/search-analyzers/)。欢迎提交添加新语言的 Pull Request。

## 社区与支持

- 网站和文档：[fess.codelibs.org](https://fess.codelibs.org/zh-cn/)
- 提问与讨论：[discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- 缺陷报告和功能需求：[GitHub Issues](https://github.com/codelibs/fess/issues)

## 技术支撑

- [Lasta Di](https://github.com/lastaflute/lasta-di)：DI 容器
- [LastaFlute](https://github.com/lastaflute/lastaflute)：Web 框架
- [Lasta Job](https://github.com/lastaflute/lasta-job)：作业调度器
- [Fess Crawler](https://github.com/codelibs/fess-crawler)：Web 爬虫
- [OpenSearch](https://opensearch.org/)：搜索引擎

## 许可证

Fess 依据 [Apache License 2.0](../../LICENSE) 分发。
