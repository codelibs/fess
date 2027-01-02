# Fess : serveur de recherche d'entreprise
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | [日本語](../ja/README.md) | [简体中文](../zh-CN/README.md) | [Español](../es/README.md) | [Português](../pt-BR/README.md) | Français | [Deutsch](../de/README.md) | [한국어](../ko/README.md)

Fess est un serveur de recherche open source que vous exécutez vous-même. Il explore des sites web, des serveurs de fichiers, des bases de données et des applications SaaS, et permet d'y effectuer des recherches depuis une interface web et une API REST.

![Recherche dans Fess](../images/fess-search.gif)

[Démo](https://search.n2sm.co.jp/) | [Documentation](https://fess.codelibs.org/fr/) | [Forum](https://discuss.codelibs.org/c/FessEN/)

## Démarrage rapide

Avec [Docker](https://docs.docker.com/get-docker/) et Docker Compose 2.24.4 ou une version ultérieure :

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh |
    FESS_SAMPLE_URL=https://fess.codelibs.org/fr/stable/admin/index.html bash -s -- --sample
```

Cette commande démarre Fess et OpenSearch depuis `./fess-docker`, explore jusqu'à 50 pages de la documentation de Fess afin qu'il y ait du contenu à rechercher, puis affiche l'URL et le mot de passe administrateur. Pour lire le script avant de l'exécuter et connaître ses options, consultez [Quick Install](https://github.com/codelibs/docker-fess#quick-install). Sous Linux, OpenSearch nécessite une valeur plus élevée de `vm.max_map_count` ; si elle est insuffisante, le script s'arrête et affiche la commande permettant de la définir.

## Présentation

Fess est un serveur de recherche d'entreprise que vous pouvez installer et exécuter sur toute plateforme disposant d'un environnement d'exécution Java. Il repose sur [OpenSearch](https://github.com/opensearch-project/OpenSearch), mais aucune connaissance préalable d'OpenSearch n'est requise : Fess se configure depuis une interface d'administration accessible dans le navigateur.

Un robot d'exploration intégré collecte les documents des [sites web](https://fess.codelibs.org/fr/stable/admin/webconfig-guide.html) et des [systèmes de fichiers](https://fess.codelibs.org/fr/stable/admin/fileconfig-guide.html), et les [plugins de magasin de données](#magasin-de-données) ajoutent des sources telles que des bases de données, des stockages cloud et des applications SaaS. De nombreux formats de fichiers sont pris en charge, notamment Microsoft Office, PDF et les archives ZIP.

[Fess Site Search](https://github.com/codelibs/fess-site-search) est une alternative gratuite à Google Site Search que vous pouvez intégrer à votre propre site web. Il utilise l'API de recherche v1 : installez donc le plugin [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api). Pour plus de détails, consultez la [documentation de FSS JS Generator](https://fss-generator.codelibs.org/docs/manual).

## Fonctionnalités

- Recherche en texte intégral avec facettes, tri et suggestions de recherche
- Robots d'exploration pour les sites web et les systèmes de fichiers (locaux, SMB, FTP), ainsi que des plugins de magasin de données pour les bases de données, les stockages cloud et les services SaaS
- Prise en charge de nombreux formats de documents, notamment Microsoft Office, PDF et les archives
- Interface d'administration accessible dans le navigateur et API REST
- Filtrage des résultats de recherche en fonction des rôles et des permissions
- Authentification LDAP, et authentification unique (SSO) avec OpenID Connect, SAML, SPNEGO et Microsoft Entra ID au moyen de plugins
- Interface utilisateur et analyse de texte multilingues (plus de 20 langues)
- Serveur Model Context Protocol (MCP) pour les agents d'IA, au moyen du plugin [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp)
- Extensible au moyen de [plugins](#plugins) pour les magasins de données, les fournisseurs de LLM, l'authentification unique, le stockage, les API web, les scripts et les thèmes

Les fonctionnalités d'IA suivantes sont [expérimentales](https://fess.codelibs.org/fr/stable/config/experimental-features.html) et désactivées par défaut :

- [Mode de recherche IA](https://fess.codelibs.org/fr/stable/config/rag-chat.html) : réponses conversationnelles fondées sur vos résultats de recherche (RAG), avec Ollama, OpenAI, Google Gemini ou Amazon Bedrock
- [Recherche sémantique](https://fess.codelibs.org/fr/stable/config/search-semantic.html) : découpage du contenu en fragments (chunking) et recherche vectorielle combinés à la recherche par mots-clés

## Installation

Outre le script de [Démarrage rapide](#démarrage-rapide), vous pouvez exécuter vous-même les fichiers Compose ou installer un paquet.

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

La première exécution télécharge les images. Attendez ensuite quelques minutes que les services démarrent. Pour les arrêter, exécutez `docker compose -f compose.yaml -f compose-opensearch3.yaml down`.

Sous Linux, OpenSearch nécessite une valeur plus élevée de `vm.max_map_count` ; consultez [Installation avec Docker](https://fess.codelibs.org/fr/stable/install/install-docker.html). Pour d'autres configurations, y compris le mode de recherche IA avec un LLM, consultez les [fichiers Compose de docker-fess](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose).

### Paquet ZIP

Java 21 est nécessaire. Téléchargez le fichier ZIP depuis la [page des versions](https://github.com/codelibs/fess/releases), puis exécutez les commandes suivantes sous Linux en tant qu'utilisateur ordinaire (et non `root`) :

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup` télécharge OpenSearch dans le répertoire de Fess et installe les plugins requis par Fess. Cette configuration est destinée à l'évaluation : la commande désactive la sécurité d'OpenSearch, n'exposez donc pas OpenSearch à un réseau.

OpenSearch ne propose pas de version officielle pour macOS ; utilisez Docker sur ce système. Pour Windows, consultez le [Guide de démarrage rapide](https://fess.codelibs.org/fr/quick-start.html). Pour une utilisation en production, y compris avec les paquets DEB et RPM, consultez le [Guide d'installation](https://fess.codelibs.org/fr/stable/install/index.html).

### Votre première recherche

1. Ouvrez l'interface d'administration à l'adresse http://localhost:8080/admin/ et connectez-vous en tant que `admin`. Si vous avez utilisé le script de Démarrage rapide, saisissez le mot de passe qu'il a affiché ; sinon, le mot de passe est `admin`, modifiez-le donc.
2. Accédez à **Robot d'exploration** > **Web** (ou **Système de fichiers**), créez une configuration d'exploration et définissez un **Nombre d'accès maximum** faible pour un premier test. N'explorez que les sites que vous êtes autorisé à explorer.
3. Accédez à **Système** > **Planificateur** et démarrez **Default Crawler**. Consultez le [guide du planificateur](https://fess.codelibs.org/fr/stable/admin/scheduler-guide.html).
4. Une fois l'exploration terminée, effectuez des recherches à l'adresse http://localhost:8080/.

![Interface d'administration](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## Configuration requise

- Java 21, pour les paquets ZIP, RPM et DEB
- OpenSearch comme moteur de recherche en arrière-plan. La configuration Docker Compose l'exécute dans un conteneur distinct ; pour les autres installations, vous le mettez en place séparément.

Consultez le [Guide d'installation](https://fess.codelibs.org/fr/stable/install/index.html) pour connaître les versions prises en charge et les détails de mise en place.

## Migration depuis un autre fournisseur de recherche

Consultez [MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md).

## Mise à niveau

Consultez [UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md).

## Plugins

Installez les plugins depuis **Système** > **Plugin** dans l'interface d'administration, avec `bin/fess-setup install plugin <name>` dans le paquet ZIP, ou avec la variable d'environnement `FESS_PLUGINS` sous Docker. Redémarrez Fess après l'installation d'un plugin.

### Magasin de données

Fess peut explorer les [emplacements de stockage et API](https://fess.codelibs.org/fr/stable/admin/dataconfig-guide.html) suivants :

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [Base de données](https://github.com/codelibs/fess-ds-db)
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

Amazon S3 et Google Cloud Storage sont explorés comme des systèmes de fichiers ; consultez [Stockage](#stockage).

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### Authentification unique

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### Stockage

 - [Amazon S3 et stockages compatibles S3](https://github.com/codelibs/fess-storage-s3) : exploration `s3:` et page d'administration du stockage
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs) : exploration `gcs:` et page d'administration du stockage

### API web

 - [Serveur MCP](https://github.com/codelibs/fess-webapp-mcp)
 - [API REST v1](https://github.com/codelibs/fess-webapp-v1-api)

### Robot d'exploration et miniatures

 - [Robot d'exploration Playwright](https://github.com/codelibs/fess-crawler-playwright) : explore les pages qui nécessitent JavaScript
 - [Générateur de miniatures Playwright](https://github.com/codelibs/fess-thumbnail-playwright)

### Thèmes

 - [fess-themes](https://github.com/codelibs/fess-themes) : une collection de thèmes, chacun étant une application monopage autonome que l'on installe en téléversant un ZIP dans l'interface d'administration

### Scripts

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## Développement

### Obtenir le code source

1. Clonez le dépôt :
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. Importez-le dans votre IDE en tant que projet [Maven](https://maven.apache.org/).

La compilation de Fess nécessite Java 21 et Maven.

### Installer les plugins OpenSearch

Exécutez `antrun:run` pour télécharger les plugins dans le répertoire plugins :

    $ mvn antrun:run

### Lancer Fess

Exécutez ou déboguez `org.codelibs.fess.FessBoot` dans votre IDE, puis ouvrez http://localhost:8080/.

### Construire un paquet

Exécutez le goal `package` pour créer le fichier de distribution dans `target/releases` :

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### Générer le code source

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### Tests d'intégration

Les tests d'intégration nécessitent un serveur Fess en cours d'exécution avec OpenSearch.

1. Compilez Fess :

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. Démarrez OpenSearch. Fess ne l'intègre pas ; voici l'image utilisée par [le workflow de CI](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml) :

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    Attendez qu'il réponde :

        $ curl -s "http://localhost:9200/_cluster/health"

3. Démarrez le serveur Fess :

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Attendez que Fess soit prêt (cela peut prendre jusqu'à 60 secondes). Il renvoie une réponse JSON lorsqu'il est prêt :

        $ curl -s "http://localhost:8080/api/v2/health"

4. Exécutez les tests :

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    Pour exécuter un seul cas de test :

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## Contribuer

Les contributions sont les bienvenues. Si vous trouvez un bogue ou souhaitez demander une fonctionnalité, veuillez ouvrir une [issue](https://github.com/codelibs/fess/issues). Pour les questions et les discussions, utilisez le [forum](https://discuss.codelibs.org/c/FessEN/). Les pull requests apportant des corrections et des améliorations sont appréciées ; pour les changements importants, il est recommandé de discuter d'abord de l'approche.

Avant de faire un commit, formatez le code et les en-têtes de licence :

    $ mvn formatter:format
    $ mvn license:format

### Ajouter une langue

Fess est internationalisé. Pour ajouter les libellés et les messages d'une langue, traduisez les fichiers de propriétés ci-dessous et renommez-les avec le code de votre langue (`fess_*_[lang].properties`) :

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

Pour l'analyse lors de la recherche et de l'indexation, si [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) contient `lang_[lang]` pour votre langue, ajustez l'analyseur en conséquence. Consultez la [documentation d'OpenSearch](https://opensearch.org/docs/latest/analyzers/search-analyzers/) sur les analyseurs pour plus de détails. Les pull requests ajoutant de nouvelles langues sont les bienvenues.

## Communauté et assistance

- Site web et documentation : [fess.codelibs.org](https://fess.codelibs.org/fr/)
- Questions et discussions : [discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- Signalement de bogues et demandes de fonctionnalités : [GitHub Issues](https://github.com/codelibs/fess/issues)

## Technologies utilisées

- [Lasta Di](https://github.com/lastaflute/lasta-di) : conteneur DI
- [LastaFlute](https://github.com/lastaflute/lastaflute) : framework web
- [Lasta Job](https://github.com/lastaflute/lasta-job) : planificateur de tâches
- [Fess Crawler](https://github.com/codelibs/fess-crawler) : robot d'exploration web
- [OpenSearch](https://opensearch.org/) : moteur de recherche

## Licence

Fess est distribué sous la [Apache License 2.0](../../LICENSE).
