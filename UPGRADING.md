# Upgrading

Notes for moving an existing Fess installation to a newer release. For moving to Fess from another
search system, see [MIGRATION.md](MIGRATION.md).

## Upgrading to 15.11

**Session cookie settings moved to `tomcat_config.properties`.** They configure Tomcat, so set them there, or
override them with the system property `fess.<key>` or the environment variable, such as
`FESS_TOMCAT_SESSIONCOOKIESECURE=true` with Docker:

| 15.10 `fess_config.properties` | 15.11 `tomcat_config.properties` |
|---|---|
| `session.cookie.secure` | `tomcat.sessionCookieSecure` |
| `session.tracking.modes` | `tomcat.sessionTrackingModes` |

The old keys are no longer in `fess_config.properties`. An installation that still sets them keeps its behavior and
logs a WARN at start. An old key overrides the new one, so move the value to the new key and remove the old one.

**Set `rank.fusion.mode` if you use vector search.** `content_chunker.search.enabled` (system property) and
`rank.fusion.engine.enabled` were removed and are ignored. One setting in `fess_config.properties`,
`rank.fusion.mode`, replaces them. Its default is `keyword`, so **an installation that had enabled semantic search
searches by keyword only until the mode is set**. A restart is needed.

| 15.10 `content_chunker.search.enabled` | 15.10 `rank.fusion.engine.enabled` | 15.11 `rank.fusion.mode` |
|---|---|---|
| `false` (default) | any | `keyword` (default) |
| `true` | `false` (default) | `hybrid` (recommended), or `legacy` to keep the same ranking |
| `true` | `true` | `hybrid` |

- `keyword`: the semantic searcher takes no part, so with the searchers shipped with Fess this is keyword search
  only. A searcher added by a plugin is still fused by Fess, as before.
- `hybrid`: the search engine fuses the searchers into one request. A search that it cannot fuse (an explicit sort,
  the advanced search conditions, a geographic filter) is still fused by Fess. It was experimental as
  `rank.fusion.engine.enabled` and is now the recommended setting.
- `legacy`: **deprecated**. Fess runs every searcher and fuses their results itself.
- `fusion`: **experimental**. Like `hybrid`, but the search engine fuses with the `fusion` block of OpenSearch 3.10 or
  later instead of a search pipeline, so the ranking differs. It pages through at most 1023 results, searches are sent
  as in `hybrid` while search results are collapsed, and Fess fuses a search itself when the cluster refuses it.

With Docker, set it with `-Dfess.config.rank.fusion.mode=hybrid` in `FESS_JAVA_OPTS`. At start, the web application
writes a WARN for a removed setting that is still set to `true` and for `rank.fusion.mode=legacy`. Naming `legacy` in
`rank.fusion.searchers` is unrelated: it adds a keyword-only searcher.

A plugin of your own that uses `ChunkVectorHelper#isSemanticSearchEnabled`,
`ChunkVectorHelper.SEMANTIC_SEARCH_ENABLED_PROPERTY`, `SemanticChunkSearcher.SEARCH_ENABLED_PROPERTY` or
`FessConfig#isRankFusionEngineEnabled` has to change, as they were removed.

**A data store crawl that fails or is stopped keeps the documents it did not reach.** Until 15.10, the sweep of old
documents also ran after such a crawl, so with "Delete old documents" set to `-1`, or with `keep_expires_docs=false`, an
unreachable data source removed every document of its configuration. They are now deleted by the next crawl that
completes. A data store plugin that logs its own errors and returns normally still counts as completed. Documents that
have an expiration date are not affected: they are removed when it passes, as before.

**A document with a rare kanji or an emoji in its URL, permissions or virtual hosts gets a new ID.** This applies to
characters outside the Basic Multilingual Plane, such as `𠮷`, `𩸽` or emoji. They can be in the URL, for example in the
name of a file on an SMB or FTP server (a `file:` URL holds a file name percent-encoded, so there the name does not
change the ID), in the name of a user, group or role that may see the document, for example the group `𠮷田`, or in a
virtual host. The ID is made from all three, and until 15.10 each of these characters counted as `?` in it, so documents
that differed only in them shared one ID and overwrote each other. The next web or file crawl fetches such a document
again, even if it did not change, and a data store crawl replaces it when it indexes the record again. The document is
then stored under the new ID, and the old one of the same URL and crawl configuration is removed. A document that no
crawl indexes again stays under the old ID until it expires or you delete it. A document added with
`/api/admin/documents` has no crawl configuration, so adding it again leaves the old one, which you have to delete. The
IDs of other documents do not change.

**The index export job no longer writes chunk vectors.** The default of `index.export.exclude.fields` is now
`cache,tag,content_chunk_vector`; until 15.10, the exported files held the embedding vectors of every chunk. If you keep
your own `fess_config.properties`, add `content_chunk_vector` to this setting.

**Upgrade the plugins together with Fess.** The ZIP, RPM and DEB distributions contain no plugin JAR, so upgrading Fess
does not replace the ones in `app/WEB-INF/plugin`. With the 15.10 JAR of `fess-webapp-v1-api` (`/api/v1`),
`fess-webapp-classic-api` (`/json`) or `fess-webapp-mcp` (the `search` tool of `/mcp`), Fess 15.11 starts but their
searches fail with `AbstractMethodError`, because `SearchRequestParams#getSimilarDocHash` is now `getCollapseGroup`:
`/api/v1` and `/json` answer `500`, with the trace in `logs/server_0.log`. With the 15.10 JAR of `fess-storage-gcs`,
`gcs://` crawls that set an `endpoint` index nothing and record `NoSuchMethodError` as a failure URL, while the crawl
job still ends successfully. With the 15.10 JAR of `fess-ds-git`, the crawl job also ends successfully, but added and
changed files are not indexed (`NoSuchMethodError`), renamed files are removed from the index, and the saved commit ID
still advances, so replace it before the next crawl. The first crawl with the 15.11 JAR indexes all files again,
including the missed ones. Run `bin/fess-setup upgrade plugins` after the upgrade (with Docker, change the versions
listed in `FESS_PLUGINS`), and rebuild a plugin of your own that extends `SearchRequestParams`. `bin/fess-setup check`
reports each JAR that was built for another release.

**The Playwright plugins need newer browser builds.** The 15.11 `fess-crawler-playwright` and
`fess-thumbnail-playwright` plugins use Playwright 1.66 and download its browsers on first use: on a host that cannot,
install the browsers of Playwright 1.66 beforehand. Without them, a Playwright crawl job reports success while the log
says `Failed to install browsers`.

**The bundled search theme is now named `standard` (it was `bootstrap`).** It is in `app/themes/standard/`, and
`GET /api/v2/ui/config` reports `standard` as `theme.name`, and `Fess Standard` as `theme.display_name` and `site_name`.
`theme.default=bootstrap`, a virtual host key `bootstrap` and URLs under `/themes/bootstrap/` keep working: they select
the `standard` theme. The name `bootstrap` is reserved, so a theme of that name can be neither uploaded nor installed.
A `themes/bootstrap/` directory left in the installation is not loaded while there is a `standard` theme, and you can
delete it (`fess.log` warns about it if it still has its `theme.yml`). Check the following before the upgrade:

- If you changed files of the bundled theme in place, or mounted a directory or file of your own over
  `themes/bootstrap/` in a container, the change is no longer used. Copy the theme under a name of your own, or apply
  the change to `themes/standard/`. An RPM or DEB upgrade removes the files that came with the package, changed or not,
  so copy them before you upgrade.
- If you have a theme of your own named `standard`, back it up and rename it first: the bundled theme takes that
  directory, and an RPM or DEB upgrade overwrites the files of the same name.
- If you use `standard` as a virtual host key, that host shows the bundled theme even when `theme.default` names another
  theme. The key also selects what the host searches and shows, so if you rename it, change it in the crawl
  configurations, labels, tag types, key matches, related contents and related queries that set it, and crawl again.
- If `app/themes` is a volume that keeps the files of the earlier release, it has no `standard` theme and the 15.10
  `bootstrap` theme stays in use. Copy `themes/standard/` of the 15.11 distribution into the volume.
- While 15.10 and 15.11 nodes run behind one load balancer, a page from a 15.11 node stays blank when its files are
  requested from a 15.10 node, which has no `/themes/standard/`. Keep each client on one node (sticky sessions), or
  upgrade all nodes together.

**Install the themes again.** Upgrading Fess does not update a theme that you installed, such as one of
[fess-themes](https://github.com/codelibs/fess-themes); only the bundled `standard` theme comes with the
distribution. Install the 15.11 build of each such theme
(`bin/fess-setup install theme <name>`, or "System" > "Theme" > "Install" with the newest version in the list).

With a 15.10 theme left in place:

- with result collapsing enabled, the link to the rest of a group is missing (while `query.collapse.inner.hits.name`
  is still `similar_docs`, the link is shown but does not narrow the search);
- a session that has to change its password is not handled: after the new-password step is closed or the page is
  reloaded, searches fail although the page still looks signed in;
- with the bot challenge enabled, the first search from the home page ends in an error.

**The theme classes no longer have `Static` in their names.** `StaticThemeFilter`, `StaticThemeResponder` and
`StaticThemeInstaller` are now `ThemeFilter`, `ThemeResponder` and `ThemeInstaller`, and the components
`staticThemeResponder` and `staticThemeInstaller` are now `themeResponder` and `themeInstaller`. If a plugin or a logger
setting of your own uses an old name, change it. Theme files need no change: `kind: StaticTheme` in `theme.yml` stays
as it is.

**If you replaced `favicon.ico`, replace the SVG icons as well.** The admin pages now also link
`app/images/favicon.svg`, and the themes link their own `assets/favicon.svg`. Browsers that support SVG icons use these
instead of `favicon.ico`.

**If you replaced `app/images/logo-top.png`, replace `app/images/logo-head.png` as well.** In the dark colour scheme, the
login and new password screens now show `logo-head.png`, the logo of the admin sidebar, instead of `logo-top.png`.

**The bundled theme has a new look.** The header is white (dark navy in the dark colour scheme) instead of
black, and the buttons and links take the navy of the new logo. A theme that you made from a copy of it keeps
its own look. If you replace the logo of the bundled theme itself, `assets/logo-head.png` now lies on a white header, and
the dark colour scheme shows `assets/logo-head-dark.png` instead.

**`theme.yml` takes one value per field.** A theme whose `theme.yml` gives a list or a mapping to a field such as
`author`, or reuses a list or a mapping through a YAML alias, is no longer loaded: `fess.log` shows
`Skipping malformed theme`, and the bundled theme is used if it was the default theme.

**Check the mapping and stemmer override dictionaries if you have saved an entry in them.** Until 15.10, saving
rewrote every rule and dropped everything from a `#`: the bundled `＃=>#` of the mapping dictionaries became `＃=>`,
and a rule with a `#` before `=>`, such as `c#=>csharp`, was commented out. Restore those lines. An entry registered with several inputs was saved as `a,b=>c`, which the search engine reads as the single
input `a,b`: register it again.

**`(deny)` now hides labels and tags.** Until 15.10 the label list and the user tags ignored `(deny)` entries in their
permissions. A denied user, group or role no longer gets the label, or a tag that another user owns (the owner still
sees it). Denying the sharing role (`{role}guest` by default) hides a tag from everyone but its owner. While the groups
of a directory user are not resolved, labels and tags with any `(deny)` entry are not shown. Remove the entry where the
label or tag should still be shown.

**A plugin catalog cannot point to local files.** In a YAML plugin catalog (an entry of `plugin.repositories` that
ends in `.yaml`), the `url` of each artifact must start with `http://` or `https://`. Until 15.10 any other value was
read as the path of a file on the Fess server. 15.11 refuses such a URL, but the Plugin screen and
`POST /api/admin/plugin` still report success; the only sign is a `Failed to install` warning in `fess.log`. Serve the
JARs over HTTP or HTTPS, or upload a JAR file on the "Local" tab of the plugin installation page, which works as before
(delete an older version of the plugin from the installed list).
`bin/fess-setup` does not use these catalogs, and `--repository` with a `file:` URL works as before.

**A login with a password listed in `password.invalid.admin.passwords` (the default `admin` of the `admin` user)
can only change the password until it is changed.** Until 15.10 such a login was asked for a new password but
was already signed in, so every other page, the admin screens and `/api/v2` worked without the change. Now the
login session of a local user opened with such a password, by the login page or `POST /api/v2/auth/login`, is
sent to the new-password page from the admin screens and the other server-rendered pages, and `/api/v2` answers it
`403 password_change_required` except for `/auth/password`, `/auth/me`, `/auth/login`, `/auth/logout`, the passkey
login, `/ui/config` and `/health`. Changing the password (the new-password page or `POST /api/v2/auth/password`)
lifts it. The bundled theme asks for the change when it gets that answer. A login of an LDAP or SSO user is not
affected, and an empty `password.invalid.admin.passwords` turns the check off, as before.

The web APIs that plugins provide (such as `/api/v1`, `/json`, `/suggest` and `/mcp`) answer such a session
`403 password_change_required` too, unless the plugin checks the session itself. Requests without a session, such as
those that use only an access token, are not affected.

A script that logs in with the default password and then uses the session must change the password first, or the
installation must start with another password: run `bin/fess-setup init`, or set `index.user.initial_password`
(for example with the environment variable `FESS_CONFIG_INDEX_USER_INITIAL_PASSWORD`) before the first start,
which creates the `admin` user. Calls of the admin API with an access token are not affected.

With the OpenSearch session store (`FESS_SESSION_STORE=opensearch`), login sessions stay across the upgrade and
nodes of both versions share them. With the default in-memory sessions, the restart logs everyone out. A stored
session opened before the upgrade with such a password is not held. While nodes of both versions run, a 15.10
node does not hold such a session either, and a session it has stored is no longer held. Change the password of
such an account after the upgrade.

**A local user changes the password with the Fess password as the current one.** For the session of a local user,
`POST /api/v2/auth/password` checks `current_password` only against the password stored in Fess. Until 15.10, with LDAP
configured, the password of the directory account of the same name was accepted too; it is now answered `401`.

**Fess warns at start while the `admin` user still has a password that `password.invalid.admin.passwords` lists**
(the shipped `admin`, for one). To clear it, sign in as `admin` and set a new password when asked, or change it
from another admin account on the Users page; nothing else changes.

**Parameter names are encrypted whatever their letter case.** A parameter such as `client.proxyPassword` or
`client.secretKey` is now stored encrypted. Save a setting again to encrypt a value saved by 15.10. If you keep your own
`fess_config.properties`, set
`app.encrypt.property.pattern=(?i).*password|.*passphrase|.*key|.*token|.*secret`.

**Result collapsing can fold the hits by host, and its names changed.** `result.collapsed`, the
"Collapse Duplicate Results" setting of the General screen, was an on/off switch for folding documents of a
similar content. It is now one of `none`, `minhash` (similar content, the former "on") and `host`. A stored
`true` or `on` reads as `minhash` and `false` as `none`, so nothing has to be changed. `host` needs no
plugin, so a search engine of type `vanilla` or `aws` can choose it; it still cannot choose `minhash`, and a stored
`minhash` reads as `none` there. The admin API (`result_collapsed` of `/api/admin/general`) now returns the type name
instead of `true` or `false`. It accepts the three type names, `true`, `false`, `on` and an empty string, ignoring case;
an empty string means `none`. Any other value is rejected with HTTP `400` (`response.status` is `1`). With `host`,
`record_count`, the pages and the hit count of the search log count the hosts, not the documents, and a
search made for retrieval (for example by the AI search mode) is collapsed too, as with `minhash`. These host counts
hold for keyword search and, in hybrid search, when the search engine performs the fusion
(`rank.fusion.mode=hybrid`). When Fess performs the Rank Fusion (`rank.fusion.mode=legacy`, or a search that the search
engine cannot fuse), the hits of the semantic searcher are not collapsed, so a host can appear more than once and
`record_count` is not the number of hosts.
With `minhash`, a search that reaches a document that the content chunk job has split into differing chunks is not
collapsed: such a document has several content signatures, which the search engine cannot collapse on. Fess then sends
the search again without collapsing, and logs a warning the first time. When the search engine performs the fusion, its
vector search can reach such a document although no keyword matches it. See "Result Collapsing and Rank Fusion" in the
Rank Fusion guide of the documentation.

A hit that stands for several documents carries `collapsed_docs_count` and `collapsed_docs_group` where it carried
`similar_docs_count` and `similar_docs_hash`; `collapsed_docs_group` is the value the documents share (the content
signature or the host). The search parameter `sdh` is now `collapse_group`, and lists the documents of
the group that `collapsed_docs_group` names. The old names are not read any more: a search with `sdh` is not narrowed to
the group, and a client or theme of its own must read and send the new names. The bundled theme does. The default of
`query.collapse.inner.hits.name`, which is the prefix of those response keys, is now `collapsed_docs`; a value set in
`fess_config.properties` is kept, and then the keys keep that prefix. The bundled theme reads only the
`collapsed_docs_*` keys, so if your `fess_config.properties` still has `query.collapse.inner.hits.name=similar_docs`,
set it to `collapsed_docs`; otherwise the theme shows no link to the rest of a group.

If you go back to 15.10 after choosing `minhash` or `host` in 15.11, 15.10 reads that value as off and does
not collapse the results. Turn the setting on again on its General screen.

**Run your data store crawls again before you collapse by host.** Web and file crawls set the `host` field of a
document, and so do some data stores, but many do not, and all documents without the field are folded into one group.
Fess now sets `host` from the URL of a data store document when the data store does not set it. Documents that are
already in the index get the field only when their data store indexes them again. Fess also sets `host` from the URL
of a document that is added without one on the search list screen or through the admin API. A document that you added
that way before gets the field when you add it again with the same URL, roles and virtual hosts, which replaces it.
Updating a document does not fill the field.

**The `host` and `site` fields no longer carry a user name or password.** A crawl configuration whose URL or
path has one, such as `smb://user:password@server/share/`, used to put it into these fields, which search results
return. Documents that are already in the index keep the old values until they are indexed again; an incremental crawl skips unchanged
documents. The `url` field changes only for the `smb:` and `smb1:` paths described next.

**A user name and password in an `smb:`, `smb1:` or `ftp:` crawling path are no longer stored.** They are now taken out
of the paths of a file crawl configuration before the crawl, and out of its included and excluded path patterns, so the
`url` and `thumbnail` fields, which search results return, and the failure URLs no longer have them. **The URL and the
ID of `smb:` and `smb1:` documents change.** Those of `ftp:` documents do not: the FTP crawler already left the user name
and password out of their URLs. The `smb:` and `ftp:` crawlers never authenticated with them. SMB1, which did, still
does, unless a File Authentication covers the server; that one is used instead. SMB1 uses one account for a server in a
configuration: the first one written in its paths, also for its paths of that server that have none. Put paths that need
another account into a separate file crawl configuration; File Authentication, too, holds one account for a server.
Register the credentials in File Authentication.

If a crawl configuration has such a path:

- Change the password. With an `smb:` or `smb1:` path, it may have been shown in search results.
- For `smb:` and `smb1:`, the next crawl indexes the documents again under the new URL. The documents indexed before
  stay, password included, until they expire ("Delete old documents" of the General screen, `day.for.cleanup`), and for
  good if that is `-1`. Delete them (System Info > Search).
- Delete the failure URLs of these paths (System Info > Failure URL). The screen does not show the user name and
  password of a URL, but they are stored with it.
- A pattern loses only a user name and password that it writes after `://` as a crawling path of the configuration does.
  Change a pattern that writes them as a regular expression, such as `smb1://.*@server/...`, yourself, and check the
  patterns of settings outside the crawl configuration, such as path mappings and labels: they are matched against URLs
  without them.

**Some `/api/v2` parameters are now limited.** `collapse_group` of the search and the text parameters of the
suggest-words, popular-words, related-content and related-queries APIs are limited to `api.param.max.length` (default
1000) characters and `api.param.max.array.size` values, `track_total_hits` to 100 characters, and a suggest-words `q`
to `api.suggest.max.terms` (default 20) terms. A request over a limit is answered `400 invalid_request`.

**`/api/v1` and the classic API limit the search keyword and the chat.** With the 15.11 build of `fess-webapp-v1-api` and
`fess-webapp-classic-api`, a `q` longer than `api.param.max.length` (default 1000) is refused: `/api/v1` answers `400`
and `/json` answers with `status` 1 in the body. So is an `ex_q` value or an `as.*` condition longer than
`api.param.max.length`, and more than `api.param.max.array.size` (default 100) `ex_q` values; `/api/v1/chat` and
`/api/v1/chat/stream` refuse the same `ex_q`. Until 15.10 an `ex_q` or `as.*` value longer than `query.max.length`
(default 1000) was dropped without notice, so the filter was lost and a broader result came back. `/api/v1/chat` and
`/api/v1/chat/stream` are counted with `/api/v2/chat` for the requests a caller may send in a minute
(`api.chat.rate.limit.per.user.per.minute`, default 30) and for the requests it may have running at the same time
(`api.chat.max.concurrent.requests.per.user`), and answer `429` over a limit. A client that sends longer keywords or
more chats needs a higher limit.

**The chat clients of the LLM plugins cap each retry wait and retry less.** On a rate limit or a server error the
chat clients wait and retry. With the 15.11 build of `fess-llm-openai`, `fess-llm-gemini` and `fess-llm-bedrock` a
single wait is at most `rag.llm.<name>.retry.max.delay.ms` (default 60000) milliseconds; until 15.10 it was uncapped
(`fess-llm-openai` and `fess-llm-bedrock` honored a `Retry-After` of up to 10 minutes), so one model call could wait
about 17 minutes without a `Retry-After`. The three plugins also lower the default of `rag.llm.<name>.retry.max` from
10 to 3 attempts, the value of `fess-llm-claude` and `fess-llm-ollama`: a call waits about 6 seconds in total. With
`fess-llm-openai` and `fess-llm-bedrock` it waits up to 2 minutes when the server asks for 60 seconds or more every
time; `fess-llm-gemini` does not read `Retry-After`. Set `rag.llm.<name>.retry.max=10` to keep the old count.

**A virtual host restricts suggest and popular words.** Until 15.10 `/api/v2/suggest-words` and
`/api/v2/popular-words` treated the key of a virtual host as one more `label`, so a request with a `label` was also
answered with the words of other virtual hosts that had that label, and with every word of its own host whatever the
label. 15.11 requires the key in addition to the labels. A virtual host is offered an additional word only if one of
the labels of the word belongs to that host, and then without a `label` too. Run the Suggest Indexer after the
upgrade so that the additional words get the key of their host.

**The classic API plugin honors `login.required`.** While it is on, `/json` and `/suggest` of
`fess-webapp-classic-api` answer `401` to an anonymous caller, as `/api/v1` and `/api/v2` do; the ping is still served.
A valid access token still works for search, scroll, labels, popular words and suggest, and the favorites need a
logged-in user. Update the plugin to its 15.11 version to get this.

**Bad words and elevate words are limited to 120 characters.** The Bad Word and Elevate Word screens and the admin API
refuse a longer word, and a CSV upload skips it with a warning. A longer elevate word saved earlier can be deleted but
not edited.

**Every bad word and additional word is applied.** Until 15.10 only the first 1,000 of each were written to the suggest
index, as `page.bad.word.max.fetch.size` and `page.elevate.word.max.fetch.size` set, and the rest were ignored without a
message. 15.11 reads them all and no longer has these two keys. After the upgrade the Suggest Indexer also applies the
words that were ignored until now.

**The Label field of the web and file crawl configuration screens was removed, with
`form.admin.label.in.config.enabled`.** The field was shown only when that key was `true`, and what you selected in it
was never saved. To give documents a label, set the included paths of the label.

**The AI summary is a new experimental feature, off by default.** `POST /api/v2/search/summary` writes a short summary
of the top hits of a search. The bundled theme does not show it; a theme that supports it, such as the `helpdesk` theme
of [fess-themes](https://github.com/codelibs/fess-themes), shows it above the results. It is enabled by
`rag.summary.enabled=true` and needs an LLM plugin (`rag.llm.name`), but not `rag.chat.enabled`. While it is off, the
endpoint answers `400 invalid_request`, `GET /api/v2/ui/config` reports `features.ai_summary_enabled` as `false`, and
nothing changes. At start, the web application writes a WARN while it is enabled, as for the other experimental
features. It is separate from the AI search mode (the chat): the LLM call uses the parameters of the `searchsummary`
prompt type of the LLM plugin (`rag.llm.<name>.searchsummary.temperature`, `.max.tokens`, `.thinking.budget`, ...), not
the chat's `summary` prompt type, and generates no more than `rag.summary.max.tokens` (default 2048) tokens.
`rag.chat.permissions` and `rag.chat.labels` do not apply to it. Its usage is recorded unless
`rag.summary.log.enabled=false`, and is shown on the AI Summary tab of the search log screen. Use the LLM plugins of
15.11: they give the `searchsummary` prompt type its defaults. When the summary is rate limited (by the LLM or by
`api.summary.rate.limit.per.user.per.minute`), `features.ai_summary_rate_limit_notice` of `/api/v2/ui/config` asks the
theme to say that the summary is unavailable instead of only hiding it; set
`rag.summary.rate.limit.notice.enabled=false` to keep it hidden.

**`POST /api/v2/chat` answers a failure of the LLM with its own status.** Until 15.10 every failure was
`500 internal_error`. Now an LLM that is rate limited, unreachable, slow, unauthorized or without the configured
model is answered `503 service_unavailable`, and `error.details.error_code` carries the same code as the `error`
event of `/api/v2/chat/stream` (`rate_limit` for a rate limit). A client that treated `500` as the only failure
should also handle `503`. When no LLM client is available, the `error_code` of `/api/v2/chat/stream` is now
`service_unavailable` instead of `unknown`.

**A job whose child process fails is now recorded as failed.** Until 15.10, the Suggest Indexer, Thumbnail Generator,
chunk vector indexer and Python jobs only logged a warning when their process failed or ran out of time, and were
recorded as successful. 15.11 records such a job as failed, as a crawl job already was, and a job script that runs
several of them in a row stops at the first failure.

**A search address that is too long is answered with `414`.** With the Tomcat that 15.11 ships, a request line longer
than `tomcat.maxHttpHeaderSize` (8 KB by default) gets `414 URI Too Long`; 15.10 answered `400 Bad Request`. Update a
monitor or client that expects `400`. An over-long request header is still answered with `400`.

**A `fess_config.properties` carried over from 15.10 lacks the keys that 15.11 adds**:
`api.suggest.max.languages`, `api.suggest.max.terms`, `api.summary.rate.limit.per.user.per.minute`,
`api.summary.stream.keepalive.interval.ms`, `theme.api.login.rate.limit.sweep.interval.seconds`, `theme.api.login.rate.limit.idle.window.seconds`,
`rate.limit.ipv6.prefix.length`, `thumbnail.html.image.max.pixels`, `rank.fusion.mode`,
`search_engine.http.connection_timeout`, `search_engine.http.socket_timeout`, the
`bot.challenge.*` keys, the `rag.summary.*` keys, `crawler.ignore.zip.bomb.exception`,
`crawler.ignore.max.content.length.exception`, the `crawler.document.tika.*` keys, `crawler.data.max.bytes`, `crawler.document.max.content.length` and
`crawler.document.max.content.length.mimetypes`. Fess uses the value it ships for each of them and writes a warning
to `fess.log` the first time it reads one. Add the keys from the 15.11 file to stop the warnings.

**Korean suggest words leave out particles, endings and predicates.** Until 15.10 the suggest words taken from
Korean text included particles such as `을`, endings and single jamo. 15.11 drops them with the
`nori_part_of_speech` filter of `analysis-nori`; without that plugin the analyzers are created without the filter.
The analyzers are kept in an index that is only created when it does not exist, so to apply this to an existing
installation with Korean documents, stop Fess, delete the index (`fess_suggest_analyzer` with the default names),
start Fess and run the Suggest Indexer.

**`zh-SG` is read as simplified Chinese, `zh-MO` as traditional Chinese.** Such pages are indexed as `zh-cn` or
`zh-tw` once they are crawled again, so a search limited to `lang:zh` no longer finds them. If your
`fess_config.properties` is carried over or sets `query.language.mapping`, add those of `zh-sg=zh-cn`, `zh-hk=zh-tw`
and `zh-mo=zh-tw` that it lacks; a key may appear only once.

**A document tagged only `zh` is indexed as simplified or traditional Chinese.** Such a document, typically a web page
with `<html lang="zh">`, was stored as `zh` and got no Chinese analyzer. It is now indexed as `zh-cn` or `zh-tw`,
chosen from its text, and as `zh-cn` when the text is not recognized as Chinese. An unchanged page is skipped by the
next crawl: to apply this, turn **Check Last Modified** off on the General screen for one crawl, or delete the documents
first. Reindex does not change it. A search limited to `lang:zh` no longer finds a document once it is indexed this
way; use `(lang:zh OR lang:zh-cn OR lang:zh-tw)` while the index holds both.

**A `lang` saved from the admin screen or the admin API is stored in lower case with a hyphen.** When a document is
saved on Admin > Search list, or sent to `/api/admin/searchlist/doc` or `/api/admin/documents/bulk`, a supported
language is now stored in the form a crawl stores: `zh_CN` or `zh-CN` as `zh-cn` (likewise `zh-tw`, `pt-br`, `en-ie`
and `ckb-iq`). 15.10 stored it as given. The same applies to a data store script that returns `lang` as a Java or
Groovy list, but not to a JavaScript array. Documents already in the index keep their value until they are saved,
sent or crawled again, and Reindex does not change it. Change a search or an API client that filters on the old
value, such as `lang:zh_CN`, to `lang:zh-cn`, or to `(lang:zh_CN OR lang:zh-cn)` while the index holds both. Keep the
parentheses: without them, other words in the query make the language optional.

**IPv6 clients are limited per /64 network.** Until 15.10, the limits that count by client address counted each IPv6
address on its own, although one host normally has a whole /64. With the default `rate.limit.ipv6.prefix.length=64`,
clients in one IPv6 /64 now share the per-address login limit and its lockout, the request limits and blocks
(`rate.limit.*`) and the per-minute limits for guests (such as the AI search mode, the search result export and the AI
summary). The login limit per address and user name still counts each address. Set
`rate.limit.ipv6.prefix.length=128` to count each address on its own, as before. `rate.limit.whitelist.ips`,
`rate.limit.blocked.ips` and `rate.limit.trusted.proxies` still match single addresses, and IPv4 clients are not
affected. If IPv4 clients reach Fess over IPv6 through an address translator (NAT64 or SIIT, for example `64:ff9b::/96`),
they all fall into one /64; set the length to `128` there.

**The chat requests a caller has running at the same time are limited.** `POST /api/v2/chat` and
`/api/v2/chat/stream` together run at most 3 requests at once for a signed-in user or, for an anonymous caller, for a
client address (an IPv4 address or, by default, an IPv6 /64 network, as above), so anonymous callers behind the same
proxy or NAT, or in the same /64, share them. A request over the limit is answered `429` with `Retry-After` and
`details.reason` = `concurrent_limit`. To change the limit, set the system property
`api.chat.max.concurrent.requests.per.user`; `0` turns it off. The limit is counted on each node.

**An empty chat restriction in `system.properties` keeps the variable from applying.** In 15.10, saving the general
settings through the admin API could write `rag.chat.permissions=` and `rag.chat.labels=` with no value, and a stored
value wins over `-Dfess.system.rag.chat.permissions` and `FESS_SYSTEM_RAG_CHAT_PERMISSIONS`, and the same for the
labels. If you set one of these options and `system.properties` has the empty line, remove the line while Fess is
stopped. 15.11 no longer writes it.

**A crawl that loses documents on an error of the search engine or the indexer now fails.** Until 15.10, the crawler
ended normally, and the job was recorded as successful although documents had not been indexed, when `IndexUpdater`
ended on an error such as `OutOfMemoryError` or after repeated errors, when a request that sends documents failed (web,
file and data store crawls), or when a request to the search engine failed while a URL was crawled. Now the crawler
exits with status 1, so the job is recorded as failed, and the crawling session has a failed status. The crawl goes on
with the other documents. No failure URL is stored for a failed request. Data store documents that the search engine
rejects inside a bulk response still get failure URLs, as before. A data store configuration whose documents were left
out does not delete its old documents, and keeps the document count of its previous crawl. A document that the search
engine rejects with status `400` is the problem of the document and does not fail the job; a rejection with another
status, for example because a shard is not available or the index is read-only, does. Errors that repeat still end the
indexer, as before. Stopping a job and the `QueueTimeout` of the indexer are reported as before.

**A crawl follows only the protocols of its configuration type.** Until 15.10, `crawler.web.protocols` (default
`http,https`) and `crawler.file.protocols` (default `file,smb,smb1,ftp`) were applied to the start URLs and paths
only, so a web crawl also followed a link or redirect to `file:`, `smb:`, `smb1:` or `ftp:`. Now a web crawl follows
only the web protocols, a file crawl follows only the file protocols, and other URLs are skipped. To index files that
a web site links to, create a file crawl configuration for them. Adding a protocol to `crawler.web.protocols` also
lets a web crawl configuration use it in its start URLs. If you removed `file` from `crawler.file.protocols`, local paths, which are crawled as
`file:` URLs, are now skipped.

**A file crawl gives the POSIX owner and group a role only when they can read the file.** Until 15.10 a `file:` crawl
gave both a role whatever the mode of the file, for example `0600`. Run the file crawls again to apply this to documents
that are already indexed.

**With `ldap.samaccountname.group=true`, a group no longer gives its role to the members of a group of the same name.**
Until 15.10 the `sAMAccountName` of each group of a user was found by searching the base DN for the group's common name,
so when groups in different organizational units shared a name, a user could get the role of another one of them. 15.11
reads each group from its own entry, so a user sees the documents of the groups they belong to and no longer those that
were allowed to a same-named group elsewhere. Check the permissions of documents that were found this way. A group
outside the base DN, or whose name `ldap.group.name.with.underscores` rewrites, is now resolved too. If the account of
`ldap.admin.security.principal` is not allowed to read a group entry, the user's group resolution now fails (see
"A user whose LDAP groups are not all resolved" under 15.10) instead of the group being skipped silently, so give that
account read access to the groups.

**`bin/fess-setup rekey` moves an installation to its own `app.cipher.key`.** An installation that runs on the shipped key
`___change__me___` (the admin screens show a warning icon for it) can change the key without entering its passwords again:

1. Back up the search engine data and `system.properties`.
2. Stop Fess.
3. Set a new key of 16, 24 or 32 ASCII characters as `app.cipher.key`, in `fess_config.properties` or as
   `FESS_CONFIG_APP_CIPHER_KEY`.
4. Run `bin/fess-setup rekey` to see what would be converted, then `bin/fess-setup rekey --apply`.
5. Start Fess.

It converts the passwords and `{cipher}` parameters of web, file and data store configurations and of web and file
authentications, the `{cipher}` values in `system.properties` such as the LDAP admin password, and the favorites of
logged-in users. Search, click and chat logs keep the earlier user codes, so analytics count a user twice across the
change. `--old-key <key>` converts from another key than the shipped one. A backup or configuration export made before the
change holds values under the old key; run the command again after restoring one.

* The command reads the key and the search engine settings from `fess_config.properties` and from their `FESS_CONFIG_*`
  variables in the shell it runs in. It does not read `/etc/sysconfig/fess`, `/etc/default/fess` or `bin/fess.in.sh`, so
  export what you set there first, or give the search engine with `--url`. The RPM and DEB packages have it at
  `/usr/share/fess/bin/fess-setup`.
* `system.properties` belongs to each server: run the command on every server that keeps a password there.
* With Docker, add `FESS_CONFIG_APP_CIPHER_KEY` to the environment of the Fess service and run the command in a new
  container while Fess is stopped. As the image does, the command reads `fess_config.properties` and `system.properties`
  from `/opt/fess` when they are there.

  ```bash
  docker compose stop fess01
  docker compose run --rm --entrypoint /usr/share/fess/bin/fess-setup fess01 rekey --apply
  docker compose up -d
  ```

  The new container does not see a `system.properties` that is not on a volume, and recreating the container loses that
  file, so enter the LDAP admin password again afterwards.

**The RPM and DEB packages install `fess_config.properties` with mode `0640`.** The file holds `app.cipher.key` and
the initial admin password, and until 15.10 it was installed with mode `0644`. An upgrade also restricts an existing
`/etc/fess/fess_config.properties` that other users can access, and such copies of it that `dpkg` and `rpm` leave beside
it (`.dpkg-old`, `.dpkg-dist`, `.rpmsave` and the like): it sets mode `0640`, owner `fess` and group `fess`. If you set
another `FESS_USER` in `/etc/sysconfig/fess` or `/etc/default/fess`, that user becomes the owner instead. An account that
read the file as one of those other users now needs the `fess` group or `sudo`.

**If a systemd drop-in changes both `User=` and `Group=` of the service**, add that user to the `fess` group before the
upgrade. Otherwise the service cannot read the file afterwards.

A file that others cannot access keeps its owner and mode. This includes a file that the upgrade replaced with the copy
of the package, which is owned by `fess:fess`: if you set another `FESS_USER`, give that user read access to it. The
upgrade also leaves these as they are:

* A symbolic link. To restrict the file that `fess_config.properties` links to, run these, which follow the link:

  ```bash
  sudo chgrp fess /etc/fess/fess_config.properties
  sudo chmod 640 /etc/fess/fess_config.properties
  ```

* A file with more than one hard link.
* Copies that you made, such as `fess_config.properties.bak`. Delete them or restrict them yourself.

The RPM package now requires `findutils` and `util-linux`, which `dnf` installs and `rpm -U` does not. If other users can
still read `fess_config.properties` after the upgrade (a link, for example, or no `fess` group together with another
`FESS_USER`), the upgrade prints a warning.

**The init script of the RPM and DEB packages no longer creates the PID file as root.** `bin/fess` writes it as the
Fess user, so a `PID_DIR` that you set in `/etc/sysconfig/fess` or `/etc/default/fess` must be a directory that this
user can write to. With a directory such as `/var/run`, `/etc/init.d/fess start` reports a failure while Fess keeps
running, and `stop` and `status` do not find it. The default (`/var/run/fess`) and the systemd service need no change.
On a DEB system where you edited `/etc/init.d/fess`, `dpkg` asks whether to keep your version.

**The SysV init scripts now pass `FESS_PORT`, `FESS_LOG_LEVEL` and similar values of the environment file to Fess.** The
15.10 scripts ignored them, so check the values in `/etc/sysconfig/fess` or `/etc/default/fess`.

**Editing a document on the search screen of the administration pages is narrower.** The screen no longer sets
`thumbnail`, the `config_id` of an existing document cannot be changed, changing its `url` removes its stored
thumbnail, and a `file:`, `smb:`, `smb1:`, `ftp:`, `s3:` or `gcs:` URL cannot be added or changed. Crawling and the
admin API are not affected.

**The additional query is parsed on its own.** This matters only if you customized `QueryHelper`. A value of
`additionalQuery` with `OR` can now return fewer results, one that starts with `AND` or `OR` makes every search fail,
and a subclass has to override `applyAdditionalQuery`, not `appendAdditionalQuery`, to change the search condition.

**Path mappings rewrite the cached page one quoted value at a time.** If a "Displaying" or "Crawling/Displaying"
mapping no longer rewrites a link on the cache view as you expect, check that its regular expression does not span a
quotation mark and that `$1` in its replacement means the first group of that expression. A mapping that takes too
long on a page is skipped there with a warning in `fess.log`.

**A very large image no longer makes a thumbnail of an HTML page.** An image of more than
`thumbnail.html.image.max.pixels` pixels (width × height, 100,000,000 by default) is skipped. Raise the setting in
`fess_config.properties` to use larger images.

**The storage screen and `/api/admin/storage` refuse object names with control characters.** Fess can no longer
upload, download, tag or delete an object with, for example, a tab or a line break in its name.

**Changes are refused while the configuration or user indices are rebuilt.** While Admin > Maintenance > "Rebuild Config
Index" rebuilds them, every node refuses changes: the admin screens show an error, the admin API and the password,
favorite, tag and passkey requests of `/api/v2` answer HTTP 503, and the password cannot be changed on the login screen.
Search, chat and signing in with a password go on. A passkey sign-in can fail, because it is recorded in the passkey index,
which also blocks writes while it is copied.

This lasts until the rebuild ends, however long that takes, and a second rebuild is refused until then. If the node that
rebuilds stops, it ends within `coordinator.heartbeat.ttl` (3 minutes by default). If a rebuild hangs, you have to
restart the node that runs it: until then changes are refused, and deleting the document in `fess_config.coordinator`
does not help, because the node writes it again. If that node cannot renew this state for as long as
`coordinator.heartbeat.ttl`, because it stalls or cannot reach the search engine, the other nodes accept changes and a
second rebuild until it can again.

A node of an earlier release does not know this state, so update every node before you rebuild. On such a node, or for a
change that was already being saved when the rebuild started, saving a user, role, group or passkey fails instead of
being lost, and a part of the change, such as the LDAP entry, may already be written. A write that arrives while an
index is being recreated can stop the rebuild, with its documents left only in the backup index, so rebuild while no one
is changing users or registering them in bulk.

If Fess stops during a rebuild, an index named `<index name>.backup.<timestamp>` can be left. Fess does not delete it,
and it may be the only complete copy of the documents: the original index can be missing or partly filled, and Fess
creates a missing index again at startup with the default data. A copy that the rebuild started runs in OpenSearch and
can go on after Fess has stopped, so first wait until `GET /_tasks?actions=*reindex` lists no task. Before you delete a
backup, check that your own settings and users are in the original index, and recover them from the backup if they are
not. Do not judge this by the document counts alone: an index with only the default data can have as many documents as
the backup. One that has some of your data but fewer documents than the backup may be only partly restored: add the
missing ones with a `_reindex` request that has `"op_type": "create"` (and `"conflicts": "proceed"`), which leaves
existing documents as they are. Do not copy a backup over an index that already has your data without these settings,
because that overwrites what was changed since the backup was made. Even with them, documents deleted since then come
back. Once the documents are recovered, run the rebuild again for the same indices: a user index can still reject
writes. A recreated index has its aliases from the start, so Admin > Backup reads it even while it holds only part of
the documents. A rebuild of an earlier release added them after the copy back, so an index that such a rebuild left
without aliases is not in the backup file until you rebuild it again.

**Scheduled jobs do not start while the configuration or user indices are rebuilt.** A job that is due then is not run
later; a WARN names it if job logging is on for it. "Rebuild Config Index" also leaves the `fess_config.coordinator`
index as it is, because every node writes to it all the time.

**Maintenance operations are not started while a job is running.** On Admin > Maintenance and in
`/api/admin/maintenance`, reindex, reloading the document index, deleting the crawler index and "Rebuild Config Index"
(log indices included) name the running jobs and do nothing (the API answers HTTP 400). Run them again after those jobs
have finished or been stopped. Every job on every node counts, including those run every minute, such as the Thumbnail
Generator, so try again if one of them is named. A script that cron starts at the beginning of a minute meets those jobs,
so let it wait some seconds or try again. A job script that calls one of these operations counts too, so it is always
refused. A job of a node that stopped or was restarted while the job ran counts for up to `coordinator.heartbeat.ttl`
(3 minutes by default), and the jobs of a node of an earlier release are not seen at all. A job that starts after an
operation has started is not stopped, except for the jobs that write documents during a reindex (see the next paragraph)
and for every job while "Rebuild Config Index" rebuilds the configuration or user indices.

**The jobs that write documents fail while a reindex runs.** The crawl jobs (web, file and data store, the Default
Crawler included), the content chunk vector indexer, the tag updater, the label updater, and the score booster when a
booster is configured end at once, because what they wrote to the old index would be lost. `fess.log` has a WARN with
`The job was not run because documents are being reindexed`, and so does the job log of a job with logging on. Run them
again after the reindex, or leave them to their next schedule. This is so with "Replace Aliases" unchecked too, until
the copy ends. Log aggregation goes on, and keeps the user tag changes until the reindex ends; a change beyond
`user.tag.queue.max.size` is dropped with a WARN, and the Tag Updater restores it. The reindex stays locked until the
copy ends, however long it takes, unless Fess can no longer read the task; when the node which runs it stops, the lock
goes after `coordinator.heartbeat.ttl` (3 minutes by default). Changes made while the documents are copied through the
search list (screen or API) or the documents API, and favorites and click counts added then, can still be missing from
the new index, and a document deleted then can come back. The nodes of an earlier release run these jobs as before.

**Reindex and reloading the document index are not run at the same time.** A reload closes the index that a reindex
copies from, which failed the reindex. While one of them runs on any node, the other one is not started and reports the
operation as running on that node (the API answers HTTP 400). The nodes of an earlier release do not check for the
other operation. The lock of a reindex goes when the node which runs it stops, but the search engine goes on copying,
and a reload in that time still fails the copy. If a reload could not release its lock, reindex is refused too until the
lock expires (`coordinator.operation.ttl`, 2 hours by default). That lock goes within `coordinator.heartbeat.ttl` if the
node that holds it stays stopped, but a node restarted with the same host name and process ID still counts as its
holder: delete the `reload_doc_index` document of the `fess_config.coordinator` index then.

**A document that is taken for a zip bomb is indexed with the beginning of its text, and the ratio is 2.** 15.10 rejected
a text of more than 10,000,000 characters only when it was also more than 100 times longer than its file, and recorded it
as a failure URL. 15.11 takes it for a zip bomb from 2 times, stops the extraction there, and indexes the document with
the first 1,000,000 characters of its text, with a WARN `The extracted text is truncated` in the crawler log. So an
ordinary archive or office document that large is found by the words in those characters, not by the ones after them, and
it is indexed without content when they hold no text. In `fess_config.properties`, set
`crawler.document.tika.max.compression.ratio=100` to take its whole text as 15.10 did (this needs more crawler heap), or
`crawler.ignore.zip.bomb.exception=false` to record it as a failure URL again. After a change, an indexed document is
read again only when the file changes: run a crawl once with "Check Last Modified" of the General screen turned off. A
data store crawl keeps the beginning of the text in the same way. With `crawler.ignore.zip.bomb.exception=false` or
`crawler.ignore.content.exception=false`, none of the text is kept, and a data store crawl handles such a document as its
plugin handles a failed extraction. If you have your own copy of `crawler/extractor+tikaExtractor.xml`, take the 15.11
file and set the limits with the `crawler.document.tika.*` keys: a copy from 15.10 keeps its own limits, ignores these
keys, and keeps none of the text of a document over those limits.

**`library` also finds `library's` in the title and content after the index is rebuilt** with Admin > Maintenance >
reindex: the analyzer now strips the English possessive.

**Portuguese (Brazil) plurals such as `ações` and `animais` are found by their singular after the index is rebuilt.**
`brazilian_analyzer` now stems the singular of these plural endings as well as the word as written. An existing index
keeps the old analyzer until it is rebuilt with Admin > Maintenance > reindex. A protected word or a stemmer override
result with one of these endings can also be found by its singular.

**Sample words are no longer excluded from stemming.** The shipped `protwords.txt` of 31 languages listed sample
words such as `sample` (English), `recherche` (French) or `mundo` (Spanish), so these words did not match their
inflected forms. A new installation does not have them, but an existing one keeps its dictionary files: delete the
sample words in System > Dictionary for the languages you use, then run Admin > Maintenance > Reindex with "Replace
Aliases" checked. "Reset Dictionaries" also removes them, but it replaces every dictionary with the shipped one,
including your own entries. With `search_engine.type=vanilla` or `aws` (or the deprecated `cloud`), the words are in
the index settings, so a reindex with "Replace Aliases" is enough.

**On a plain OpenSearch, the character mappings match the dictionary files after the index is rebuilt.** With
`search_engine.type=vanilla` or `aws` (or the deprecated `cloud`), the index settings carry their own copy of
`mapping.txt`, and it had fallen behind: `report.pdf` or a domain name stayed one word in `title` and `content`, so
`report` did not find it; variant kanji such as `濵`, `渊` and `貮` did not match their common forms; and `①②` was read
as `12`. An existing index keeps the old copy until you run Admin > Maintenance > Reindex with "Replace Aliases"
checked. No re-crawl is needed. The default search engine type is not affected.

**A restricted search engine user needs the `cluster:monitor/task/get` permission to reindex.** Fess reads the reindex
task until it ends, also when "Replace Aliases" is unchecked, and when the configuration indices are rebuilt. Without the
permission the copy counts as failed: the aliases are not switched, and the reindex is unlocked while the copy goes on.

**A failed `CommandChain` command is now an error.** This matters only if you added `CommandChain` to
`authenticationManager` in `app.xml`. Until 15.10, when a command exited with a code other than 0, Fess still reported
that the user was saved or deleted or that the password was changed. Now the operation fails. Your commands have to exit
with 0 on success, and the delete command also when there is nothing to delete, or the user cannot be deleted in Fess.
A failed delete, or a failed save that renames a user and sets a password, leaves the user in Fess without their
passkeys.

**The maximum sizes of the crawler can be set in `fess_config.properties`.** `crawler.document.max.content.length` and
`crawler.document.max.content.length.mimetypes` override `crawler/contentlength.xml`, and `crawler.data.max.bytes` sets
the largest data that a web or file crawl keeps for a document (37,000,000 bytes). Left blank, nothing changes. If you
have your own copy of `crawler/contentlength.xml`, set the class of `contentLengthHelper` to
`org.codelibs.fess.crawler.helper.FessContentLengthHelper` to use the first two keys.

**A file or page over the maximum content length is indexed by its name.** Until 15.10 the crawler recorded it as a
failure URL and did not index it. 15.11 indexes it without its content, with the permissions it has, and writes a WARN
`The content is over the maximum length` to the crawler log. Set `crawler.ignore.max.content.length.exception=false` to
record it as a failure URL again. A sitemap over the limit stays a failure, and data store crawls are not changed. If
the General screen has a "Failure Count" of 0 or more, delete the failure URLs of such files, or the crawler keeps
skipping them. A document without content is read again only when the file changes: after raising a limit, run a crawl
once with "Check Last Modified" of the General screen turned off. The limit also
applies when Fess delivers a file from a search result (`search.file.proxy`, on by default): such a link answers 404 and
the file is not sent.

**The crawler client decides the file name of a document.** The `filename` field, the title of a document without
one, the name of a download and the resource name given to the text extractor come from it. A web server that sends
`Content-Disposition` gives that name instead of the last segment of the URL, as does an S3 or GCS object that has
it. A download of the Playwright crawler has the name that the browser gives it (for example `get.pdf` for a PDF at
`/get.php`). The name is taken before path mapping, so a mapping that changes the last segment of a URL no longer
changes it. To apply this to documents that are already indexed, run a crawl once with "Check Last Modified" of the
General screen turned off.

**The search box of the bundled theme shows matching recent searches while you type.** Searches made before the
upgrade are not matched: the typed text is compared with the new `originalSearchWord` field of the search log, which
only 15.11 writes. They are still listed when the empty box is clicked, and they match again once they are searched
again. Fess adds the field to the existing search log index at startup.

**Requests to the search engine now time out.** Until 15.10 a search engine that stopped answering held the threads of
Fess until a restart. Fess now gives up connecting after 10 seconds (`search_engine.http.connection_timeout`) and
waiting for data after 5 minutes (`search_engine.http.socket_timeout`). If you raised one of the timeouts such as
`index.bulk.timeout` to 5 minutes or more, raise `search_engine.http.socket_timeout` above it. `0` turns a timeout off.

**A search that the search engine does not answer in time is no longer reported as an invalid query.** Until 15.10, a
search with no answer within `index.search.timeout` (3 minutes by default) was sent a second time with the query
escaped, and `/api/v2/search` then answered `400` after twice that time. It now answers `503` after the first wait. The
admin search list API and the v1 search API answer `500` instead of `400`. `/api/v2/documents/export` and
`/api/v2/documents/all` answer `503` instead of `500` when a search times out before they have sent a document.

**The Playwright crawler gives web authentication only to the configured servers.** Until 15.10, the user name and
password of the first BASIC, DIGEST or NTLM web authentication were given to every server that asked for them. With the
15.11 `fess-crawler-playwright` plugin, each web authentication is given only to the server that its hostname and port
name, over HTTP and HTTPS, and all of them apply, not only the first. If a crawl has to log in to another host as well,
add a web authentication for it. With a blank port, a redirect that the browser follows by itself to another port is not
covered until a URL of that port is crawled. With a blank hostname, the credentials still go to every server that asks.

**FTPS checks the server certificate and transfers data over TLS.** This concerns file crawls of `ftp://` paths that set
`client.isImplicit` (`true` for implicit FTPS, `false` for explicit FTPS); plain FTP is not changed. Until 15.10, by
default only the validity period of the certificate was checked, and listings and files were transferred unencrypted.
15.11 verifies the certificate chain with the trust store of the JVM, requires the certificate to name the host in the
path, and protects the data connection (`PROT P`). A server with a self-signed certificate, a
certificate from a private CA or one that does not name that host is now rejected. Import the CA certificate into the
trust store of the Fess JVMs (the crawler, the thumbnail process, and the web application, which reads a file that is
opened from the search results) and use a host name that the certificate names, or accept any certificate with
`client.trustManager=all` in the "Config Parameters" of the file crawl (`crawler.param.trustManager=all` for a data store that crawls files).
A server that requires TLS session resumption on data connections, as vsftpd does by default (`require_ssl_reuse=YES`), does not
work: turn the requirement off on the server (`require_ssl_reuse=NO`). `trustManager=all` does not change this.

**The Playwright crawler sends request headers only to the crawled site.** With Chromium (the default) and the 15.11
`fess-crawler-playwright` plugin, the request headers of a web crawl (the "Request Header" page) are added only to a
request whose scheme, host and port are those of the URL being crawled, and for an `http` URL on port 80 also to
`https` on port 443 of that host. Until 15.10, the browser sent them with every request, including those for images,
scripts and frames of other servers. A redirect to another host, a subdomain included, no longer gets them: if
`example.com` redirects to `www.example.com`, crawl the `www` URL. The robots.txt of a redirect target outside the
crawled site is fetched without them, and a `401` or `403` answer there allows every URL of that origin for the
rest of the crawl. Windows that a page opens and WebSocket connections do not get them, and service workers are
bypassed while headers are configured. Every URL that the crawler itself fetches still gets them, whatever its host.
Firefox and WebKit still send them with every request, and now log a warning.

**Wildcard and fuzzy words with uppercase letters now match the title and the content.** A query such as `Serv?r`
or `Servr~` found nothing, because such a word is not analyzed while the title and the content are indexed in lower
case. It is now lower-cased for `title`, `content`, `important_content` and their query-language fields, whatever
`lowercaseWildcard` in `fess_query.xml` says; that property still applies to the other fields. If you changed the
mapping so that the title or the content keeps the case, an uppercase wildcard or fuzzy word no longer matches there.

**"Use Browser Locale" of the General settings now takes effect, and is on by default.** Until 15.10, a search
without a `lang` parameter also searched the fields of the browser's language, such as `title_ja`, whether this
setting was on or off. That is still the behavior after the upgrade. Turn the setting off to search no language
fields for such a request; `query.default.languages`, when set, comes first as before. The value is now stored as
`search.browser.locale.enabled` in `system.properties`, and the former `search.use.browser.locale` is no longer read,
so a `false` saved by an earlier version does not turn the browser locale off. A script that sends
`search_use_browser_locale` as `false` to the admin general API, such as one that sends back a body it read from
15.10, now turns it off: leave the field out or send `true` to keep the behavior.

## Upgrading to 15.10

**Some features are now marked experimental.** An experimental feature may change incompatibly or be removed in a
future release. Migration of the data in the indices or fields that such a feature created is not guaranteed.
Changes, removals and promotions to a regular feature are announced in the release notes and in this file. If you
notice any issue, please let us know on the [forum](https://discuss.codelibs.org/c/FessEN/).

| Feature | Enabled by | Default |
|---|---|---|
| Passkey (WebAuthn) login | `passkey.enabled` | off |
| OpenSearch session store | `FESS_SESSION_STORE=opensearch` | off |
| Similar-documents API | `api.search.similar` | off |
| User tags | `user.tag.enabled` | off |
| Engine-side rank fusion | `rank.fusion.engine.enabled` | off |
| Semantic search | `content_chunker.search.enabled` | off |
| Content chunking | `content_chunker.enabled` | off |
| AI search mode (RAG chat) | `rag.chat.enabled` | off |

User tags, engine-side rank fusion, semantic search, content chunking and the AI search mode, released in earlier
versions, are experimental from 15.10. The designation itself changes neither their behaviour nor their settings.
At start, the web application writes a WARN for each experimental feature that is enabled; a feature that is off
writes nothing.
`GET /api/v2/documents/{docId}/similar`, new in 15.10, answers `400 invalid_request` unless
`api.search.similar=true`.

**Chat answers carry no images.** The `html_content` of a chat answer (`done` event of
`/api/v2/chat/stream`) no longer keeps `<img>` elements, whether the model wrote them as Markdown or as HTML.
The bundled theme already left them out. A client of its own that showed them now shows the text without the
image.

**The admin console no longer ships Bootstrap, AdminLTE, jQuery, Popper, moment.js, the date/time pickers or
the form validator.** Fess 15.9.0 loaded them from `css/admin/` and `js/admin/`. The console now uses its own
`css/admin/admin.css` and `js/admin/admin.js` (plain JavaScript), Font Awesome 7 Free under
`css/admin/fontawesome/`, and follows the operating system's light or dark setting. Nothing changes in the
data or the settings. If you added your own admin page, theme tweak or script that relies on the removed
libraries, change it:

* `$`, `jQuery`, `moment`, `$.fn.modal`, `.tooltip()`, `.daterangepicker()` and `.timepicker()` are not defined
  on admin pages. The `data-toggle="modal|collapse|tab"`, `data-target` and `data-dismiss="modal"` attributes
  of Bootstrap keep working; tooltips are the browser's own `title` text.
* The class names the admin JSPs use (`card`, `btn`, `form-group`, `row`, `col-sm-*`, `modal`, `table`, ...) are
  kept, but only the ones `admin.css` defines. A Bootstrap class it does not define has no effect.
* The search log screen takes its time range from two native date-time inputs; the value sent to the
  server (`yyyy-MM-dd HH:mm - yyyy-MM-dd HH:mm`) is unchanged.

**A secret can be given by an environment variable, and Fess warns about one that is a JVM option.** A
`-Dfess.config.<key>` or `-Dfess.system.<key>` option is part of the command line that `ps` and `docker top` show, and
Fess repeats those options on the command line of every crawler, suggest, thumbnail and chunk process it starts, so
a password or an API key given that way is readable by every user of the machine. Fess now also reads a setting from
the environment variable made from its key: `FESS_CONFIG_` (for a `fess_config.properties` key) or `FESS_SYSTEM_`
(for a `system.properties` key), then the key in upper case with each character other than a letter or a digit
replaced by `_`. For example `search_engine.password` is `FESS_CONFIG_SEARCH_ENGINE_PASSWORD`,
`rag.llm.gemini.api.key` is `FESS_CONFIG_RAG_LLM_GEMINI_API_KEY` and `storage.secretkey` is
`FESS_SYSTEM_STORAGE_SECRETKEY`. The order is the `-D` option, then the variable, then the file (for a `fess.system.`
setting, a value stored in `system.properties` still wins, as it does over the option); an empty variable counts as
not set, and an empty option does not hide a variable that is set. Saving the General settings (the screen or
`PUT /api/admin/general`) does not store a value that a key gets from the option or the variable when the key is not
already in `system.properties`, so a later change of the variable takes effect; a different value is stored and wins
from then on. The child processes inherit the variable. A setting that
the code reads from `system.properties` directly honours neither the option
nor the variable; the rule applies wherever the `-D` option of the key is honoured. `fess-sso-oidc`, `fess-sso-saml`
and `fess-sso-spnego` 15.9.0 read most of their settings that way (for example `oic.client.secret`); to give those by
the option or the variable, use their 15.10.0 releases. `fess-sso-entraid` reads its settings through Fess and
honours both. The values of these variables are masked in System Info.
The web application writes a WARN at start for each `-Dfess.config.*` or `-Dfess.system.*` option that carries
a secret (it names the key and the variable, never the value; an empty option is not reported). A package
installation (deb, rpm) that starts Fess with systemd reads the environment file (`/etc/default/fess`, `/etc/sysconfig/fess`
for rpm) as `EnvironmentFile`, so add a plain `FESS_CONFIG_<KEY>=value` line; with the System V init script, which passes only the
variables it exports itself, write `export FESS_CONFIG_<KEY>=value` instead. Make the file readable by `root` only.
In a container, pass it with `-e` or
`environment:`; `docker inspect` shows it to whoever can use the Docker socket, as it did for `SEARCH_ENGINE_PASSWORD`.

**Fess refuses to start when `app.cipher.key` is not 16, 24 or 32 bytes long.** With `app.cipher.algorithm=aes` (the
shipped value; any value other than `blowfish`, `des` and `rsa` also selects AES) the key is used as its bytes
(`String#getBytes()`, UTF-8 by default on Java 21), and AES takes 16, 24 or 32 of them. Until 15.9 a key of another
length let Fess start without a warning; the first encryption or decryption then failed with `Invalid AES key length`
and every later one failed as well, so saving a web or file authentication with a password, for example, failed. Now
the start stops with a message that names `app.cipher.key` and its length in bytes, as it already did for an empty
key. The other algorithms are not checked.

The key encrypts the passwords of web and file authentications; the parameters of web, file and data store
configurations and of web and file authentications whose name matches `app.encrypt.property.pattern` (by default a
name ending in `password`, `passphrase`, `key`, `token` or `secret`); and the LDAP admin password of the General
settings. Such a stored value starts with `{cipher}` and cannot be read with another key. The key also makes the user
code of a logged-in user, which the search logs and favorites record. If Fess 15.10 does not start for this reason:

* Nothing was ever encrypted with a key of the wrong length, so every `{cipher}` value already stored was encrypted
  with an earlier key. If the key was changed from a valid one, set that key again: the stored values become readable.
* If there is no such key (it was lost, or Fess never ran with a valid one), set a new key of 16, 24 or 32 ASCII
  characters, then enter the values listed above again. For a parameter, replace its whole `{cipher}…` value with the
  plain value: a parameter string that still holds a `{cipher}` value the new key cannot read cannot be saved. The
  edit screen of a web or file authentication shows a password it cannot decrypt blank, with a message, and keeps it
  until one is entered. Under the new key a logged-in user gets a new user code, so the favorites recorded under the
  earlier key are not shown to that user.
* Do not pad or cut the old value to a valid length. That is a different key, and it reads nothing that an earlier
  key stored.

**A search theme no longer gets Bootstrap, Popper or Font Awesome from the web application root.**
`css/bootstrap.min.css`, `css/font-awesome.min.css`, `css/fonts/`, `js/bootstrap.min.js` and `js/popper.min.js`
are removed, so a change to one of them can no longer change every theme. The bundled `bootstrap` theme
carries its own copies under `themes/bootstrap/assets/vendor/` (Bootstrap 5.3.9, was 5.3.0; Popper 2.11.8;
Font Awesome Free 7.3.1, was 5.12.0), and the themes of the `fess-themes` repository that show icons carry
Font Awesome the same way. **A theme that still links a removed file loses its styles, scripts or icons
(`css/font-awesome.min.css` is the common one): update the `fess-themes` themes to the versions released
for 15.10, and for a theme of your own copy the library into the theme and link it as
`{{themePath}}/assets/vendor/...`.** Font Awesome 7 keeps the version 5 and 6 icon names (`fa-search`,
`fa-pencil-alt`, ...) and, with `v4-shims.min.css`, the old `-o` names (`fa fa-star-o`, ...) that Font
Awesome 5.12 did not show. Only `woff2` fonts are shipped.

**Fess now compresses the scripts, styles and SVG files of 1 KB or more itself.** The HTTP connector sends them
as gzip when the client accepts it (`bootstrap.min.css` goes from 232 KB to about 31 KB). Pages (HTML), JSON,
images, downloads, event streams and the NDJSON and CSV exports are not compressed, because the size of a
compressed page can reveal the session token it contains. If a reverse proxy in front of Fess already
compresses, or you want the previous behavior, set `tomcat.compression=off` in `tomcat_config.properties`;
`tomcat.compression.mime=text/html,application/json` there adds the types of pages and JSON.

**Thumbnail images on another host are no longer fetched.** The thumbnail of a document, such as the image named
by the `og:image` of a page, is fetched only when its scheme and host are those of the document or of the URLs
(or paths) of the crawl configuration; an `https` image of an `http` page counts as the same host. This also applies
to every redirect. For a data store crawl, the thumbnail also counts when the crawling path mappings turn it into
the document URL. A document whose thumbnail is skipped loses its `thumbnail` field. To fetch images on other
hosts, for example from a CDN, set `thumbnail.fetch.other.host.enabled=true` in `fess_config.properties` and crawl
those documents again; they are then fetched over `http` or `https` without the request headers, authentication and
cookies of the crawl configuration. Fess then requests any such address a crawled page names, including ones that
only the server can reach.

**A search result whose URL has a scheme outside `search.result.link.schemes` is no longer linked or
redirected.** The setting is new in 15.10 (fess#3777). Its default is the list the bootstrap theme
accepted until now:

```
search.result.link.schemes=http,https,ftp,ftps,file,smb,smb1,storage,s3,gcs
```

The theme reads the list from `result_link_schemes` of `/api/v2/ui/config`, the admin search list
and `/go/` check the same list, and `/go/` answers 404 for a document whose URL (after the "Displaying"
path mappings) uses another scheme. If a path mapping rewrites URLs to a custom scheme such as
`hammerspoon://`, add that scheme to the setting in `fess_config.properties` (comma-separated, without
the colon). Do not list `javascript`, `data` or `vbscript`. A blank value allows no scheme.

**A search word without quotes now also matches similar words, whatever its case.** Fess adds a fuzzy
clause for a plain word of `query.boost.fuzzy.min.length` (4) or more characters. Until 15.9 the clause
was built from the text exactly as typed, so `servr` matched `server` but `Servr` matched nothing. Since
15.10 (fess#3726) it is built from the analyzed terms, so the case no longer matters and a misspelling is
corrected for every plain word. The clause is still skipped for text with a digit (fess#3741, set
`query.boost.fuzzy.digit.enabled=true` to include it), for Han, Hiragana, Katakana and Hangul text
(`query.boost.fuzzy.cjk.enabled`), and for a word in double quotes, which is an exact match since fess#3670.

What changes in practice:

* A query written in capitals or mixed case can return more documents than before, because it now matches
  the same neighbours as the lowercase query. The total count, the facet counts and the number of pages
  include them, while the exact matches keep the top positions.
* A negated word excludes the similar words too: `-common` also removes the documents that only contain a
  similar word.

To get the previous result sizes, put the word in double quotes (`"common"`), or turn the clause off for
the whole installation with `query.boost.fuzzy.min.length=-1` in `fess_config.properties` (a negative
value never adds it).

**On a plain OpenSearch, a word written with accents now finds the page that contains it.** With
`search_engine.type=vanilla` or `aws` (or the deprecated `cloud`), `title`, `content` and `important_content` are
indexed with the accents folded away, but until 15.9 the analyzer used for searching them did not fold, so a query
such as `Grüße` or `toàn văn` missed them. The analyzer is part of the settings of the document index, so an index
created before the upgrade keeps the old one: run Admin > Maintenance > Reindex with "Replace Aliases" checked, which
creates a new document index with the 15.10 settings and copies the documents into it. No re-crawl is needed. The
default search engine type is not affected.

**A document that the extractor takes for a zip bomb is now recorded as a failure URL.** Until 15.9 such a
document was indexed without its text and nothing was recorded (fess#3757). For an `.xlsx` or `.zip` file, the content
that 15.9 indexed is the raw bytes of the file (it starts with `PK`), and a later crawl replaces it only if it reads
the file again: run such a crawl once with "Check Last Modified" of the General screen turned off. The extractor takes
a document for a zip bomb when its extracted text is longer than `maxUncompressionSize` (10,000,000 characters) and
also more than `maxCompressionRatio` times longer than the bytes it was read from. Both are set in
`crawler/extractor+tikaExtractor.xml`. The ratio is 100 (extracted characters per input byte): an ordinary archive or
office document of text, which expands by a factor of a few to a few tens, is indexed, and only a document that
expands by more than that is rejected. Look under Admin > Failure URL for `Suspected zip bomb`. Raise
`maxCompressionRatio` in that file if you have to index a more compressible document, or lower it to be stricter.
From 15.11 the two limits are the `crawler.document.tika.max.compression.ratio` and
`crawler.document.tika.max.uncompression.size` keys of `fess_config.properties`, and the ratio is 2 (see "Upgrading to
15.11" above).

**A document that the search engine rejects during a data store crawl gets a failure URL of its own.** Until 15.9
the data store recorded the failure for the row that happened to send the batch, which need not be the rejected one,
possibly under another data configuration, and a rejection in the last batch of a crawl was recorded for the data
configuration only. Admin > Failure URL now lists each rejected document under its own URL and data configuration.
So that values of a document are not repeated, the description of a rejection, there and in the logs, of web and
file crawls too, shows the reason of the search engine only for `mapper_parsing_exception`,
`strict_dynamic_mapping_exception`, `cluster_block_exception` and a term that is too long, without the preview of
the value. Any other reason is `<omitted>`: a rejection by an ingest pipeline or by the field limit of an index, for
example, shows its status and error types only. URLs and field names can still appear. A subclass of
`IndexingHelper` that uses the protected method `withoutFieldValues`, which 15.9.0 has, no longer compiles, as the
method is removed (fess#4037).

**The text extraction fixes of 15.10 reach an indexed document only when it is crawled again.** What 15.9 or
earlier indexed stays as it is until then:

* a document read by the Tika extractor (an Office file, for example; PDF files are read by another extractor)
  whose declared charset lacks some of its characters, such as Japanese text declared as `ISO-8859-1` in the
  `Content-Type` header, or `㈱` or `①` in a text declared as Shift_JIS or EUC-JP: those characters were indexed as
  `?` or as a substitute (fess-crawler#262);
* an HTML file that is not crawled over HTTP, such as one on a file system or a share: the words of adjacent
  table cells and blocks were joined, and the source of scripts and style sheets became searchable text
  (fess-crawler#263);
* XML, XHTML, RDF and FreeMind documents: the text of adjacent elements was joined into one word, values of the
  XML declaration and of namespace declarations were part of the content, and the text of CDATA sections could
  be lost (fess-crawler#264);
* RSS and Atom feeds: the title and the text of an entry without a link were missing (fess-crawler#265);
* RSS and Atom feeds with a document type declaration (`<!DOCTYPE ...>`): they were indexed with no text
  (fess-crawler#268);
* RTF files without a font table: text before the first paragraph break could be lost (fess-crawler#266);
* a document served as `application/octet-stream`: it was indexed with that `mimetype` and file type instead of
  the ones detected from its content, so it is missing under its file type in the `filetype` facet (fess#4011).

A web or file crawl skips a document that has not changed. With "Check Last Modified" on in the General settings
(the default), a document whose `Last-Modified` header or file time is not later than the indexed `last_modified`,
or whose server answers `304 Not Modified`, is not extracted again, and only its expiration date is extended.
Reindex does not help, because it copies the text that is already stored. To apply the fixes, turn "Check Last
Modified" off, run the crawl of the configurations concerned, and turn it on again; while it is off, every crawl
fetches every page and file again. Alternatively, delete the documents concerned from the index, and the next
crawl fetches them as new ones.

**A re-crawl now removes the document of a page that answers 404 or 410.** Until 15.9 only a 404 answer to the
HEAD request, sent for a document that has a `last_modified`, deleted the indexed document. A 410 (Gone), and a 404
or 410 for a document without `last_modified` (the site sends no `Last-Modified` header), only added a failure URL,
and the document stayed searchable until it expired (fess#3907, fess#3930). Now, with "Check Last Modified" on in
the General settings (the default), a 404 or 410 to the HEAD request or to the GET of an http or https URL deletes
its indexed document and adds no failure URL; a 404 for a URL that is not indexed still adds one, and 401, 403 and
5xx answers delete nothing. The first crawl after the upgrade therefore removes such pages from the results. No
setting keeps them other than turning "Check Last Modified" off, which also makes every crawl fetch every page again.

**A document keeps its language fields when it is updated.** The fields that hold the text of a document for
the analyzer of its language (`content_<lang>`, `important_content_<lang>` and `title_<lang>`, for example
`content_ja`) are left out of `_source`, and until 15.9 the writes that rebuild a document from `_source` lost them:

* a crawl that finds a document unchanged and extends its `expires` (`incremental_crawling=true`, the default,
  when documents expire: `day_for_cleanup` is 0 or more, or the crawl configuration sets a time to live);
* the Content Chunk Vector Indexer job;
* saving a document on Admin > Search list, or `PUT /api/admin/searchlist/doc`;
* clearing the thumbnail of a document whose thumbnail could not be generated.

Such a document was found only through `content`, not through the analyzer of its language; a Japanese query
for a conjugated form, for example, no longer found it. 15.10 copies the fields again on each of these writes,
and on the update scripts of a custom `ScoreBooster`. A document that has already lost them stays as it is
after the upgrade: run Admin > Maintenance > Reindex, which copies them again from `content`, `important_content`
and `title`, or re-crawl it.

A document created on Admin > Search list (or `POST /api/admin/searchlist/doc`) now gets a `lang`, detected from
its text when it is not given, and the language fields, as a document sent to `/api/admin/documents/bulk` does.

The update scripts and Reindex now copy the text into the field of the normalized language tag. A document
indexed before 15.9.0 whose `lang` is `zh_CN`, `pt_BR`, `en_IE` or `ckb_IQ` had its text copied by them into
fields such as `content_zh_CN`, which no analyzer is mapped to and which are kept in `_source`; it now goes to
`content_zh-cn`. A `content_zh_CN` field that exists already is not searched. It stays on the documents that have
it, Reindex included, until they are re-crawled.

**The robots meta tag and the `X-Robots-Tag` header are read directive by directive, and the header now also
applies to documents that are not HTML.** Until 15.9 an HTML page was taken as `noindex`/`nofollow` when the value
merely contained `none`, `noindex` or `nofollow`, so `max-image-preview:none` kept it out of the index and its links
unfollowed, and a rule for another crawler such as `googlebot: noindex` applied to Fess as well (fess#3931). Now the
value is split on commas, each directive is compared as a whole without regard to case (`none` still means
`noindex, nofollow`; `noindex nofollow` without a comma still counts as both on an HTML page), and a value that
starts with a crawler name and a colon is ignored, so such pages are indexed and followed on the next crawl. Each
line of an `X-Robots-Tag` header that a response repeats is read on its own, so a crawler name covers its own line
only; until now the crawler kept the last line alone. A PDF,
Office file or other non-HTML document whose `X-Robots-Tag` asks for `noindex` or `none`, read the same way, is no
longer indexed (fess#3929); a copy indexed before the header appeared is not deleted by the crawl, so remove it
on the System Info > Search page of the admin console if needed. To index such documents anyway, set
`crawler.ignore.robots.tags=true` in `fess_config.properties` (every crawl configuration; it also ignores the
robots meta tag and the header of HTML pages) or `config.ignore.robots.tags=true` in the "Config Parameters" of
one crawl configuration. Every robots meta tag of an HTML page applies and its name is compared without regard to
case (until now only the first `<meta name="robots">` or `ROBOTS` counted), except one inside a `<template>`,
whose content is inert.

**The `last_modified` of an `smb://` document is now the later of the file's last write time and its change time.**
Until 15.9 the SMB client took the last write time alone; since 15.10 (fess-crawler#254) it takes whichever of the two
times the server reports is later, for the HEAD request of a differential crawl and for the fetch alike, and the
document is indexed with that time (`last_modified` and `timestamp`). The `smb1://` client is unchanged.

* Samba 4.23 and later report the inode change time (ctime) of the file as its change time; Samba 4.22 and earlier
  report the modification time (mtime) as the change time, so nothing changes on them. As a write moves the ctime too,
  the ctime is normally not earlier than the mtime, so on Samba 4.23 and later `last_modified` is in practice the
  ctime: a file whose ctime is later than its mtime, for example one copied (also by an SMB client) or restored with
  its original timestamps, or one whose mode was changed with `chmod`, is now indexed with the ctime. A file whose
  mtime was set later than its ctime (a time in the future) keeps its mtime.
* On Windows (NTFS), a change of the metadata alone, such as the ACL or the attributes (a backup tool that clears the
  archive attribute), moves the change time, and now moves `last_modified` too.

With "Check Last Modified" on in the General settings (the default), a differential crawl fetches a file again when the
time of the HEAD response is later than the indexed `last_modified`. **The first differential crawl after the upgrade
therefore fetches again every such file indexed by 15.9 or earlier** (its indexed time is the last write time), and
indexes it with the later time; later crawls skip it until one of the two times moves again. The same one-time refetch
follows when a Samba server is later upgraded from 4.22 or earlier to 4.23 or later.

**A default label that is not offered to a user is no longer pre-selected.** `default_label_values` of
`/api/v2/ui/config` now holds only the values of `label.value` that `label_options` offers to the caller. Until
15.9 all of them were sent as long as any label was offered, so the search page could narrow a search to a label
that the user's permissions, language or virtual host do not show.

**The static files of a theme are revalidated instead of being cached for a day.** Until 15.9 the files under
`/themes/<name>/` were sent with `Cache-Control: public, max-age=86400`, so a browser kept the scripts and
stylesheets of the version it had loaded for up to 24 hours after an upgrade. They are now sent with
`Cache-Control: no-cache` together with `ETag` and `Last-Modified`: the browser asks on every use and gets a
`304 Not Modified` (no body) while the file is unchanged. **A browser that loaded the theme of 15.9.0 still
holds those files under the old rule, so for up to 24 hours after the upgrade it can run the old scripts and
stylesheets of the bundled theme next to the new `index.html`. Reload the page without the cache (Ctrl+F5 /
Shift+reload) once, or wait for the day to pass.** A reverse proxy that caches `/themes/` by itself must
honour `no-cache` for the change to reach its clients.

**The label menu, the label choices of the admin forms and the matching of crawled documents now use every
label type.** Until 15.9 only the first `page.labeltype.max.fetch.size` (1,000) label types were read, so a
label type beyond them was missing from the menu and from the forms, and the documents it should label were
not labelled. The setting now only sizes the pages of the label type list in the admin console. An
installation with more than 1,000 label types sends a larger `/api/v2/ui/config` (about 45 bytes per label
type) and loads all of them on every change of a label type.

**An invalid regular expression is refused when a crawl configuration, a label type or a path mapping is
saved.** The included and excluded URLs and paths of a web or file configuration, the document filters of
both, the paths of a label type and the regular expression and user agent of a path mapping are compiled
when the form is saved (the admin API answers with the same error). Until 15.9 they were stored as typed: the
crawler skipped an invalid include or exclude pattern with a warning in the log, so it had no effect, and
the other fields failed when they were used. A configuration that was saved with such a pattern is not
changed, but cannot be saved again until the pattern is corrected.

**A user whose LDAP groups are not all resolved is not shown documents that carry a deny entry.** With
`ldap.group.filter` set, the nested groups of a directory user are resolved in the background after the
login, and with `ldap.samaccountname.group=true` so is the `sAMAccountName` of the groups. While that runs,
and for the rest of the session when it fails, a document with any deny entry is left out of the results of
that user, because the group it denies may be one of those not resolved. Until 15.9 such a document was
returned. The log names the user and the cause of a failed resolution; the user sees the documents again
after logging in once the directory answers the group searches.

**`ldap.samaccountname.group=true` also applies when `ldap.group.filter` is blank.** Until 15.9 the
`sAMAccountName` of the groups was then never looked up, so documents allowed only to such a name were
missing and documents that deny it were returned. A lookup that fails, for example because the account of
`ldap.admin.security.principal` cannot bind or search, was only logged until 15.9; it is now a failed
resolution as described above. A group whose entry has no `sAMAccountName` is not a failure.

**A directory search that ends with an error is a failed search.** When the directory stops a search at a size
limit, a time limit or another error after it has sent some entries, Fess now fails the search. Until 15.9 the
entries received so far were used as the whole answer. A user whose nested groups exceed such a limit, for
example the page size of Active Directory, is therefore treated as one whose nested groups are not resolved
(above) instead of silently holding only part of them. Narrow `ldap.group.filter`, or raise the limit that was
reached: one set on the directory, or `ldap.search.time.limit`, which Fess sends with each search. When it is
the lookup of the user's own entry that ends this way, the login fails with an error, as it does when the
directory does not answer; until 15.9 the user was logged in without any group.

**A permission entry written with full-width characters is refused.** On the permission field of the admin
screens and the admin API, `（deny）{user}name` or `(deny)｛user｝name` (full-width parentheses or braces, as a
Japanese keyboard types them) is rejected with a message asking for the half-width spelling, such as
`(deny){user}name`. Until 15.9 such an entry was stored as a plain value that matches nobody, or dropped, so a
deny that was meant to hide a document had no effect. The name after the marker is not changed, so a role
named in Japanese or with full-width letters is still accepted.

**A permission entry that starts with an invisible character is refused.** On the permission field of the
admin screens and the admin API, an entry that has a zero-width space, a byte order mark or a control
character where the `(allow)` / `(deny)` prefix or the name starts, such as `(deny)<U+200B>{user}name`, is
rejected with a message asking to delete the character. Such a character is usually pasted in with the text.
Until now such an entry was saved without a word, as a plain value that matches nobody, or dropped, so a deny
that was meant to hide a document had no effect. A character of this kind inside a name, or at its end, is not
refused.

**A no-break space in a permission entry counts as a space.** On the permission field of the admin screens and
the admin API, a no-break space (U+00A0, U+2007 or U+202F) is now treated like an ordinary space: it is removed
at the start and the end of an entry, and `<U+00A0>{role}name` or `(deny)<U+00A0>{user}name` is rejected with the
same message as ` {role}name` or `(deny) {user}name`. Until now an entry that started or ended with a no-break
space was saved with it and matched nobody, so `<U+00A0>(deny){user}name` had no effect. A
configuration that was saved with an entry such as `<U+00A0>{role}name` is not changed, but cannot be saved again
until the space is deleted. A `POST` of a crawl configuration through the admin API whose `permissions` holds only
such spaces gets `{role}guest`, as a blank one does.

**An admin user edit form that is out of date is refused.** The edit form of a user now carries the version of
the stored user. If the user was changed after the form was shown (by another administrator, by the user, or
by the deletion of a role or group the user had), saving the form shows "The user was changed by someone else.
Reload it and try again." and writes nothing. Until 15.9 the form was saved over the change. A script that
drives the admin screens with a saved form has to load the user again before it saves. The admin API
(`PUT /api/admin/user/setting`) compares the `version_no` of its body in the same way and refuses a stale one
with the same message (HTTP 400, `status` 1) before anything is written, so a client has to send the
`version_no` it has just read from `GET /api/admin/user/setting/{id}` (or the list) and read the user again
after a refusal. The version also changes when Fess itself writes the user (a login that upgrades the password
hash, ending the other sessions of the user when a passkey is removed, a password change), so a client that
reads a user and waits across such a write is refused as well. Until 15.9 the API applied a body with any `version_no`; it only refused a write that
collides with another one at the same moment.

**The other admin APIs refuse a stale `version_no` too.** `PUT /api/admin/<name>/setting` now compares the
`version_no` of its body with the stored one and refuses a stale one with "The setting was changed by someone
else. Reload it and try again." (HTTP 400, `status` 1) before anything is written. It covers `accesstoken`,
`badword`, `boostdoc`, `dataconfig`, `duplicatehost`, `elevateword`, `fileauth`, `fileconfig`, `group`,
`keymatch`, `labeltype`, `pathmap`, `relatedcontent`, `relatedquery`, `reqheader`, `role`, `scheduler`,
`webauth` and `webconfig`. Until 15.9 `version_no` was required but never compared (and the API returned `-1`
for it), so a script that sent a constant has to send the `version_no` it has just read from
`GET /api/admin/<name>/setting/{id}` (or the list) and read the setting again after a refusal. The write is also
refused with the same response when the setting is changed between the check and the write, so of several
requests sent at the same time with the same `version_no` only one is applied. The admin screens of these settings
do not compare it, but a save that collides with another change of the same setting at the same moment now shows
the same message and writes nothing, instead of overwriting it. The APIs that have no `version_no` (for example
`general`, `theme`, `dict`) and `tagtype` (which has its own `seq_no` check) are unchanged.

**The `message` of a v2 API refusal is written in the language of the request.** A `400 invalid_request` for a
search parameter (`start`, `num`, a facet size, a parameter that is too long or has too many values), a start
beyond the result window and a refusal of the tag API now carry a `message` in the language that `Accept-Language`
names. These and the other refusals that were already translated (an invalid sort, for one) are written in English
for a request without `Accept-Language`, whatever the default locale of the server. `error.code` and the HTTP
status do not depend on the language; a client that compared the text of `message` has to branch on `error.code`
instead.

**A user who is already signed in no longer gets the login form.** `GET /login/` now redirects the user to the
page a login would lead to: the dashboard for an administrator, the first admin screen the roles allow for a user
with some admin role, the search page for anyone else. An anonymous visitor still gets the form. To sign in as
another account, sign out first. The same applies where `/login/` was the landing page of a blocked cross-site
`/logout/` (fess#3815): the session still stays, and the browser now ends on the page above.

**While the search engine cannot be reached, Fess answers `503 Service Unavailable` instead of `500`.** A console
screen that reads the engine ends with the theme's 503 page (a client that does not take HTML gets
`Service Unavailable.`), as the v2 API already did with `503 service_unavailable`. A login attempt shows the
form again with a message instead of a system error, and it is not counted as a failed login or against the
rate limit. A monitor that treated `500` from these pages as "engine down" has to accept `503`.
Like the v2 API's, the 503 of these pages carries `Retry-After: 5`.
A password login through the v2 API that fails this way no longer uses up the per-address allowance either;
until 15.9 retries during an outage could keep the address refused with `429` for
`theme.api.login.lockout.seconds` after the engine was back. The passkey login, new in 15.10, gives its slot of
that allowance back too. With a directory configured, a password login with a name that may go to it still counts
against the allowance, on the form and on the v2 API.

**Fess now stops the processes of its running jobs when it is shut down.** The crawler, the Suggest Indexer, the
thumbnail generator, the chunk vector indexer and a Python job run in processes of their own. Until 15.9 stopping
Fess did not stop them: after a `SIGTERM` to the Fess process, a running crawler kept crawling. Fess now kills the
processes that are still running before it exits, as stopping the job does, so a crawl cut off this way does not
finish and has to be started again. As before, the shutdown does not complete the job log of such a run. To let the
processes run on, set `job.stop.processes.on.shutdown=false` in `fess_config.properties`. The setting cannot keep
them running where whatever stops Fess ends them too, as the systemd unit of the deb and rpm packages and stopping a
container do.

**A job log left as running is marked as failed after about 10 minutes.** A running job now updates its job log
every minute (until 15.9: every hour), and every instance checks the logs when it starts and then every minute: a
running log that was not updated for 10 minutes gets the status `fail` with the result `No response from Job.`, on
whichever instance the job ran. Until 15.9 only the Log Purger job did this, once a day, after 2 hours without an
update. An instance with `scheduler.target.name` set no longer deletes the running logs of that name when it starts;
they are kept and marked as failed in the same way. Where an instance loses the search engine for 10 minutes while
the others do not, its running jobs are shown as failed until they update their logs again. While instances of 15.9
and 15.10 run against the same indices, a job running on a 15.9 instance is shown as failed between its hourly
updates. Marking a log does not stop any process.

**Fess creates a new index, `fess_user.passkey`, when it starts.** Passkey (WebAuthn) login for local
users is new in 15.10 (fess#3795) and is off by default, but the index is created and used whether or not it is
on: deleting a user, creating or renaming one, and opening a user's details on the admin screen all
query it. Where Fess is not allowed to create indices, create `fess_user.passkey` (with the configured
`index.user.index` prefix in place of `fess_user`) from `fess_indices/fess_user.passkey.json` and
`fess_indices/fess_user.passkey/passkey.json` before upgrading. The index does not join the
`fess_user` alias, so passkeys are not in the `fess_user.bulk` backup: after a restore, users register
their passkeys again.

To turn passkeys on, set the four new keys in `fess_config.properties`:

```
passkey.enabled=true
passkey.rp.id=example.com
passkey.rp.name=Fess
passkey.origins=https://fess.example.com
```

`passkey.rp.id` is the domain every passkey is bound to. Changing it later makes every registered
passkey unusable, so choose it once. `passkey.origins` lists, comma-separated, the exact origins
users open Fess at; a ceremony from any other origin is rejected, and the first such origin is logged
as a warning. Passkeys stay off, with a warning, while `passkey.rp.id` or `passkey.origins` is empty.

The challenge of a passkey ceremony is kept in the HTTP session, so behind a load balancer the
nodes must share sessions (`FESS_SESSION_STORE=opensearch`) or the balancer must pin each session
to one node. Only a user of the `fess_user` index can register a passkey, and only after entering the
local password again; a local user whose name and password are also accepted by the directory
(LDAP) cannot register one, since the password check cannot tell which account it verified.

Removing a passkey, by the user or by an administrator, ends the other login sessions of that user
the way a password change does: the sessions end when they next check the user index, within
`password.changed.check.interval` seconds (default 60).

**The password hash refuses a password longer than the algorithm reads.** BCrypt (`app.password.algorithm`,
the only built-in algorithm) takes into account only the first 72 bytes of a password in UTF-8, so a longer one
accepts any ending. The screens and the API already refuse to set such a password in 15.10; now hashing it refuses
it too (`IllegalArgumentException`), so no other code path can store one. The limit belongs to the algorithm,
while `password.max.length` (default 100 characters) is unchanged. The algorithm is now a component: the id in
`{id}` and in `app.password.algorithm` is resolved as the DI component `<id>PasswordEncoder`
(`bcryptPasswordEncoder` is registered by Fess), so a plugin can supply another one, with its own limit if it has
one. If `app.password.algorithm` names an id with no such component (for example the plugin jar was
removed), Fess still starts and users with a stored hash of another id still log in, but setting any password
fails at the first password hash with a message naming `app.password.algorithm`. Code outside this repository
that extended `PasswordHashHelper` must adapt: the public constants `BCRYPT_PREFIX` and `BCRYPT_MAX_PASSWORD_BYTES`
and the protected members `getEncoders`, `ID_BCRYPT`, `parseBcryptCost`, `resolveBcryptCost` and
`getDummyBcryptHash` are removed (BCrypt specifics moved to `BcryptPasswordEncoder`, which has
`MAX_PASSWORD_BYTES`, and to the `PasswordEncoder` interface), and the inner `PasswordEncoder` interface is now
the public `org.codelibs.fess.crypto.password.PasswordEncoder`. **An account whose password was set longer than 72 bytes keeps logging in:** BCrypt has been the hash since
15.6.0 and the password field accepted up to 100 characters with no byte rule until 15.10, so passwords longer
than 72 bytes exist. Verifying a password never applies the limit, only the first 72 bytes are compared, and the
stored hash is not upgraded to a newer cost while the password stays that long.
A password that long whose stored hash is a legacy one (the unsalted SHA-256, SHA-512 or MD5 hex digest of
`app.digest.algorithm`) also keeps that hash instead of moving to BCrypt at login, since BCrypt would refuse it;
the warning about an insecure legacy MD5 hash is still written at each login until the user sets a new password.
Set a new password (at most 72 bytes) to get the full protection. A fresh installation whose
`index.user.initial_password` is longer than 72 bytes fails to start before it creates the user index, with a
message naming the property; an installation whose `admin` user already exists only logs a warning.

**A password typed on a screen is no longer trimmed.** Until 15.9 the login form, the change-password form and the
admin user form removed the spaces at the start and the end of the password, while the JSON login
(`POST /api/v2/auth/login`) and the admin API did not, so a password such as `" lead and trail "` created through the
API logged in through JSON but not through the form. Every entrance now takes the password as typed (the password
fields of the crawl authentication screens and the SPNEGO pre-authentication password of the general settings too).
A password that was saved from a screen with such spaces is stored without them, so its owner now has to type it
without them at login; before, the form removed them.

**The new-password form now carries a transaction token.** The page that a login with a password from
`password.invalid.admin.passwords` leads to posts to `/login/changePassword`, which now refuses a post without the
token of that page, the way the login form does. A browser is not affected. A script that posts the form must
first read the token (`lastaflute.action.TRANSACTION_TOKEN`) from the page and send it back; `POST
/api/v2/auth/password` is unchanged.

**The view role of the backup screen downloads only the files without credentials.** A user with
`admin-backup-view` but not `admin-backup` now gets only `fess.json`, `doc.json` and the log exports (`*.ndjson`);
the list of the screen shows only those. `system.properties` (the SSO client secrets and the storage keys),
`fess_config.bulk` and `fess_basic_config.bulk` (the API access tokens), `fess_user.bulk` (the password hashes) and
any index added to `index.backup.targets` need `admin-backup` or an administrator role; a request for one of them
with the view role is redirected to the top page and recorded as `ACCESS_DENIED`. A user who takes the backups
needs `admin-backup`.

**A login session of a local user ends when the roles or the groups of the user are changed.** Until 15.9 a session
kept the roles and the groups it was opened with, so removing a role from a user (or deleting the role) did not take
the permission away until the user logged in again. Now the session checks the stored user the way it checks a
password change (see the passkey note above): when the roles or the groups of the user document differ from the
ones the session was opened with, whoever changed them (the user edit screen, `PUT /api/admin/user/setting`, or
the deletion of a role or a group that the user had), the session ends within `password.changed.check.interval`
seconds (default 60) and the user logs in again. The same setting paces the check of the roles and the groups as
well as the one of the password; its name mentions only the password. The audit log records it as `SESSION_END` with
`reason=permissions_changed`. A session of a user that is not a local user (LDAP, SAML, SPNEGO, OpenID Connect,
Microsoft Entra ID) takes its roles from the directory or the identity provider at login and is not ended.

**The details page of an access token shows the token only to a user who may edit the access tokens.** A user
with `admin-accesstoken-view` but not `admin-accesstoken` sees the name, the permissions, the parameter name and the
expiry of a token, but not the token, and the page source no longer carries it. Give `admin-accesstoken` to a user
who needs to copy a token.

**A crawl configuration created through the admin API without a permission gets `{role}guest`.** The create screens
of the web, file and data store configurations prefill the permission field with
`role.search.default.display.permissions` (`{role}guest`), but `POST /api/admin/webconfig/setting`,
`/api/admin/fileconfig/setting` and `/api/admin/dataconfig/setting` took a missing or empty `permissions` as no
permission, so the crawled documents were visible to nobody, administrators included. Now a `POST` whose
`permissions` is missing or blank (only blank lines) stores `{role}guest`, and a permission in the request is kept as
is. A `PUT` stores what it carries, like the edit screens: a `PUT` that omits `permissions` keeps the permission of
the stored setting (until 15.9 it cleared it), and any other value is stored as sent, so the body of a `GET` (whose
`permissions` is empty for a setting without one) can be sent back unchanged. A data store setting whose ACL-synchronizing connector must not
carry the guest role (the permission of the setting is added to the roles the connector computes, so `{role}guest` would
make the documents visible to anonymous users) is saved without a permission by a `PUT` that sends `permissions` empty
(a `POST` always gets the default). Settings already saved with no permission are not changed.

**The permissions of an elevate word no longer accept a `(deny)` entry.** Suggest offers an elevate word to every
role in its permissions and has no way to hide it from a denied user, so until 15.9 a `(deny)` entry was stored but
the denied user was still offered the word. The elevate word screen and `POST`/`PUT /api/admin/elevateword/setting`
now refuse such an entry with a message, and a CSV upload skips a row that has one and logs a WARN naming the word
(the other rows are imported). An elevate word saved earlier with a `(deny)` entry is kept and behaves as before;
remove the entry (or limit the allowed roles instead) before you edit it again.

**BCrypt hashes written by other systems verify.** A stored `{bcrypt}` hash with the `$2b$` prefix (Python's bcrypt and many other systems) or the `$2y$` prefix (PHP, `htpasswd -B`) now verifies like a `$2a$` one; before, the login of such a user always failed. New hashes are still written as `$2a$`, and an imported hash is re-hashed at login only when its cost is below `app.password.bcrypt.cost`, as before.

**New setting `authentication.local.username.policy` (default `preserved`) to refuse local user names that differ
only in case or width.** Fess compares local user names exactly as typed, as it did in 15.9.0: `Alice`, `alice`
and `ＡＬＩＣＥ` (full-width letters) are three users, each with its own login. Set the key in `fess_config.properties`
to `mapped` to refuse such a name when a local user is created or renamed on the admin screen or through the admin API.
The names are compared after the full-width and half-width forms (such as half-width katakana) and the
ideographic space are replaced by their decomposition mapping, the case is lowered with the root locale, and
the result is put in Unicode normalization form C, as RFC 8265 `UsernameCaseMapped` does. A new
or renamed user is refused when its mapped name is the mapped name of another user, or of an entry of
`authentication.admin.users` without being that entry as written: `Admin` counts as an administrator when
`authentication.admin.users.ignore.case` is on, or `auto` with LDAP. So `admin` can still be created (again) while
`Admin`, `ADMIN` and the full-width spelling are refused. An unknown value is treated as `preserved` and logged once as a warning.

`mapped` only applies this comparison mapping (width, case, normalization) to refuse a collision when a user is
created or renamed. It does not enforce the character rules of the RFC 8265 profile: a name with spaces, symbols or
control characters is still accepted, and only the start-up warning lists the stored names that contain
whitespace or control characters. It does not change login, which still looks a user up by the name exactly as typed,
the user ID, the stored name, the permission strings made from a name (`{user}Alice` and `{user}alice` in a role
filter or a document's permissions) or the documents already indexed. A user that is saved under the name it already
has is never refused, so users that collide today stay editable, and Fess lists up to 20 such groups in one warning
at start.

The check runs where a user is created or renamed on the admin screen or through the admin API. It is bypassed by
a backup restore, by the initial `admin` load at first start, and by any direct write to the user index. Two
administrators creating `Alice` and `alice` at the same moment can both succeed, since no mapped name is stored to
enforce uniqueness. Folding names at login and in permissions would need a migration of the stored users, roles and
indexed documents, and is not part of this setting.

**The suggest candidates made from documents change.** Fess 15.10 uses fess-suggest 15.10, which adds a
candidate for each run of adjacent nouns that the Japanese analyzer finds in a document (`新型コロナ`, `健康診断`;
fess-suggest#107), and no longer makes a candidate of a meaningless fragment (fess-suggest#108): a word made only
of the small tsu and the long vowel mark (`ッ`, `ー`), a word without a letter or a digit, the inflected form of an
adjective that is not a word (`なかっ`, `大き`), and, in a document whose language is `ja` or not set, a single ASCII
letter or digit or a single hiragana or katakana. Nothing has to be done at the upgrade: the suggest index made by 15.9 is served as it is until the
Suggest Indexer job runs (every day at 12:00, `0 12 * * *`, unless its schedule was changed; it can also be started
from the Scheduler screen). The job builds a new suggest index with the new candidates and switches to it. It
stores the bad words and the elevate words into the new index from their settings, as before, so they carry over
and no purge is needed.

The new behaviour is controlled by system properties that fess-suggest reads. To get the candidates of 15.9 back,
set all three of them:

```
-Dfess.suggest.compound.enabled=false -Dfess.suggest.fragment.filter.enabled=false -Dfess.suggest.fragment.inflection.enabled=false
```

`fess.suggest.fragment.inflection.enabled` does not depend on `fess.suggest.fragment.filter.enabled`, so the
inflected forms stay excluded unless it is set too. Add the options to `FESS_JAVA_OPTS` (for a package installation,
in the environment file, `/etc/default/fess` or `/etc/sysconfig/fess` for rpm), restart Fess, and run the Suggest
Indexer job. The web application reads them when it adds the words of the search logs, and the Suggest Indexer, a
separate process, reads them when it builds the index; since 15.10 Fess passes every `-Dfess.suggest.*` option of
the web application on to that process, as it does for `-Dfess.config.*` and `-Dfess.system.*`.
