# Fess: servidor de búsqueda empresarial
[![Java CI with Maven](https://github.com/codelibs/fess/actions/workflows/maven.yml/badge.svg)](https://github.com/codelibs/fess/actions/workflows/maven.yml)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](https://github.com/codelibs/fess/blob/main/LICENSE)
![GitHub Release](https://img.shields.io/github/v/release/codelibs/fess)
[![GitHub Stars](https://img.shields.io/github/stars/codelibs/fess?style=social)](https://github.com/codelibs/fess/stargazers)

[English](../../README.md) | [日本語](../ja/README.md) | [简体中文](../zh-CN/README.md) | Español | [Português](../pt-BR/README.md) | [Français](../fr/README.md) | [Deutsch](../de/README.md) | [한국어](../ko/README.md)

Fess es un servidor de búsqueda de código abierto que usted mismo ejecuta. Rastrea sitios web, servidores de archivos, bases de datos y aplicaciones SaaS, y permite buscar en ellos mediante una interfaz web y una API REST.

![Búsqueda en Fess](../images/fess-search.gif)

[Demostración](https://search.n2sm.co.jp/) | [Documentación](https://fess.codelibs.org/es/) | [Foro](https://discuss.codelibs.org/c/FessEN/)

## Inicio rápido

Con [Docker](https://docs.docker.com/get-docker/) y Docker Compose 2.24.4 o posterior:

```bash
curl -fsSL https://github.com/codelibs/docker-fess/releases/latest/download/install.sh |
    FESS_SAMPLE_URL=https://fess.codelibs.org/es/stable/admin/index.html bash -s -- --sample
```

Este comando inicia Fess y OpenSearch desde `./fess-docker`, rastrea hasta 50 páginas de la documentación de Fess para que haya algo que buscar, y muestra la URL y la contraseña de administrador. Para leer el script antes de ejecutarlo y conocer sus opciones, consulte [Quick Install](https://github.com/codelibs/docker-fess#quick-install). En Linux, OpenSearch necesita un valor mayor de `vm.max_map_count`; si no es suficiente, el script se detiene y muestra el comando para configurarlo.

## Descripción general

Fess es un servidor de búsqueda empresarial que se puede instalar y ejecutar en cualquier plataforma con un entorno de ejecución de Java. Está construido sobre [OpenSearch](https://github.com/opensearch-project/OpenSearch), pero no se requieren conocimientos previos de OpenSearch: Fess se configura mediante una interfaz de administración basada en el navegador.

Un rastreador integrado recopila documentos de [sitios web](https://fess.codelibs.org/es/stable/admin/webconfig-guide.html) y [sistemas de archivos](https://fess.codelibs.org/es/stable/admin/fileconfig-guide.html), y los [plugins de almacén de datos](#almacén-de-datos) añaden fuentes como bases de datos, almacenamiento en la nube y aplicaciones SaaS. Se admiten numerosos formatos de archivo, entre ellos Microsoft Office, PDF y archivos ZIP.

[Fess Site Search](https://github.com/codelibs/fess-site-search) es una alternativa gratuita a Google Site Search que puede incrustar en su propio sitio web. Utiliza la API de búsqueda v1, por lo que debe instalar el plugin [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api). Para más detalles, consulte la [documentación de FSS JS Generator](https://fss-generator.codelibs.org/docs/manual).

## Características

- Búsqueda de texto completo con facetas, ordenación y sugerencias de búsqueda
- Rastreadores para sitios web y sistemas de archivos (locales, SMB, FTP), además de plugins de almacén de datos para bases de datos, almacenamiento en la nube y SaaS
- Compatibilidad con numerosos formatos de documento, entre ellos Microsoft Office, PDF y archivos comprimidos
- Interfaz de administración basada en el navegador y una API REST
- Filtrado de los resultados de búsqueda según roles y permisos
- Autenticación LDAP e inicio de sesión único con OpenID Connect, SAML, SPNEGO y Microsoft Entra ID mediante plugins
- Interfaz de usuario y análisis de texto multilingües (más de 20 idiomas)
- Un servidor del Model Context Protocol (MCP) para agentes de IA, mediante el plugin [fess-webapp-mcp](https://github.com/codelibs/fess-webapp-mcp)
- Ampliable mediante [plugins](#plugins) para almacenes de datos, proveedores de LLM, inicio de sesión único, almacenamiento, API web, scripts y temas

Las siguientes funciones de IA son [experimentales](https://fess.codelibs.org/es/stable/config/experimental-features.html) y están desactivadas de forma predeterminada:

- [Modo de búsqueda IA](https://fess.codelibs.org/es/stable/config/rag-chat.html): respuestas en formato de chat basadas en los resultados de búsqueda (RAG), con Ollama, OpenAI, Google Gemini o Amazon Bedrock
- [Búsqueda semántica](https://fess.codelibs.org/es/stable/config/search-semantic.html): fragmentación de contenido y búsqueda vectorial combinadas con la búsqueda por palabras clave

## Instalación

Además del script de [Inicio rápido](#inicio-rápido), puede ejecutar usted mismo los archivos de Compose o instalar un paquete.

### Docker Compose

```bash
mkdir fess-docker && cd fess-docker
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose.yaml
curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/v15.10.0-2/compose/compose-opensearch3.yaml
docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

La primera ejecución descarga las imágenes. Después, espere un par de minutos a que se inicien los servicios. Para detenerlos, ejecute `docker compose -f compose.yaml -f compose-opensearch3.yaml down`.

En Linux, OpenSearch necesita un valor mayor de `vm.max_map_count`; consulte [Instalación con Docker](https://fess.codelibs.org/es/stable/install/install-docker.html). Para otras configuraciones, incluido el modo de búsqueda IA con un LLM, consulte los [archivos de Compose en docker-fess](https://github.com/codelibs/docker-fess/tree/v15.10.0-2/compose).

### Paquete ZIP

Necesita Java 21. Descargue el archivo ZIP desde la [página de versiones](https://github.com/codelibs/fess/releases) y, a continuación, ejecute lo siguiente en Linux como usuario normal (no como `root`):

```bash
unzip fess-<version>.zip
cd fess-<version>
bin/fess-setup install opensearch
opensearch/opensearch-*/bin/opensearch -d
bin/fess
```

`bin/fess-setup` descarga OpenSearch en el directorio de Fess e instala los plugins que Fess requiere. Esta configuración es para evaluación: el comando desactiva la seguridad de OpenSearch, así que no exponga OpenSearch a una red.

OpenSearch no tiene una compilación oficial para macOS, así que utilice Docker en ese sistema. Para Windows, consulte la [Guía de configuración rápida](https://fess.codelibs.org/es/quick-start.html). Para el uso en producción, incluidos los paquetes DEB y RPM, consulte la [Guía de instalación](https://fess.codelibs.org/es/stable/install/index.html).

### Su primera búsqueda

1. Abra la interfaz de administración en http://localhost:8080/admin/ e inicie sesión como `admin`. Si ha utilizado el script de Inicio rápido, use la contraseña que este mostró; de lo contrario, la contraseña es `admin`, así que cámbiela.
2. Vaya a **Rastreador** > **Web** (o **Sistema de archivos**), cree una configuración de rastreo y establezca un **Número máximo de accesos** pequeño para una primera prueba. Rastree únicamente los sitios que tenga permiso para rastrear.
3. Vaya a **Sistema** > **Programador** e inicie **Default Crawler**. Consulte la [guía del programador](https://fess.codelibs.org/es/stable/admin/scheduler-guide.html).
4. Cuando termine el rastreo, realice búsquedas en http://localhost:8080/.

![Interfaz de administración](https://fess.codelibs.org/_images/fess_admin_dashboard.png)

## Requisitos

- Java 21, para los paquetes ZIP, RPM y DEB
- OpenSearch como motor de búsqueda. La configuración con Docker Compose lo ejecuta en un contenedor independiente; en las demás instalaciones, debe configurarlo por separado.

Consulte la [Guía de instalación](https://fess.codelibs.org/es/stable/install/index.html) para conocer las versiones compatibles y los detalles de configuración.

## Migración desde otro proveedor de búsqueda

Consulte [MIGRATION.md](https://github.com/codelibs/fess/blob/main/MIGRATION.md).

## Actualización

Consulte [UPGRADING.md](https://github.com/codelibs/fess/blob/main/UPGRADING.md).

## Plugins

Instale plugins desde **Sistema** > **Plugin** en la interfaz de administración, con `bin/fess-setup install plugin <name>` en el paquete ZIP o con la variable de entorno `FESS_PLUGINS` en Docker. Reinicie Fess después de instalar un plugin.

### Almacén de datos

Fess puede rastrear las siguientes [ubicaciones de almacenamiento y API](https://fess.codelibs.org/es/stable/admin/dataconfig-guide.html):

 - [Backlog](https://github.com/codelibs/fess-ds-backlog)
 - [Box](https://github.com/codelibs/fess-ds-box)
 - [Confluence/Jira](https://github.com/codelibs/fess-ds-atlassian)
 - [CSV](https://github.com/codelibs/fess-ds-csv)
 - [Base de datos](https://github.com/codelibs/fess-ds-db)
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

Amazon S3 y Google Cloud Storage se rastrean como sistemas de archivos; consulte [Almacenamiento](#almacenamiento).

### LLM

 - [Amazon Bedrock](https://github.com/codelibs/fess-llm-bedrock)
 - [Google Gemini](https://github.com/codelibs/fess-llm-gemini)
 - [Ollama](https://github.com/codelibs/fess-llm-ollama)
 - [OpenAI](https://github.com/codelibs/fess-llm-openai)

### Inicio de sesión único

 - [Microsoft Entra ID](https://github.com/codelibs/fess-sso-entraid)
 - [OpenID Connect](https://github.com/codelibs/fess-sso-oidc)
 - [SAML](https://github.com/codelibs/fess-sso-saml)
 - [SPNEGO](https://github.com/codelibs/fess-sso-spnego)

### Almacenamiento

 - [Amazon S3 y almacenamiento compatible con S3](https://github.com/codelibs/fess-storage-s3): rastreo `s3:` y la página de administración de almacenamiento
 - [Google Cloud Storage](https://github.com/codelibs/fess-storage-gcs): rastreo `gcs:` y la página de administración de almacenamiento

### API web

 - [Servidor MCP](https://github.com/codelibs/fess-webapp-mcp)
 - [API REST v1](https://github.com/codelibs/fess-webapp-v1-api)

### Rastreador y miniaturas

 - [Rastreador Playwright](https://github.com/codelibs/fess-crawler-playwright): rastrea páginas que necesitan JavaScript
 - [Generador de miniaturas Playwright](https://github.com/codelibs/fess-thumbnail-playwright)

### Temas

 - [fess-themes](https://github.com/codelibs/fess-themes): una colección de temas, cada uno de ellos una aplicación de página única autónoma que se instala cargando un ZIP en la interfaz de administración

### Scripts

 - [Groovy](https://github.com/codelibs/fess-script-groovy)
 - [OGNL](https://github.com/codelibs/fess-script-ognl)

## Desarrollo

### Obtener el código fuente

1. Clone el repositorio:
    ```
    $ git clone https://github.com/codelibs/fess.git
    ```

2. Impórtelo en su IDE como proyecto [Maven](https://maven.apache.org/).

Para compilar Fess se requieren Java 21 y Maven.

### Configurar los plugins de OpenSearch

Ejecute `antrun:run` para descargar los plugins en el directorio plugins:

    $ mvn antrun:run

### Ejecutar Fess

Ejecute o depure `org.codelibs.fess.FessBoot` en su IDE y, a continuación, abra http://localhost:8080/.

### Crear un paquete

Ejecute el objetivo `package` para crear el archivo de distribución en `target/releases`:

    $ mvn package
    $ mvn rpm:rpm   # .rpm package
    $ mvn jdeb:jdeb # .deb package

### Generar código fuente

    $ mvn dbflute:download # one-time setup
    $ mvn dbflute:freegen
    $ mvn license:format

### Pruebas de integración

Las pruebas de integración requieren un servidor Fess en ejecución con OpenSearch.

1. Compile Fess:

        $ mvn antrun:run  # download OpenSearch plugins, if not done already
        $ mvn package

2. Inicie OpenSearch. Fess no lo incluye; esta es la imagen que utiliza [el flujo de trabajo de CI](https://github.com/codelibs/fess/blob/main/.github/workflows/maven.yml):

        $ docker run -d --name fess-opensearch -p 127.0.0.1:9200:9200 \
            -e discovery.type=single-node \
            -e cluster.name=fess-search \
            -e DISABLE_INSTALL_DEMO_CONFIG=true \
            -e DISABLE_SECURITY_PLUGIN=true \
            -e FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary \
            -e OPENSEARCH_JAVA_OPTS="-Xms1g -Xmx1g" \
            ghcr.io/codelibs/fess-opensearch:3.10.1

    Espere a que responda:

        $ curl -s "http://localhost:9200/_cluster/health"

3. Inicie el servidor Fess:

        $ unzip target/releases/fess-*.zip
        $ export FESS_DICTIONARY_PATH=/usr/share/opensearch/config/dictionary  # the dictionary directory inside the OpenSearch container
        $ ./fess-*/bin/fess &

    Espere a que Fess esté listo (puede tardar hasta 60 segundos). Cuando lo esté, devolverá una respuesta JSON:

        $ curl -s "http://localhost:8080/api/v2/health"

4. Ejecute las pruebas:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200"

    Para ejecutar un único caso de prueba:

        $ mvn test -P integrationTests -Dtest.fess.url="http://localhost:8080" -Dtest.search_engine.url="http://localhost:9200" -Dtest=KeyMatchTests

## Contribuir

Las contribuciones son bienvenidas. Si encuentra un error o desea solicitar una función, abra un [issue](https://github.com/codelibs/fess/issues). Para preguntas y debates, utilice el [foro](https://discuss.codelibs.org/c/FessEN/). Se agradecen los pull requests con correcciones y mejoras; en el caso de cambios grandes, se recomienda comentar antes el enfoque.

Antes de hacer commit, formatee el código y las cabeceras de licencia:

    $ mvn formatter:format
    $ mvn license:format

### Añadir un idioma

Fess está internacionalizado. Para añadir las etiquetas y los mensajes de un idioma, traduzca los archivos de propiedades siguientes y cámbieles el nombre usando su código de idioma (`fess_*_[lang].properties`):

- [fess_label_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_label_en.properties)
- [fess_message_en.properties](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_message_en.properties)

En cuanto al análisis para la búsqueda y la indexación, si [doc.json](https://github.com/codelibs/fess/blob/main/src/main/resources/fess_indices/fess/doc.json) contiene `lang_[lang]` para su idioma, ajuste el analizador en consecuencia. Consulte la [documentación de OpenSearch](https://opensearch.org/docs/latest/analyzers/search-analyzers/) sobre analizadores para más detalles. Los pull requests para nuevos idiomas son bienvenidos.

## Comunidad y soporte

- Sitio web y documentación: [fess.codelibs.org](https://fess.codelibs.org/es/)
- Preguntas y debates: [discuss.codelibs.org](https://discuss.codelibs.org/c/FessEN/)
- Informes de errores y solicitudes de funciones: [GitHub Issues](https://github.com/codelibs/fess/issues)

## Tecnologías utilizadas

- [Lasta Di](https://github.com/lastaflute/lasta-di): contenedor de DI
- [LastaFlute](https://github.com/lastaflute/lastaflute): framework web
- [Lasta Job](https://github.com/lastaflute/lasta-job): programador de trabajos
- [Fess Crawler](https://github.com/codelibs/fess-crawler): rastreador web
- [OpenSearch](https://opensearch.org/): motor de búsqueda

## Licencia

Fess se distribuye bajo la [Apache License 2.0](../../LICENSE).
