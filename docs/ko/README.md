# Fess: 엔터프라이즈 검색 서버
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | [日本語](../ja/README.md) | [简体中文](../zh-CN/README.md) | [Español](../es/README.md) | [Português](../pt-BR/README.md) | [Français](../fr/README.md) | [Deutsch](../de/README.md) | 한국어

Fess는 직접 운영하는 오픈 소스 검색 서버입니다. 웹사이트, 파일 서버, 데이터베이스, SaaS 애플리케이션을 크롤링하고, 웹 UI와 REST API를 통해 검색할 수 있습니다.

![Fess에서 검색](../images/fess-search.gif)

[데모](https://search.n2sm.co.jp/) | [문서](https://fess.codelibs.org/ko/) | [포럼](https://discuss.codelibs.org/c/FessEN/)

## 빠른 시작

[Docker](https://docs.docker.com/get-docker/)와 Docker Compose 2.24.4 이상이 있으면 다음 명령을 실행합니다.

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh |
    FESS_SAMPLE_URL=https://fess.codelibs.org/ko/stable/admin/index.html bash -s -- --sample
```

이 명령은 `./fess-docker`에서 Fess와 OpenSearch를 시작하고, 검색할 대상이 있도록 Fess 문서를 최대 50페이지 크롤링한 다음, URL과 관리자 비밀번호를 출력합니다. 실행하기 전에 스크립트를 읽어 보거나 옵션을 확인하려면 [Quick Install](https://github.com/codelibs/docker-fess#quick-install)을 참조하세요. Linux에서는 OpenSearch를 위해 더 큰 `vm.max_map_count` 값이 필요합니다. 값이 부족하면 스크립트가 중단되고 값을 설정하는 명령을 출력합니다.

## 개요

Fess는 Java 런타임이 있는 모든 플랫폼에 설치하여 실행할 수 있는 엔터프라이즈 검색 서버입니다. [OpenSearch](https://github.com/opensearch-project/OpenSearch)를 기반으로 하지만 OpenSearch에 대한 사전 지식은 필요하지 않습니다. Fess는 브라우저 기반 관리 UI에서 설정합니다.

내장 크롤러가 [웹사이트](https://fess.codelibs.org/ko/stable/admin/webconfig-guide.html)와 [파일 시스템](https://fess.codelibs.org/ko/stable/admin/fileconfig-guide.html)에서 문서를 수집하며, [데이터 저장소 플러그인](#데이터-저장소)으로 데이터베이스, 클라우드 스토리지, SaaS 애플리케이션 등의 소스를 추가할 수 있습니다. Microsoft Office, PDF, ZIP 아카이브를 비롯한 다양한 파일 형식을 지원합니다.

[Fess Site Search](https://github.com/codelibs/fess-site-search)는 자신의 웹사이트에 삽입할 수 있는 Google Site Search의 무료 대안입니다. v1 검색 API를 사용하므로 [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) 플러그인을 설치하세요. 자세한 내용은 [FSS JS Generator 문서](https://fss-generator.codelibs.org/docs/manual)를 참조하세요.

## 기능

- 패싯, 정렬, 검색어 제안을 지원하는 전문 검색
- 웹사이트 및 파일 시스템(로컬, SMB, FTP)용 크롤러와 데이터베이스, 클라우드 스토리지, SaaS용 데이터 저장소 플러그인
- Microsoft Office, PDF, 아카이브를 비롯한 다양한 문서 형식 지원
- 브라우저 기반 관리 UI와 REST API
- 역할 및 권한에 따른 검색 결과 필터링
- LDAP 인증, 그리고 플러그인을 통한 OpenID Connect, SAML, SPNEGO, Microsoft Entra ID 싱글 사인온
- 다국어 사용자 인터페이스와 텍스트 분석(20개 이상의 언어)
- [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp) 플러그인을 통한 AI 에이전트용 Model Context Protocol(MCP) 서버
- 데이터 저장소, LLM 제공자, 싱글 사인온, 스토리지, 웹 API, 스크립트, 테마용 [플러그인](#플러그인)을 통한 확장

다음 AI 기능은 [실험적(Experimental) 기능](https://fess.codelibs.org/ko/stable/config/experimental-features.html)이며 기본적으로 비활성화되어 있습니다.

- [AI 검색 모드](https://fess.codelibs.org/ko/stable/config/rag-chat.html): 검색 결과를 바탕으로 한 채팅 답변(RAG). Ollama, OpenAI, Google Gemini 또는 Amazon Bedrock을 사용합니다
- [시맨틱 검색](https://fess.codelibs.org/ko/stable/config/search-semantic.html): 콘텐츠 청킹과 벡터 검색을 키워드 검색과 결합합니다

## 설치

[빠른 시작](#빠른-시작) 스크립트 외에도, Compose 파일을 직접 실행하거나 패키지를 설치할 수 있습니다.

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

처음 실행할 때는 이미지를 다운로드합니다. 그런 다음 서비스가 시작될 때까지 몇 분 정도 기다리세요. 중지하려면 `docker compose -f compose.yaml -f compose-opensearch3.yaml down`을 실행합니다.

Linux에서는 OpenSearch를 위해 더 큰 `vm.max_map_count` 값이 필요합니다. [Docker 설치](https://fess.codelibs.org/ko/stable/install/install-docker.html)를 참조하세요. LLM을 사용하는 AI 검색 모드를 비롯한 다른 구성은 [docker-fess의 Compose 파일](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose)을 참조하세요.

### ZIP 패키지

Java 21이 필요합니다. [Releases 페이지](https://github.com/codelibs/fess/releases)에서 ZIP 파일을 다운로드한 다음, Linux에서 일반 사용자(`root` 아님)로 다음을 실행합니다.

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup`은 OpenSearch를 Fess 디렉터리에 다운로드하고 Fess에 필요한 플러그인을 설치합니다. 이 구성은 평가용입니다. 이 명령은 OpenSearch 보안 기능을 끄므로 OpenSearch를 네트워크에 노출하지 마세요.

OpenSearch는 macOS용 공식 빌드가 없으므로 macOS에서는 Docker를 사용하세요. Windows는 [빠른 구축 가이드](https://fess.codelibs.org/ko/quick-start.html)를 참조하세요. DEB 및 RPM 패키지를 포함한 운영 환경에서의 사용은 [설치 가이드](https://fess.codelibs.org/ko/stable/install/index.html)를 참조하세요.

### 첫 번째 검색

1. <http://localhost:8080/admin/>에서 관리 UI를 열고 `admin`으로 로그인합니다. 빠른 시작 스크립트를 사용했다면 스크립트가 출력한 비밀번호를 사용하고, 그렇지 않으면 비밀번호가 `admin`이므로 변경하세요.
2. **크롤러** > **웹**(또는 **파일 시스템**)으로 이동하여 크롤링 설정을 만들고, 첫 번째 테스트에서는 **최대 접근 횟수**를 작게 설정합니다. 크롤링이 허용된 사이트만 크롤링하세요.
3. **시스템** > **스케줄러**로 이동하여 **Default Crawler**를 시작합니다. [스케줄러 가이드](https://fess.codelibs.org/ko/stable/admin/scheduler-guide.html)를 참조하세요.
4. 크롤링이 끝나면 <http://localhost:8080/>에서 검색합니다.

![관리 UI](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## 요구 사항

- ZIP, RPM, DEB 패키지의 경우 Java 21
- 검색 엔진 백엔드로 OpenSearch. Docker Compose 구성에서는 별도의 컨테이너에서 실행되며, 다른 설치 방식에서는 별도로 구성해야 합니다.

지원 버전과 구성에 대한 자세한 내용은 [설치 가이드](https://fess.codelibs.org/ko/stable/install/index.html)를 참조하세요.

## 다른 검색 제공자에서 마이그레이션

[MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md)를 참조하세요.

## 업그레이드

[UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md)를 참조하세요.

## 플러그인

플러그인은 관리 UI의 **시스템** > **플러그인**에서 설치하거나, ZIP 패키지에서는 `bin/fess-setup install plugin <name>`으로, Docker에서는 `FESS_PLUGINS` 환경 변수로 설치합니다. 플러그인을 설치한 후에는 Fess를 다시 시작하세요.

### 데이터 저장소

Fess는 다음 [저장 위치와 API](https://fess.codelibs.org/ko/stable/admin/dataconfig-guide.html)를 크롤링할 수 있습니다.

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [데이터베이스](https://github.com/codelibs/fess-ds-db)
 - [Dropbox](https://github.com/codelibs/fess-ds-dropbox)
 - [Git](https://github.com/codelibs/fess-ds-git)
 - [Google Drive](https://github.com/codelibs/fess-ds-gsuite)
 - [JSON](https://github.com/codelibs/fess-ds-json)
 - [Microsoft 365(OneDrive, Teams, OneNote, SharePoint Online)](https://github.com/codelibs/fess-ds-microsoft365)
 - [Notion](https://github.com/codelibs/fess-ds-notion)
 - [Salesforce](https://github.com/codelibs/fess-ds-salesforce)
 - [SharePoint Server](https://github.com/codelibs/fess-ds-sharepoint)
 - [Slack](https://github.com/codelibs/fess-ds-slack)
 - [Wikipedia](https://github.com/codelibs/fess-ds-wikipedia)

Amazon S3와 Google Cloud Storage는 파일 시스템으로 크롤링합니다. [스토리지](#스토리지)를 참조하세요.

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### 싱글 사인온

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### 스토리지

 - [Amazon S3 및 S3 호환 스토리지](https://github.com/codelibs/fess-storage-s3): `s3:` 크롤링과 스토리지 관리 페이지
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs): `gcs:` 크롤링과 스토리지 관리 페이지

### 웹 API

 - [MCP 서버](https://github.com/codelibs/fess-webapp-mcp)
 - [v1 REST API](https://github.com/codelibs/fess-webapp-v1-api)

### 크롤러와 섬네일

 - [Playwright 크롤러](https://github.com/codelibs/fess-crawler-playwright): JavaScript가 필요한 페이지를 크롤링합니다
 - [Playwright 섬네일 생성기](https://github.com/codelibs/fess-thumbnail-playwright)

### 테마

 - [fess-themes](https://github.com/codelibs/fess-themes): 테마 모음입니다. 각 테마는 독립된 싱글 페이지 앱이며, 관리 UI에서 ZIP 파일을 업로드하여 설치합니다

### 스크립트

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## 개발

### 소스 코드 받기

1. 저장소를 클론합니다.
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. IDE에서 [Maven](https://maven.apache.org/) 프로젝트로 가져옵니다.

Fess를 빌드하려면 Java 21과 Maven이 필요합니다.

### OpenSearch 플러그인 설정

`antrun:run`을 실행하여 plugins 디렉터리에 플러그인을 다운로드합니다.

    $ mvn antrun:run

### Fess 실행

IDE에서 `org.codelibs.fess.FessBoot`를 실행하거나 디버그한 다음 <http://localhost:8080/>을 엽니다.

### 패키지 빌드

`package` 골을 실행하여 `target/releases`에 릴리스 파일을 만듭니다.

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### 소스 코드 생성

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### 통합 테스트

통합 테스트에는 OpenSearch와 함께 실행 중인 Fess 서버가 필요합니다.

1. Fess를 빌드합니다.

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. OpenSearch를 시작합니다. Fess에는 OpenSearch가 포함되어 있지 않습니다. 다음은 [CI 워크플로](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml)가 사용하는 이미지입니다.

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    응답할 때까지 기다립니다.

        $ curl -s "http://localhost:9200/_cluster/health"

3. Fess 서버를 시작합니다.

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Fess가 준비될 때까지 기다립니다(최대 60초가 걸릴 수 있습니다). 준비되면 JSON 응답을 반환합니다.

        $ curl -s "http://localhost:8080/api/v2/health"

4. 테스트를 실행합니다.

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    테스트 케이스 하나만 실행하려면 다음과 같이 합니다.

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## 기여하기

기여를 환영합니다. 버그를 발견했거나 기능을 요청하려면 [이슈](https://github.com/codelibs/fess/issues)를 등록해 주세요. 질문과 토론은 [포럼](https://discuss.codelibs.org/c/FessEN/)을 이용해 주세요. 수정과 개선을 위한 풀 리퀘스트를 환영합니다. 규모가 큰 변경은 먼저 접근 방법을 논의하는 것을 권장합니다.

커밋하기 전에 코드와 라이선스 헤더의 서식을 맞춰 주세요.

    $ mvn formatter:format
    $ mvn license:format

### 언어 추가

Fess는 국제화를 지원합니다. 특정 언어의 레이블과 메시지를 추가하려면 아래 속성 파일을 번역하고 해당 언어 코드를 사용해 파일 이름을 바꿉니다(`fess_*_[lang].properties`).

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

검색 및 인덱스 분석의 경우, [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json)에 해당 언어의 `lang_[lang]`이 있으면 분석기를 그에 맞게 조정하세요. 분석기에 대한 자세한 내용은 [OpenSearch 문서](https://opensearch.org/docs/latest/analyzers/search-analyzers/)를 참조하세요. 새 언어를 추가하는 풀 리퀘스트를 환영합니다.

## 커뮤니티 및 지원

- 웹사이트 및 문서: [fess.codelibs.org](https://fess.codelibs.org/ko/)
- 질문 및 토론: [discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- 버그 신고 및 기능 요청: [GitHub Issues](https://github.com/codelibs/fess/issues)

## 사용 기술

- [Lasta Di](https://github.com/lastaflute/lasta-di): DI 컨테이너
- [LastaFlute](https://github.com/lastaflute/lastaflute): 웹 프레임워크
- [Lasta Job](https://github.com/lastaflute/lasta-job): 작업 스케줄러
- [Fess Crawler](https://github.com/codelibs/fess-crawler): 웹 크롤러
- [OpenSearch](https://opensearch.org/): 검색 엔진

## 라이선스

Fess는 [Apache License 2.0](../../LICENSE)에 따라 배포됩니다.
