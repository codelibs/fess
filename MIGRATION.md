# Migration Guide

This guide is for moving to Fess from another search product. To move an existing Fess installation to a newer release, see [UPGRADING.md](UPGRADING.md).

## Before You Start

Fess builds its own index in OpenSearch and does not read the index of another product. You fill it in one of two ways:

- **Crawl the original content** with a [web](https://fess.codelibs.org/stable/admin/webconfig-guide.html), [file system](https://fess.codelibs.org/stable/admin/fileconfig-guide.html) (local, SMB, FTP) or [data store](https://fess.codelibs.org/stable/admin/dataconfig-guide.html) crawl configuration.
- **Register documents** through the [Admin API](#registering-documents-through-the-admin-api).

To run Fess, see the [Quick Start](README.md#quick-start) and the [Installation Guide](https://fess.codelibs.org/stable/install/index.html).

## Amazon Kendra and Elastic Enterprise Search

See [Migrating from Elastic Enterprise Search or Kendra](https://fess.codelibs.org/articles/migration-from-elastic-and-kendra.html). It maps the parts of those products to Fess features and lists what has to be rebuilt.

## Google Search Appliance (GSA) / Google Mini

Fess can import a GSA XML configuration file as web crawl configurations, file system crawl configurations and labels.

1. Export the configuration from the appliance as XML, and give the file a name that matches `gsa*.xml`.
2. In the admin UI, open **System** > **Backup** and upload the file. The import runs in the background; if it fails, the reason is written to `fess.log`.
3. Before you start a crawl, review the created configurations under **Crawler** > **Web**, **Crawler** > **File System** and **Crawler** > **Label**. Check **Permissions** in particular: they are created with the guest role.

The GSA-compatible search API (`/gsa/`) was removed in Fess 14.8. Client applications must use the [search API](#search-api) of Fess.

## Google Site Search (GSS) / Google Custom Search (CSE)

[Fess Site Search](https://github.com/codelibs/fess-site-search) is a JavaScript snippet that puts Fess search into your own web site.

1. Create a web crawl configuration for your site and run the crawler.
2. Install the [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) plugin, which Fess Site Search needs.
3. Replace the Google snippet with the one from the [FSS JS Generator](https://fss-generator.codelibs.org/docs/manual).

## Elasticsearch / OpenSearch

Crawl the original content again if you can. If the documents exist only in your index, export them, map each one to the fields below, and [register them through the Admin API](#registering-documents-through-the-admin-api). Do not point Fess at the indices of your old application.

## Apache Solr

The same applies: crawl the original content, or export the documents from Solr, map them to the fields below, and register them through the Admin API.

## Other Search Systems

Any system that can export its documents can register them through the Admin API. Fess can also read [databases, CSV and JSON files, and many SaaS applications](https://fess.codelibs.org/stable/admin/dataconfig-guide.html) directly with data store plugins.

## Registering Documents through the Admin API

1. In the admin UI, open **System** > **Access Token**, create a token and enter `{role}admin-api` in **Permissions**.
2. Send the documents to `PUT /api/admin/documents/bulk`:

```bash
curl -X PUT "http://localhost:8080/api/admin/documents/bulk" \
  -H "Authorization: Bearer YOUR_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "documents": [
      {
        "url": "https://example.com/page1",
        "title": "Sample Page 1",
        "content": "This is the body text of page 1."
      }
    ]
  }'
```

`url` and `title` are required. Send a large export in several requests: one invalid document rejects the whole request.

**Set `role` on documents that need access control.** A document without `role` gets the guest role: users who are not logged in can find it, but logged-in users can find it only if they have the `guest` role. `role` is an array of permitted principals, each written with a type prefix, for example `"role": ["2sales", "Rmanager"]`: `1taro` is the user `taro`, `2sales` the group `sales` and `Rmanager` the role `manager`.

For all fields and the response format, see the [Documents API](https://fess.codelibs.org/stable/api/admin/api-admin-documents.html).

## Search API

Client applications search Fess with `/api/v2/search`; see the [search API reference](https://fess.codelibs.org/stable/api/api-search.html). The older `/api/v1/*` endpoints and the `/json` endpoint are no longer part of Fess itself. Existing clients can keep using them with the [fess-webapp-v1-api](https://github.com/codelibs/fess-webapp-v1-api) and `fess-webapp-classic-api` plugins.

## Help

- [Documentation](https://fess.codelibs.org/)
- [Forum](https://discuss.codelibs.org/c/FessEN/)
- [GitHub Issues](https://github.com/codelibs/fess/issues)
