# Fess: servidor de busca corporativa
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | [日本語](../ja/README.md) | [简体中文](../zh-CN/README.md) | [Español](../es/README.md) | Português | [Français](../fr/README.md) | [Deutsch](../de/README.md) | [한국어](../ko/README.md)

O Fess é um servidor de busca de código aberto que você mesmo executa. Ele rastreia sites, servidores de arquivos, bancos de dados e aplicações SaaS, e permite pesquisar esse conteúdo por uma interface web e por uma API REST.

![Pesquisa no Fess](../images/fess-search.gif)

[Demonstração](https://search.n2sm.co.jp/) | [Documentação](https://fess.codelibs.org/) | [Fórum](https://discuss.codelibs.org/c/FessEN/)

## Início rápido

Com o [Docker](https://docs.docker.com/get-docker/) e o Docker Compose 2.24.4 ou posterior:

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh | bash -s -- --sample
```

Esse comando inicia o Fess e o OpenSearch a partir de `./fess-docker`, rastreia até 50 páginas da documentação do Fess para que haja algo para pesquisar e exibe a URL e a senha de administrador. Para ler o script antes de executá-lo e conhecer suas opções, consulte [Quick Install](https://github.com/codelibs/docker-fess#quick-install). No Linux, o OpenSearch precisa de um valor maior de `vm.max_map_count`; se o valor for insuficiente, o script é interrompido e exibe o comando para defini-lo.

## Visão geral

O Fess é um servidor de busca corporativa que pode ser instalado e executado em qualquer plataforma com um ambiente de execução Java. Ele é construído sobre o [OpenSearch](https://github.com/opensearch-project/OpenSearch), mas não é necessário conhecer o OpenSearch previamente: o Fess é configurado por uma interface de administração no navegador.

Um rastreador integrado coleta documentos de [sites](https://fess.codelibs.org/stable/admin/webconfig-guide.html) e [sistemas de arquivos](https://fess.codelibs.org/stable/admin/fileconfig-guide.html), e os [plugins de armazenamento de dados](#armazenamento-de-dados) adicionam fontes como bancos de dados, armazenamento em nuvem e aplicações SaaS. Há suporte a muitos formatos de arquivo, incluindo Microsoft Office, PDF e arquivos ZIP.

O [Fess Site Search](https://github.com/codelibs/fess-site-search) é uma alternativa gratuita ao Google Site Search que você pode incorporar ao seu próprio site. Ele usa a API de busca v1, portanto instale o plugin [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api). Para mais detalhes, consulte a [documentação do FSS JS Generator](https://fss-generator.codelibs.org/docs/manual).

## Funcionalidades

- Busca de texto completo com facetas, ordenação e sugestões de pesquisa
- Rastreadores para sites e sistemas de arquivos (locais, SMB, FTP), além de plugins de armazenamento de dados para bancos de dados, armazenamento em nuvem e SaaS
- Suporte a muitos formatos de documento, incluindo Microsoft Office, PDF e arquivos compactados
- Interface de administração no navegador e uma API REST
- Filtragem dos resultados da busca com base em papéis e permissões
- Autenticação LDAP e login único (SSO) com OpenID Connect, SAML, SPNEGO e Microsoft Entra ID por meio de plugins
- Interface de usuário e análise de texto multilíngues (mais de 20 idiomas)
- Um servidor do Model Context Protocol (MCP) para agentes de IA, por meio do plugin [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp)
- Extensível por meio de [plugins](#plugins) para armazenamento de dados, provedores de LLM, login único, armazenamento, APIs web, scripts e temas

Os recursos de IA a seguir são [experimentais](https://fess.codelibs.org/stable/config/experimental-features.html) e vêm desativados por padrão:

- [Modo de busca com IA](https://fess.codelibs.org/stable/config/rag-chat.html): respostas em formato de chat baseadas nos resultados da busca (RAG), usando Ollama, OpenAI, Google Gemini ou Amazon Bedrock
- [Busca semântica](https://fess.codelibs.org/stable/config/search-semantic.html): divisão do conteúdo em trechos (chunking) e busca vetorial combinadas com a busca por palavras-chave

## Instalação

Além do script do [Início rápido](#início-rápido), você pode executar os arquivos do Compose por conta própria ou instalar um pacote.

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

A primeira execução baixa as imagens. Depois, aguarde alguns minutos até que os serviços sejam iniciados. Para interrompê-los, execute `docker compose -f compose.yaml -f compose-opensearch3.yaml down`.

No Linux, o OpenSearch precisa de um valor maior de `vm.max_map_count`; consulte [Instalação com Docker](https://fess.codelibs.org/stable/install/install-docker.html). Para outras configurações, incluindo o modo de busca com IA com um LLM, consulte os [arquivos do Compose no docker-fess](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose).

### Pacote ZIP

Você precisa do Java 21. Baixe o arquivo ZIP na [página de Releases](https://github.com/codelibs/fess/releases) e execute o seguinte no Linux como um usuário comum (não como `root`):

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

O `bin/fess-setup` baixa o OpenSearch no diretório do Fess e instala os plugins que o Fess exige. Essa configuração serve para avaliação: o comando desativa a segurança do OpenSearch, portanto não exponha o OpenSearch a uma rede.

O OpenSearch não tem uma compilação oficial para macOS, então use o Docker nesse sistema. Para Windows, consulte o [Guia de início rápido](https://fess.codelibs.org/quick-start.html). Para uso em produção, incluindo os pacotes DEB e RPM, consulte o [Guia de instalação](https://fess.codelibs.org/stable/install/index.html).

### Sua primeira pesquisa

1. Abra a interface de administração em http://localhost:8080/admin/ e faça login como `admin`. Se você usou o script do Início rápido, use a senha exibida por ele; caso contrário, a senha é `admin`, portanto altere-a.
2. Acesse **Rastreador** > **Web** (ou **Sistema de arquivos**), crie uma configuração de rastreamento e defina um **Número máximo de acessos** pequeno para um primeiro teste. Rastreie somente os sites que você tem permissão para rastrear.
3. Acesse **Sistema** > **Agendador** e inicie o **Default Crawler**. Consulte o [guia do agendador](https://fess.codelibs.org/stable/admin/scheduler-guide.html).
4. Quando o rastreamento terminar, faça pesquisas em http://localhost:8080/.

![Interface de administração](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## Requisitos

- Java 21, para os pacotes ZIP, RPM e DEB
- OpenSearch como mecanismo de busca de backend. A configuração com Docker Compose o executa em um contêiner separado; em outras instalações, você deve configurá-lo separadamente.

Consulte o [Guia de instalação](https://fess.codelibs.org/stable/install/index.html) para conhecer as versões compatíveis e os detalhes de configuração.

## Migração de outro provedor de busca

Consulte [MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md).

## Atualização

Consulte [UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md).

## Plugins

Instale plugins em **Sistema** > **Plugin** na interface de administração, com `bin/fess-setup install plugin <name>` no pacote ZIP ou com a variável de ambiente `FESS_PLUGINS` no Docker. Reinicie o Fess depois de instalar um plugin.

### Armazenamento de dados

O Fess pode rastrear os seguintes [locais de armazenamento e APIs](https://fess.codelibs.org/stable/admin/dataconfig-guide.html):

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [Banco de dados](https://github.com/codelibs/fess-ds-db)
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

O Amazon S3 e o Google Cloud Storage são rastreados como sistemas de arquivos; consulte [Armazenamento](#armazenamento).

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### Login único (SSO)

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### Armazenamento

 - [Amazon S3 e armazenamento compatível com S3](https://github.com/codelibs/fess-storage-s3): rastreamento `s3:` e a página de administração de armazenamento
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs): rastreamento `gcs:` e a página de administração de armazenamento

### API web

 - [Servidor MCP](https://github.com/codelibs/fess-webapp-mcp)
 - [API REST v1](https://github.com/codelibs/fess-webapp-v1-api)

### Rastreador e miniaturas

 - [Rastreador Playwright](https://github.com/codelibs/fess-crawler-playwright): rastreia páginas que precisam de JavaScript
 - [Gerador de miniaturas Playwright](https://github.com/codelibs/fess-thumbnail-playwright)

### Temas

 - [fess-themes](https://github.com/codelibs/fess-themes): uma coleção de temas, cada um deles uma aplicação de página única autocontida, instalada com o envio de um ZIP na interface de administração

### Scripts

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## Desenvolvimento

### Obter o código-fonte

1. Clone o repositório:
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. Importe-o como um projeto [Maven](https://maven.apache.org/) na sua IDE.

Para compilar o Fess, são necessários o Java 21 e o Maven.

### Configurar os plugins do OpenSearch

Execute `antrun:run` para baixar os plugins no diretório plugins:

    $ mvn antrun:run

### Executar o Fess

Execute ou depure `org.codelibs.fess.FessBoot` na sua IDE e, em seguida, abra http://localhost:8080/.

### Gerar um pacote

Execute o goal `package` para criar o arquivo de release em `target/releases`:

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### Gerar código-fonte

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### Testes de integração

Os testes de integração exigem um servidor Fess em execução com o OpenSearch.

1. Compile o Fess:

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. Inicie o OpenSearch. O Fess não o inclui; esta é a imagem usada pelo [workflow de CI](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml):

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    Aguarde até que ele responda:

        $ curl -s "http://localhost:9200/_cluster/health"

3. Inicie o servidor Fess:

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Aguarde até que o Fess esteja pronto (isso pode levar até 60 segundos). Quando estiver pronto, ele retorna uma resposta JSON:

        $ curl -s "http://localhost:8080/api/v2/health"

4. Execute os testes:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    Para executar um único caso de teste:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## Como contribuir

Contribuições são bem-vindas. Se você encontrar um bug ou quiser solicitar uma funcionalidade, abra uma [issue](https://github.com/codelibs/fess/issues). Para dúvidas e discussões, use o [fórum](https://discuss.codelibs.org/c/FessEN/). Pull requests com correções e melhorias são muito apreciados; para mudanças maiores, recomenda-se discutir a abordagem antes.

Antes de fazer o commit, formate o código e os cabeçalhos de licença:

    $ mvn formatter:format
    $ mvn license:format

### Adicionar um idioma

O Fess é internacionalizado. Para adicionar rótulos e mensagens para um idioma, traduza os arquivos de propriedades abaixo e renomeie-os com o código do seu idioma (`fess_*_[lang].properties`):

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

Quanto à análise para busca e indexação, se o [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) contiver `lang_[lang]` para o seu idioma, ajuste o analisador de acordo. Consulte a [documentação do OpenSearch](https://opensearch.org/docs/latest/analyzers/search-analyzers/) sobre analisadores para mais detalhes. Pull requests para novos idiomas são bem-vindos.

## Comunidade e suporte

- Site e documentação: [fess.codelibs.org](https://fess.codelibs.org/)
- Dúvidas e discussões: [discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- Relatos de bugs e solicitações de funcionalidades: [GitHub Issues](https://github.com/codelibs/fess/issues)

## Tecnologias utilizadas

- [Lasta Di](https://github.com/lastaflute/lasta-di): contêiner de DI
- [LastaFlute](https://github.com/lastaflute/lastaflute): framework web
- [Lasta Job](https://github.com/lastaflute/lasta-job): agendador de jobs
- [Fess Crawler](https://github.com/codelibs/fess-crawler): rastreador web
- [OpenSearch](https://opensearch.org/): mecanismo de busca

## Licença

O Fess é distribuído sob a [Apache License 2.0](../../LICENSE).
