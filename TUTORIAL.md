# Fess Tutorial

This tutorial walks through installing Fess, configuring a web crawl, and running your first search. It uses Docker because the Docker images bundle OpenSearch, so nothing else has to be installed. For other installation methods and production settings, see the [Installation Guide](https://fess.codelibs.org/stable/install/index.html).

## 1. Install Fess

On Linux, allow the search engine to map enough memory:

```
$ sudo sysctl -w vm.max_map_count=262144
```

Then download the Docker Compose files and start the containers:

```
$ mkdir fess-docker && cd fess-docker
$ curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/main/compose/compose.yaml
$ curl -OL https://raw.githubusercontent.com/codelibs/docker-fess/main/compose/compose-opensearch3.yaml
$ docker compose -f compose.yaml -f compose-opensearch3.yaml up -d
```

Use at least 4 GB of memory (8 GB recommended). If Docker is not available, download a ZIP package from the [Releases page](https://github.com/codelibs/fess/releases) and follow [Method 2 of the Quick Start Guide](https://fess.codelibs.org/quick-start.html#method-2-zip-package); the rest of this tutorial is the same.

Wait a minute or two for the containers to initialize, then open these pages:

- Search UI: http://localhost:8080/
- Admin UI: http://localhost:8080/admin/ (username `admin`, password `admin`)

Change the admin password after the first login.

## 2. Create a Crawl Configuration

1. Log in to the Admin UI.
2. Open **Crawler** → **Web**.
3. Click **New**.
4. Fill in the required fields:
   - **Name**: `My First Crawl`
   - **URLs**: the site to crawl, for example `https://www.example.com/`
   - **Max Access Count**: `10` for a first test
   - **Interval**: `10000` (milliseconds between requests)
5. Click **Create**.

A small access count keeps a test crawl short and avoids putting load on the target site. File and data store crawls are configured the same way on the **File** and **Data Store** pages.

## 3. Run the Crawler

1. Open **System** → **Scheduler**.
2. Find **Default Crawler** in the list and click **Start Now**.
3. Follow the progress in **System Info** → **Crawling Info**.

When the crawl finishes, running the same job again later re-crawls only the documents that changed.

## 4. Search

Open http://localhost:8080/ and enter a search term. In the search box, a space between words means AND, `OR` searches for either word, `"..."` matches a phrase, and `-word` excludes a word.

## 5. Deploy on DigitalOcean

### Droplet

1. Create an Ubuntu Droplet with at least 4 GB of memory (8 GB recommended).
2. Install Docker Engine and the Compose plugin by following the [Docker installation guide for Ubuntu](https://docs.docker.com/engine/install/ubuntu/).
3. Set `vm.max_map_count` as shown in step 1, and make it permanent by adding `vm.max_map_count=262144` to `/etc/sysctl.conf`.
4. Download the Compose files and start the containers as shown in step 1.
5. Allow inbound TCP port 8080 in the [DigitalOcean Cloud Firewall](https://docs.digitalocean.com/products/networking/firewalls/how-to/configure-rules/). Do not open port 9200: the search engine should stay reachable only from Fess.
6. Open `http://<droplet-ip>:8080/admin/` and change the admin password.

### Kubernetes Cluster (DOKS)

Fess does not provide an official Helm chart. Convert the Compose files into Kubernetes manifests with a tool such as [Kompose](https://kompose.io/), or write your own manifests, and expose port 8080 through a `LoadBalancer` Service. See the [Docker Installation Guide](https://fess.codelibs.org/stable/install/install-docker.html) for the settings the containers need.

## Next Steps

- [Quick Start Guide](https://fess.codelibs.org/quick-start.html)
- [Practical Guide](https://fess.codelibs.org/guide.html)
- [Admin Guide](https://fess.codelibs.org/stable/admin/)
- [API Reference](https://fess.codelibs.org/stable/api/)
- [Discussion Forum](https://discuss.codelibs.org/c/FessEN/)
