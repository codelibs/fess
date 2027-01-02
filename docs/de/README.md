# Fess: Enterprise-Suchserver
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | [日本語](../ja/README.md) | [简体中文](../zh-CN/README.md) | [Español](../es/README.md) | [Português](../pt-BR/README.md) | [Français](../fr/README.md) | Deutsch | [한국어](../ko/README.md)

Fess ist ein Open-Source-Suchserver, den Sie selbst betreiben. Er durchsucht Websites, Dateiserver, Datenbanken und SaaS-Anwendungen per Crawler und stellt deren Inhalte über eine Weboberfläche und eine REST-API zur Suche bereit.

![Suche in Fess](../images/fess-search.gif)

[Demo](https://search.n2sm.co.jp/) | [Dokumentation](https://fess.codelibs.org/de/) | [Forum](https://discuss.codelibs.org/c/FessEN/)

## Schnellstart

Mit [Docker](https://docs.docker.com/get-docker/) und Docker Compose 2.24.4 oder neuer:

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh |
    FESS_SAMPLE_URL=https://fess.codelibs.org/de/stable/admin/index.html bash -s -- --sample
```

Dieser Befehl startet Fess und OpenSearch aus `./fess-docker`, crawlt bis zu 50 Seiten der Fess-Dokumentation, damit es etwas zu durchsuchen gibt, und gibt die URL und das Administratorpasswort aus. Wie Sie das Skript vor der Ausführung lesen und welche Optionen es bietet, erfahren Sie unter [Quick Install](https://github.com/codelibs/docker-fess#quick-install). Unter Linux benötigt OpenSearch einen höheren Wert für `vm.max_map_count`; reicht der Wert nicht aus, bricht das Skript ab und gibt den Befehl zum Setzen des Werts aus.

## Überblick

Fess ist ein Enterprise-Suchserver, den Sie auf jeder Plattform mit einer Java-Laufzeitumgebung installieren und betreiben können. Er basiert auf [OpenSearch](https://github.com/opensearch-project/OpenSearch), Vorkenntnisse in OpenSearch sind jedoch nicht erforderlich: Fess wird über eine browserbasierte Administrationsoberfläche konfiguriert.

Ein integrierter Crawler sammelt Dokumente von [Websites](https://fess.codelibs.org/de/stable/admin/webconfig-guide.html) und aus [Dateisystemen](https://fess.codelibs.org/de/stable/admin/fileconfig-guide.html), und [Datenspeicher-Plugins](#datenspeicher) ergänzen Quellen wie Datenbanken, Cloud-Speicher und SaaS-Anwendungen. Unterstützt werden viele Dateiformate, darunter Microsoft Office, PDF und ZIP-Archive.

[Fess Site Search](https://github.com/codelibs/fess-site-search) ist eine kostenlose Alternative zu Google Site Search, die Sie in Ihre eigene Website einbetten können. Da die v1-Such-API verwendet wird, müssen Sie das Plugin [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) installieren. Einzelheiten finden Sie in der [Dokumentation zum FSS JS Generator](https://fss-generator.codelibs.org/docs/manual).

## Funktionen

- Volltextsuche mit Facetten, Sortierung und Suchvorschlägen
- Crawler für Websites und Dateisysteme (lokal, SMB, FTP) sowie Datenspeicher-Plugins für Datenbanken, Cloud-Speicher und SaaS
- Unterstützung vieler Dokumentformate, darunter Microsoft Office, PDF und Archive
- Browserbasierte Administrationsoberfläche und eine REST-API
- Rollen- und berechtigungsbasierte Filterung der Suchergebnisse
- LDAP-Authentifizierung sowie Single Sign-On mit OpenID Connect, SAML, SPNEGO und Microsoft Entra ID über Plugins
- Mehrsprachige Benutzeroberfläche und Textanalyse (mehr als 20 Sprachen)
- Ein Model-Context-Protocol-Server (MCP) für KI-Agenten über das Plugin [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp)
- Erweiterbar durch [Plugins](#plugins) für Datenspeicher, LLM-Anbieter, Single Sign-On, Speicher, Web-APIs, Skripte und Themes

Die folgenden KI-Funktionen sind [experimentell](https://fess.codelibs.org/de/stable/config/experimental-features.html) und standardmäßig deaktiviert:

- [AI-Suchmodus](https://fess.codelibs.org/de/stable/config/rag-chat.html): Chat-Antworten auf Grundlage Ihrer Suchergebnisse (RAG) mit Ollama, OpenAI, Google Gemini oder Amazon Bedrock
- [Semantische Suche](https://fess.codelibs.org/de/stable/config/search-semantic.html): Content-Chunking und Vektorsuche in Kombination mit der Stichwortsuche

## Installation

Neben dem Skript aus dem [Schnellstart](#schnellstart) können Sie die Compose-Dateien selbst ausführen oder ein Paket installieren.

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

Beim ersten Start werden die Images heruntergeladen. Warten Sie anschließend einige Minuten, bis die Dienste gestartet sind. Zum Beenden führen Sie `docker compose -f compose.yaml -f compose-opensearch3.yaml down` aus.

Unter Linux benötigt OpenSearch einen höheren Wert für `vm.max_map_count`; siehe [Installation mit Docker](https://fess.codelibs.org/de/stable/install/install-docker.html). Für andere Konfigurationen, einschließlich des AI-Suchmodus mit einem LLM, siehe die [Compose-Dateien in docker-fess](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose).

### ZIP-Paket

Sie benötigen Java 21. Laden Sie die ZIP-Datei von der [Releases-Seite](https://github.com/codelibs/fess/releases) herunter und führen Sie dann unter Linux als normaler Benutzer (nicht als `root`) Folgendes aus:

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup` lädt OpenSearch in das Fess-Verzeichnis herunter und installiert die Plugins, die Fess benötigt. Diese Einrichtung dient der Evaluierung: Der Befehl schaltet die Sicherheitsfunktionen von OpenSearch ab, machen Sie OpenSearch daher nicht in einem Netzwerk zugänglich.

Für macOS gibt es keinen offiziellen Build von OpenSearch, verwenden Sie dort Docker. Für Windows siehe die [Schnellstart-Anleitung](https://fess.codelibs.org/de/quick-start.html). Zum Produktivbetrieb, einschließlich der DEB- und RPM-Pakete, siehe die [Installationsanleitung](https://fess.codelibs.org/de/stable/install/index.html).

### Ihre erste Suche

1. Öffnen Sie die Administrationsoberfläche unter http://localhost:8080/admin/ und melden Sie sich als `admin` an. Wenn Sie das Schnellstart-Skript verwendet haben, nutzen Sie das ausgegebene Passwort; andernfalls lautet das Passwort `admin`, ändern Sie es daher.
2. Gehen Sie zu **Crawler** > **Web** (oder **Dateisystem**), erstellen Sie eine Crawl-Konfiguration und legen Sie für einen ersten Test eine kleine **Maximale Zugriffsanzahl** fest. Crawlen Sie nur Websites, für die Sie eine Erlaubnis zum Crawlen haben.
3. Gehen Sie zu **System** > **Scheduler** und starten Sie **Default Crawler**. Siehe die [Anleitung zum Scheduler](https://fess.codelibs.org/de/stable/admin/scheduler-guide.html).
4. Wenn der Crawl abgeschlossen ist, können Sie unter http://localhost:8080/ suchen.

![Administrationsoberfläche](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## Voraussetzungen

- Java 21 für die ZIP-, RPM- und DEB-Pakete
- OpenSearch als Suchmaschinen-Backend. Das Docker-Compose-Setup führt es in einem separaten Container aus; bei anderen Installationen richten Sie es separat ein.

Unterstützte Versionen und Einzelheiten zur Einrichtung finden Sie in der [Installationsanleitung](https://fess.codelibs.org/de/stable/install/index.html).

## Migration von einem anderen Suchanbieter

Siehe [MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md).

## Upgrade

Siehe [UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md).

## Plugins

Installieren Sie Plugins in der Administrationsoberfläche unter **System** > **Plugin**, im ZIP-Paket mit `bin/fess-setup install plugin <name>` oder in Docker über die Umgebungsvariable `FESS_PLUGINS`. Starten Sie Fess nach der Installation eines Plugins neu.

### Datenspeicher

Fess kann die folgenden [Speicherorte und APIs](https://fess.codelibs.org/de/stable/admin/dataconfig-guide.html) crawlen:

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [Datenbank](https://github.com/codelibs/fess-ds-db)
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

Amazon S3 und Google Cloud Storage werden als Dateisysteme gecrawlt; siehe [Speicher](#speicher).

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

### Speicher

 - [Amazon S3 und S3-kompatibler Speicher](https://github.com/codelibs/fess-storage-s3): `s3:`-Crawling und die Administrationsseite für den Speicher
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs): `gcs:`-Crawling und die Administrationsseite für den Speicher

### Web-API

 - [MCP-Server](https://github.com/codelibs/fess-webapp-mcp)
 - [v1-REST-API](https://github.com/codelibs/fess-webapp-v1-api)

### Crawler und Thumbnails

 - [Playwright-Crawler](https://github.com/codelibs/fess-crawler-playwright): crawlt Seiten, die JavaScript benötigen
 - [Playwright-Thumbnail-Generator](https://github.com/codelibs/fess-thumbnail-playwright)

### Themes

 - [fess-themes](https://github.com/codelibs/fess-themes): eine Sammlung von Themes, jeweils eine eigenständige Single-Page-App, die durch Hochladen einer ZIP-Datei in der Administrationsoberfläche installiert wird

### Skripte

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## Entwicklung

### Quellcode beziehen

1. Klonen Sie das Repository:
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. Importieren Sie es in Ihrer IDE als [Maven](https://maven.apache.org/)-Projekt.

Zum Bauen von Fess werden Java 21 und Maven benötigt.

### OpenSearch-Plugins einrichten

Führen Sie `antrun:run` aus, um die Plugins in das Verzeichnis plugins herunterzuladen:

    $ mvn antrun:run

### Fess ausführen

Führen Sie `org.codelibs.fess.FessBoot` in Ihrer IDE aus oder debuggen Sie die Klasse und öffnen Sie dann http://localhost:8080/.

### Paket bauen

Führen Sie das Goal `package` aus, um die Release-Datei in `target/releases` zu erzeugen:

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### Quellcode generieren

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### Integrationstests

Integrationstests setzen einen laufenden Fess-Server mit OpenSearch voraus.

1. Bauen Sie Fess:

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. Starten Sie OpenSearch. Fess liefert es nicht mit; dies ist das Image, das [der CI-Workflow](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml) verwendet:

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    Warten Sie, bis es antwortet:

        $ curl -s "http://localhost:9200/_cluster/health"

3. Starten Sie den Fess-Server:

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Warten Sie, bis Fess bereit ist (dies kann bis zu 60 Sekunden dauern). Sobald es bereit ist, liefert es eine JSON-Antwort:

        $ curl -s "http://localhost:8080/api/v2/health"

4. Führen Sie die Tests aus:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    So führen Sie einen einzelnen Testfall aus:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## Mitwirken

Beiträge sind willkommen. Wenn Sie einen Fehler finden oder sich eine Funktion wünschen, eröffnen Sie bitte ein [Issue](https://github.com/codelibs/fess/issues). Für Fragen und Diskussionen nutzen Sie das [Forum](https://discuss.codelibs.org/c/FessEN/). Pull Requests mit Korrekturen und Verbesserungen sind gern gesehen; bei größeren Änderungen wird empfohlen, zunächst das Vorgehen abzustimmen.

Formatieren Sie vor dem Commit den Code und die Lizenzheader:

    $ mvn formatter:format
    $ mvn license:format

### Eine Sprache hinzufügen

Fess ist internationalisiert. Um Beschriftungen und Meldungen für eine Sprache hinzuzufügen, übersetzen Sie die folgenden Properties-Dateien und benennen Sie sie mit Ihrem Sprachcode um (`fess_*_[lang].properties`):

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

Für die Analyse bei Suche und Indexierung gilt: Wenn [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) `lang_[lang]` für Ihre Sprache enthält, passen Sie den Analyzer entsprechend an. Einzelheiten zu Analyzern finden Sie in der [OpenSearch-Dokumentation](https://opensearch.org/docs/latest/analyzers/search-analyzers/). Pull Requests für neue Sprachen sind willkommen.

## Community und Support

- Website und Dokumentation: [fess.codelibs.org](https://fess.codelibs.org/de/)
- Fragen und Diskussionen: [discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- Fehlerberichte und Funktionswünsche: [GitHub Issues](https://github.com/codelibs/fess/issues)

## Verwendete Technologien

- [Lasta Di](https://github.com/lastaflute/lasta-di): DI-Container
- [LastaFlute](https://github.com/lastaflute/lastaflute): Web-Framework
- [Lasta Job](https://github.com/lastaflute/lasta-job): Job-Scheduler
- [Fess Crawler](https://github.com/codelibs/fess-crawler): Web-Crawler
- [OpenSearch](https://opensearch.org/): Suchmaschine

## Lizenz

Fess wird unter der [Apache License 2.0](../../LICENSE) vertrieben.
