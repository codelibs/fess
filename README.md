# Fess: Enterprise Search Server
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

English | [日本語](https://github.com/codelibs/fess/blob/main/docs/ja/README.md) | [简体中文](https://github.com/codelibs/fess/blob/main/docs/zh-CN/README.md) | [Español](https://github.com/codelibs/fess/blob/main/docs/es/README.md) | [Português](https://github.com/codelibs/fess/blob/main/docs/pt-BR/README.md) | [Français](https://github.com/codelibs/fess/blob/main/docs/fr/README.md) | [Deutsch](https://github.com/codelibs/fess/blob/main/docs/de/README.md) | [한국어](https://github.com/codelibs/fess/blob/main/docs/ko/README.md)

Fess is an open-source, self-hosted enterprise search server. It crawls file shares (SMB), web sites, databases and SaaS applications, and searches them through a web UI and a REST API. Results can be [filtered by each user's permissions](https://fess.codelibs.org/articles/file-server-search.html), including file server ACLs, and no LLM is required.

![Searching in Fess](https://raw.githubusercontent.com/codelibs/fess/main/docs/images/fess-search.gif)

[Demo](https://docsearch.codelibs.org/) | [Documentation](https://fess.codelibs.org/) | [Comparison](https://fess.codelibs.org/articles/comparison.html) | [Forum](https://discuss.codelibs.org/c/FessEN/)

## Quick Start

With [Docker](https://docs.docker.com/get-docker/) and Docker Compose 2.24.4 or later:

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh | bash -s -- --sample
```

This starts Fess and OpenSearch from `./fess-docker`, crawls up to 50 pages of the Fess documentation so that there is something to search, and prints the URL and the administrator password. To read the script before running it, and for its options, see [Quick Install](https://github.com/codelibs/docker-fess#quick-install). On Linux, OpenSearch needs a larger `vm.max_map_count`; the script stops and prints the command to set it.

## Overview

Fess is an enterprise search server that you can install and run on any platform with a Java runtime. It is built on [OpenSearch](https://github.com/opensearch-project/OpenSearch), but prior OpenSearch knowledge is not required: Fess is configured through a browser-based administration UI.

A built-in crawler collects documents from [web sites](https://fess.codelibs.org/stable/admin/webconfig-guide.html) and [file systems](https://fess.codelibs.org/stable/admin/fileconfig-guide.html), and [data store plugins](#data-store) add sources such as databases, cloud storage, and SaaS applications. Many file formats are supported, including Microsoft Office, PDF, and ZIP archives.

[Fess Site Search](https://github.com/codelibs/fess-site-search) is a free alternative to Google Site Search that you can embed in your own website. It uses the v1 search API, so install the [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) plugin. For details, see the [FSS JS Generator documentation](https://fss-generator.codelibs.org/docs/manual).

## Features

- Full-text search with faceting, sorting, and search suggestions
- Crawlers for web sites and file systems (local, SMB, FTP), plus data store plugins for databases, cloud storage, and SaaS
- Support for many document formats, including Microsoft Office, PDF, and archives
- Browser-based administration UI and a REST API
- Role- and permission-based filtering of search results, including the ACLs of files on SMB shares
- LDAP authentication, and single sign-on with OpenID Connect, SAML, SPNEGO, and Microsoft Entra ID through plugins
- Multilingual user interface and text analysis (20+ languages)
- A Model Context Protocol (MCP) server for AI agents, through the [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp) plugin
- Extensible through [plugins](#plugins) for data stores, LLM providers, single sign-on, storage, web APIs, scripts, and themes

The following AI features are [experimental](https://fess.codelibs.org/stable/config/experimental-features.html) and disabled by default:

- [AI search mode](https://fess.codelibs.org/stable/config/rag-chat.html): chat answers based on your search results (RAG), using Ollama, OpenAI, Google Gemini, or Amazon Bedrock
- [Semantic search](https://fess.codelibs.org/stable/config/search-semantic.html): content chunking and vector search combined with keyword search

## Installation

Besides the [Quick Start](#quick-start) script, you can run the Compose files yourself or install a package.

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

The first run downloads the images. Then wait a couple of minutes for the services to start. To stop them, run `docker compose -f compose.yaml -f compose-opensearch3.yaml down`.

On Linux, OpenSearch needs a larger `vm.max_map_count`; see [Installation with Docker](https://fess.codelibs.org/stable/install/install-docker.html). For other setups, including AI search mode with an LLM, see the [compose files in docker-fess](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose).

### ZIP Package

You need Java 21. Download the ZIP file from the [Releases page](https://github.com/codelibs/fess/releases), then run the following on Linux as a regular user (not `root`):

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup` downloads OpenSearch into the Fess directory and installs the plugins Fess requires. This setup is for evaluation: the command turns off OpenSearch security, so do not expose OpenSearch to a network.

OpenSearch has no official build for macOS, so use Docker there. For Windows, see the [Quick Start Guide](https://fess.codelibs.org/quick-start.html). For production use, including the DEB and RPM packages, see the [Installation Guide](https://fess.codelibs.org/stable/install/index.html).

### Your First Search

1. Open the admin UI at http://localhost:8080/admin/ and sign in as `admin`. After the Quick Start script, use the password it printed; otherwise the password is `admin`, so change it.
2. Go to **Crawler** > **Web** (or **File System**), create a crawl configuration, and set a small **Max Access Count** for a first test. Only crawl sites you are permitted to crawl.
3. Go to **System** > **Scheduler** and start **Default Crawler**. See the [Scheduler guide](https://fess.codelibs.org/stable/admin/scheduler-guide.html).
4. When the crawl finishes, search at http://localhost:8080/.

![Admin UI](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## Requirements

- Java 21, for the ZIP, RPM, and DEB packages
- OpenSearch as the search engine backend. The Docker Compose setup runs it in a separate container; for other installations you set it up separately.

See the [Installation Guide](https://fess.codelibs.org/stable/install/index.html) for supported versions and setup details.

## Migration from Another Search Provider

See [MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md).

## Upgrading

See [UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md).

## Plugins

Install plugins from **System** > **Plugin** in the admin UI, with `bin/fess-setup install plugin <name>` in the ZIP package, or with the `FESS_PLUGINS` environment variable in Docker. Restart Fess after installing a plugin.

### Data Store

Fess can crawl the following [storage locations and APIs](https://fess.codelibs.org/stable/admin/dataconfig-guide.html):

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [Database](https://github.com/codelibs/fess-ds-db)
 - [Dropbox](https://github.com/codelibs/fess-ds-dropbox)
 - [Git](https://github.com/codelibs/fess-ds-git)
 - [Google Drive](https://github.com/codelibs/fess-ds-gsuite)
 - [JSON](https://github.com/codelibs/fess-ds-json)
 - [Microsoft 365 (OneDrive, Teams, OneNote, SharePoint Online)](https://github.com/codelibs/fess-ds-microsoft365)
 - [Notion](https://github.com/codelibs/fess-ds-notion)
 - [Salesforce](https://github.com/codelibs/fess-ds-salesforce)
 - [SharePoint Server](https://github.com/codelibs/fess-ds-sharepoint)
 - [Slack](https://github.com/codelibs/fess-ds-slack)
 - [Wikipedia](https://github.com/codelibs/fess-ds-wikipedia)

Amazon S3 and Google Cloud Storage are crawled as file systems; see [Storage](#storage).

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### Single Sign-On

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### Storage

 - [Amazon S3 and S3-compatible storage](https://github.com/codelibs/fess-storage-s3): `s3:` crawling and the storage admin page
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs): `gcs:` crawling and the storage admin page

### Web API

 - [MCP server](https://github.com/codelibs/fess-webapp-mcp)
 - [v1 REST API](https://github.com/codelibs/fess-webapp-v1-api)

### Crawler and Thumbnail

 - [Playwright crawler](https://github.com/codelibs/fess-crawler-playwright): crawls pages that need JavaScript
 - [Playwright thumbnail generator](https://github.com/codelibs/fess-thumbnail-playwright)

### Theme

 - [fess-themes](https://github.com/codelibs/fess-themes): a collection of themes, each a self-contained single-page app installed by uploading a ZIP in the admin UI

### Script

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## Development

### Get the Source Code

1. Clone the repository:
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. Import it as a [Maven](https://maven.apache.org/) project in your IDE.

Building Fess requires Java 21 and Maven.

### Set Up OpenSearch Plugins

Run `antrun:run` to download plugins into the plugins directory:

    $ mvn antrun:run

### Run Fess

Run or debug `org.codelibs.fess.FessBoot` in your IDE, then open http://localhost:8080/.

### Build a Package

Run the `package` goal to create the release file in `target/releases`:

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### Generate Source Code

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### Integration Tests

Integration tests require a running Fess server with OpenSearch.

1. Build Fess:

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. Start OpenSearch. Fess does not bundle it; this is the image that [the CI workflow](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml) uses:

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    Wait for it to respond:

        $ curl -s "http://localhost:9200/_cluster/health"

3. Start the Fess server:

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Wait for Fess to become ready (this may take up to 60 seconds). It returns a JSON response when ready:

        $ curl -s "http://localhost:8080/api/v2/health"

4. Run the tests:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    To run a single test case:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## Contributing

Contributions are welcome. If you find a bug or have a feature request, please open an [issue](https://github.com/codelibs/fess/issues). For questions and discussion, use the [forum](https://discuss.codelibs.org/c/FessEN/). Pull requests for fixes and improvements are appreciated; for larger changes, discussing the approach first is recommended.

Before committing, format the code and license headers:

    $ mvn formatter:format
    $ mvn license:format

### Adding a Language

Fess is internationalized. To add labels and messages for a language, translate the property files below and rename them with your language code (`fess_*_[lang].properties`):

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

For search and index analysis, if [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) contains `lang_[lang]` for your language, adjust the analyzer accordingly. See the [OpenSearch documentation](https://opensearch.org/docs/latest/analyzers/search-analyzers/) on analyzers for details. Pull requests for new languages are welcome.

## Community and Support

- Website and documentation: [fess.codelibs.org](https://fess.codelibs.org/)
- Questions and discussion: [discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- Bug reports and feature requests: [GitHub Issues](https://github.com/codelibs/fess/issues)
- [Commercial support](https://fess.codelibs.org/support-services.html)

## Powered By

- [Lasta Di](https://github.com/lastaflute/lasta-di): DI container
- [LastaFlute](https://github.com/lastaflute/lastaflute): web framework
- [Lasta Job](https://github.com/lastaflute/lasta-job): job scheduler
- [Fess Crawler](https://github.com/codelibs/fess-crawler): web crawler
- [OpenSearch](https://opensearch.org/): search engine

## License

Fess is distributed under the [Apache License 2.0](LICENSE).
