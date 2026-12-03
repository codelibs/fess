# Fess Tutorial: From Installation to Your First Search

This tutorial walks through installing Fess, indexing a web site, and searching the indexed documents. It takes about 15 minutes.

## Table of Contents

- [Prerequisites](#prerequisites)
- [Step 1: Install and Start Fess](#step-1-install-and-start-fess)
- [Step 2: Open the Admin UI](#step-2-open-the-admin-ui)
- [Step 3: Create a Crawl Configuration](#step-3-create-a-crawl-configuration)
- [Step 4: Monitor the Crawl](#step-4-monitor-the-crawl)
- [Step 5: Search](#step-5-search)
- [Deploying on a Cloud Server or Cluster](#deploying-on-a-cloud-server-or-cluster)

## Prerequisites

- Java 21 or later for the ZIP, DEB, and RPM packages, or Docker.
- A running OpenSearch node. The Docker images and Compose files include OpenSearch; for other installations you set it up separately. See the [Installation Guide](https://fess.codelibs.org/stable/install/index.html).

## Step 1: Install and Start Fess

### Option A: ZIP Package

Download Fess from the [Releases page](https://github.com/codelibs/fess/releases), then unzip and start it:

    $ unzip fess-<version>.zip
    $ cd fess-<version>
    $ ./bin/fess

### Option B: Docker

Clone the [docker-fess](https://github.com/codelibs/docker-fess) repository and start Fess with OpenSearch:

    $ git clone https://github.com/codelibs/docker-fess.git
    $ cd docker-fess/compose
    $ docker compose -f compose.yaml -f compose-opensearch3.yaml up -d

Fess is ready when `http://localhost:8080/api/v1/health` returns a JSON response. This may take up to a minute.

## Step 2: Open the Admin UI

Open http://localhost:8080/admin/ in a browser and log in with the default credentials, `admin` / `admin`. Change the password before exposing the server to other users.

## Step 3: Create a Crawl Configuration

The Configuration Wizard creates a web crawl configuration in a few fields.

1. In the Admin UI, open **System** > **Wizard**.
2. Click **Start Setup**.
3. Fill in the **Crawl Setting** form:
   - **Name**: a label for the configuration, for example `Fess Documentation`.
   - **Crawl Path**: the URL to start from, for example `https://fess.codelibs.org/`.
   - **Max Access Count** and **Depth**: limits for how many pages the crawler visits. Leave the defaults for a first run.
4. Click **Create**.

To crawl file systems or data stores instead, or to fine-tune a configuration after the wizard has created it, use the **Crawler** > **Web**, **File System**, or **Data Store** pages in the Admin UI.

## Step 4: Monitor the Crawl

The wizard can start the crawl immediately with **Start Crawling**. You can also start it, and schedule future runs, from **System** > **Scheduler**.

While the crawler is running, check its progress under **Log** > **Crawling Info** and **Log** > **Log File**. Failed URLs are listed under **Log** > **Failure URL**. A small site is usually indexed within a few minutes.

## Step 5: Search

Open http://localhost:8080/ and enter a word that appears on the crawled site. Matching documents are returned with their titles, snippets, and URLs.

If no results appear, confirm that the crawl has finished and that its configuration is enabled. The indexed documents can also be searched from **Search** in the Admin UI.

## Deploying on a Cloud Server or Cluster

Fess runs on any Linux server with Docker, including a DigitalOcean Droplet. Provision the server, install Docker and Docker Compose, and then follow [Option B](#option-b-docker) as above. Open port 8080 to reach the search and admin UIs, and put a reverse proxy with TLS in front of Fess for production use.

To run several Fess instances over a single OpenSearch cluster, use the `multi-instance` stack in the docker-fess repository:

    $ git clone https://github.com/codelibs/docker-fess.git
    $ cd docker-fess/compose/multi-instance
    $ docker compose -f compose.yaml -f compose-fess01.yaml -f compose-fess02.yaml up -d

This starts OpenSearch with two Fess instances on ports 8080 and 8081. Add further `compose-fessXX.yaml` files to create more instances. See the [multi-instance README](https://github.com/codelibs/docker-fess/tree/main/compose/multi-instance) for details.

For more configuration options, see the [Fess documentation](https://fess.codelibs.org/stable/).
