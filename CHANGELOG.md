# Changelog

All notable changes to PackMerger are documented here. The format is loosely
based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the
project follows [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed
- **A broken JSON file in a higher-priority pack no longer loses to a lower pack.** In a mergeable
  path (lang, models, blockstates, …) a higher-priority file that is not valid JSON was replaced by
  the lower packs' merged JSON after the merge, while `/pm inspect` named the higher pack as the
  winner. It now wins whole, as the docs say, and shows up in `/pm conflicts`. The warning says the
  file is malformed and that it replaces the lower-priority versions. A valid file above it merges
  again from there, without the content below the malformed layer, and a second warning says so.
- **Duplicate conditions written with keys in another order are recognised.** Blockstate multipart
  `when` clauses, model override predicates (now at every depth) and item-definition select values
  compare by content, not key order, so the higher-priority pack wins instead of both copies being
  kept (stacked multipart models, or select cases the client rejects as duplicates).
- **Blockstate multipart collisions are reported.** When two packs give the same `when` a different
  `apply`, the dropped lower-priority case is now a warning that names both packs, like model
  CustomModelData collisions.

## [1.4.4] - 2026-12-18

### Fixed
- **Minecraft 26.4 and 26.4.1 are in the pack-format registry** (format 104, read from both server jars).
  Until now the drift check was skipped on 26.4 servers, and a generated `pack.mcmeta` declared
  26.3's format 97.
- **A Minecraft version PackMerger does not know yet is no longer handled silently.** The console
  shows a warning on startup with the format that will be used instead and what to do about it.
- A later drop such as 26.10 is no longer mistaken for 26.1 when its pack format is looked up.

### Changed
- Gradle wrapper 9.9.3.

## [1.4.3] - 2026-11-19

### Changed
- Dependency updates: Gradle wrapper 9.9.1, minio 9.0.4, gson 2.15.0, JUnit 6.1.3, Shadow plugin 9.6.1.
- CI: `actions/setup-java` v6.

## [1.4.2] - 2026-11-02

Fixes found by running the plugin end-to-end on a real Paper 26.2 server (bots via the
plugwright suite, a manual smoke test, and real Modrinth datapacks).

### Fixed
- **A removed datapack's resource pack was sent forever.** When a merge found no resource
  pack at all any more (e.g. the last datapack with assets was removed or disabled), the
  previous pack stayed live: joining players still had to download it (and were kicked
  for declining it with the zero-config defaults), and it was re-published on every
  start. Now the pack is withdrawn: the output is deleted, nobody is sent it, online
  players drop it, and a decline report for it no longer kicks. Players online meanwhile
  get the next pack as soon as one is merged.
- **False `[validation-error] … corrupt zip` while a datapack zip is being uploaded.** A
  scan that ran while the file was still being written (FTP, panel file manager) warned
  about a broken datapack. A zip that cannot be read yet and was modified in the last
  60 s is now reported as "waiting for the upload to finish" (debug log only), the same
  rule the staging step already used; the finished file is read on the next change.
- **`/pm scan` could report an older scan.** A scan requested while another one ran (e.g.
  right after a world loaded) got that earlier scan's result, which could miss the
  datapack just added; `/pm scan refresh` lost its forced lookup the same way, and
  `/pm rebuild` could merge before the rescan. Such a request is now answered by the next
  scan, which starts after it.
- **Windows: pack folders could not be renamed or moved while the server ran.** The file
  watcher kept a handle open on every folder below `packs/` and below the datapack
  folders ("Permission denied"). On Windows it now watches the folder tree with one
  registration; other systems are unchanged.
- **Build: a version bump kept the old version in `plugin.yml`** when the build was not
  clean (`processResources` stayed up to date). The version is now a task input.

### Added
- `upload.self-host.bind` (default `""` = all interfaces, as before): the address the
  built-in HTTP server listens on, e.g. `127.0.0.1` behind a reverse proxy on the same
  machine. The local reachability check uses it; a change applies on `/pm reload`.

### Tests
- New e2e spec `embedded-datapacks.spec.ts` (hybrid, resource-pack subfolder, nested zip and
  data-only datapacks, runtime add/change/remove, a half-written zip, a datapack in
  another world's folder, `/pm scan|sources|conflicts|rebuild|status`, per-player URL
  with a LAN address, SHA-1 of the served pack, kick on decline with the zero-config
  defaults, pack withdrawal). The e2e server listens on localhost only, and its Minecraft
  version can be chosen with `-Pe2eMcVersion=26.2`.

## [1.4.1] - 2026-11-01

Fixes the zero-config self-host setup that locked every player out on a real server:
with nothing configured the pack URL was `http://localhost:<port>/pack`, every download
failed and forced download kicked each player.

### Fixed
- **Pack URL per player.** Root cause: with `public-url`, `public-host` and `server-ip`
  empty and the (opt-in) public IP lookup off, the only host left was the wildcard bind
  address, advertised as `localhost`. Now, when neither `upload.self-host.public-url` nor
  `public-host` is set and no proxy is detected, each player is sent
  `http://<address they joined with>:<port>/pack` (`Player#getVirtualHost()`: the LAN IP,
  public IP or domain typed in the server list; IPv6 bracketed; validated strictly). The
  pack bytes, SHA-1 and pack UUID stay the same for everyone. Explicit `public-url` /
  `public-host` still win; behind Velocity/BungeeCord (`spigot.yml settings.bungeecord`,
  `paper-global.yml proxies.velocity.enabled`), with `proxies.proxy-protocol` or
  `distribution.proxy-notify` the fixed URL is used as before. In per-player mode a
  non-routable fallback host no longer warns or triggers `upload.fallback`.
- **No loopback URL for remote players.** A URL pointing at `localhost`, `127.x`, `::1`
  or `0.0.0.0` is never sent to a player who is not connecting from the server machine;
  the player gets no pack (and is not kicked) and admins get one warning naming the
  settings to fix.
- **A hosting problem no longer locks everyone out.** When downloads fail for good for 3
  different players with no successful load in between, failed downloads stop kicking,
  admins get one clear warning (port closed in the firewall / not forwarded, how to fix)
  and it is shown on admin join; enforcement resumes after the next successful load.
  Declining the pack still kicks.

### Changed
- Startup log line `Pack URL mode: per-player: http://<server address the player joined
  with>:<port>/pack ...` or `Pack URL mode: fixed URL <url> (from ...)`, with the hint
  that TCP `<port>` must be open in the server machine's firewall (LAN players too) and
  forwarded for internet players. `/pm status` shows the URL mode.

## [1.4.0] - 2026-11-01

First release of the fork **desquerteur/PackMerger** (based on pcxgg/PackMerger 1.3.0,
MIT). Datapack resource packs: the resource packs that belong to the server's datapacks
are found, merged and sent to players automatically. Zero configuration: drop resource
packs into `plugins/PackMerger/packs/` and datapacks into the world's `datapacks/`
folder, and every player has to download the merged pack.

### Changed
- **Forced download by default** (new installs): `distribution.required: true` and
  `distribution.enforce-required.enabled: true`. A player who declines is kicked, and so
  is a player whose download still fails after the retries; `INVALID_URL` and
  `FAILED_RELOAD` never kick. Existing configs keep their values (a key missing from a
  config older than config-version 8 keeps the old default), and PackMerger logs one
  startup line naming the two settings when the pack is not forced.
- **Modrinth resource packs are downloaded without approval by default**
  (`datapacks.external.modrinth.auto-approve: true` for new installs); HTTPS, the host
  allowlist, the size cap and SHA-512/SHA-1/size verification still apply to every file.
  Set `auto-approve: false` to approve each file with `/pm sources approve`.
- **Update check reads this fork's GitHub releases**
  (`https://api.github.com/repos/desquerteur/PackMerger/releases/latest`; drafts,
  pre-releases and `dev-*` builds are ignored), so the server never suggests "updating"
  to the upstream build. The old upstream default URL in existing configs is replaced
  automatically; a custom URL (GitHub release JSON or the `versions.json` manifest
  format) is kept.
- The startup merge always runs again (as before 1.4.0's input skipping), so Bedrock
  conversion, `merge.output-copy-to` and `PackMergeStartedEvent` / `PackMergedEvent`
  happen on every start; Bedrock and `output-copy-to` settings are part of the merge
  inputs fingerprint.
- `datapacks.position: bottom` puts datapack packs below server-specific `additional`
  packs too, as the config comment always said.
- `plugin.yml`: authors `PCX Network, desquerteur`, website points to the fork; Modrinth
  and GitHub requests identify as `desquerteur/PackMerger/<version>`.

### Added
- **Datapack resource-pack discovery** (`datapacks:`, on by default): the level's
  `datapacks/` folder, the `datapacks/` folder of every loaded world and
  `datapacks.extra-folders` are scanned on startup, on `/pm scan`, when a datapack
  file changes (`datapacks.watch`), when worlds load/unload and after
  `/minecraft:reload` / `/datapack enable|disable`. Assets next to `data/`, a resource
  pack folder or zip inside the datapack, and resource packs put into `datapacks/` are
  staged into `packs/.datapack-packs/dp-<name>.zip` and merged like plugin packs. Only
  `assets/`, `pack.png` and a resource-pack `pack.mcmeta` are copied — a datapack's
  `data/` never reaches the resource pack; hybrid packs get a `pack.mcmeta` for the
  running Minecraft version. Data-only datapacks are normal and only listed.
- **`datapacks.position`** (`bottom`|`top`, default `bottom`): where datapack packs not
  listed in `priority:` go.
- **External resource packs from Modrinth** (`datapacks.external.modrinth`, on by
  default): datapack zips are looked up by SHA-1; resource packs the author declared
  (same-version `required-resource-pack` files, `required` dependencies on resource-pack
  projects) are downloaded (`auto-approve: true`, the default) or, with
  `auto-approve: false`, wait until an admin runs `/pm sources approve <id>` (or the
  project ID is in `trusted-projects`). Approvals bind to the file's SHA-512 and are
  stored in `external-sources.json`. Downloads are HTTPS-only, allowed-host-checked on every
  redirect, size-capped, time-limited and verified (SHA-512, SHA-1, size). Privacy: the
  datapacks' SHA-1 hashes are sent to `api.modrinth.com`; set `enabled: false` to stop it.
- **Commands**: `/pm scan [refresh]`, `/pm sources [datapacks|pending]`,
  `/pm sources info|approve|reject <id>`, `/pm conflicts [pack]`, `/pm rebuild`;
  `/pm status` shows a `Datapacks:` line and pending approvals. New permission
  `packmerger.sources.approve` (default op). Admins get a join notice when external
  packs wait for approval.
- **`/pm conflicts`** lists only real conflicts: byte-identical copies and cleanly merged
  JSON are left out (provenance records gain optional `identical` / `warned` flags;
  older sidecars still load). After a merge where a datapack pack lost files, one
  `[DATAPACK] [conflicts]` line is logged.
- **Skip unchanged merges**: automatic merges (watchers, rescans, API changes) are
  skipped when the merge inputs (`output/<name>.inputs`) and the live pack are
  unchanged. `/pm merge`, `/pm reload`, `/pm fetch`, `/pm rebuild`, the startup merge
  and the API's `triggerMerge()` always merge.
- `[DATAPACK]` log tag with fixed sub-categories (`[discovered]`, `[no-assets]`,
  `[missing-dependency]`, `[unsupported]`, `[pending-approval]`, `[download-error]`,
  `[validation-error]`, `[conflicts]`).

### Security
- Datapack resource packs are bounded in memory before they reach the merge: a
  `.json`/`.mcmeta` file over 4 MiB is skipped, all staged datapack packs together may
  hold 64 MiB of JSON, and `datapacks.limits.max-uncompressed-mb` caps them together, so
  a crafted datapack cannot make the merge run out of memory.
- A datapack resource pack's `pack.mcmeta` loses its `filter` section (and every key but
  `pack`, `overlays`, `language`), so a datapack cannot hide vanilla assets for all players.
- `trusted-projects` matches Modrinth project IDs exactly; slugs (which can be renamed
  and taken over) are ignored with a warning.
- Modrinth responses are read with a deadline covering the body (a half-open connection
  can no longer hang a scan), each scan has a 2-minute request time budget, and after a
  rate limit (`429`, low `X-Ratelimit-Remaining`) or a failed lookup no automatic scan asks
  again before Modrinth's reset time / 5 minutes.
- Hashes from Modrinth are validated when parsed (not 40/128 hex digits → ignored), and
  one unreadable entry in `external-sources.json` no longer discards every decision.
- Concurrent downloads of the same file (an approval during a scan) are serialised;
  stale `.part` downloads and `pm-nested-*.zip` temp files are cleaned up.
- Folder datapacks: NTFS junctions and other links that resolve outside the pack are not
  followed.
- `/pm sources approve|reject` is refused from command blocks, non-player entities and
  `/execute as` (players with `packmerger.sources.approve`, the console and RCON only).

### Fixed
- The `pack.mcmeta` generated when no merged pack has one used `pack_format 46`
  (1.21.4); it now uses the running server's format (`min_format`/`max_format` as well
  for 1.21.9+ clients), or the newest known format for a server newer than this build.
- A slow or unreachable Modrinth no longer blocks the server thread on `/stop` or a
  merge: the network part of a datapack scan holds no lock, the startup merge waits only
  for the local scan (cached results), and watchers are never started after the plugin
  is disabled. The Modrinth HTTP client is closed on `/pm reload` and disable.
- Datapack inspection results cached in `cache/datapacks/state.json` are discarded when
  `datapacks.limits` or the plugin version change, and over-limit results are never
  cached (raising a limit takes effect on `/pm reload`).
- A folder inside a datapack counts as its resource pack only if it has `assets/` and no
  `data/` of its own (a bundled sub-datapack no longer hides the real `resourcepack/`).
- A copy of a datapack in a folder the server does not load no longer takes the plain
  `dp-<name>` alias from the copy in the level folder.
- When the first server tick comes later than 10 s, the datapack scan runs again once the
  real world snapshot arrives (disabled datapacks and other worlds are seen).
- The `.inputs` sidecar is deleted before a merge is committed, so a failed write can no
  longer leave a stale fingerprint that skips a needed merge.
- Scan bookkeeping is kept under one lock (no lost rescan, no empty report for a
  concurrent `/pm scan`).
- Staged hybrid datapack packs get a `pack.mcmeta` (newest known format) on a Minecraft
  version newer than this build, like the merged pack.

### Config
- **config-version 8.** New defaults: `distribution.required: true`,
  `distribution.enforce-required.enabled: true`,
  `datapacks.external.modrinth.auto-approve: true`, `update-check.url` → this fork's GitHub
  releases. Existing configs are never rewritten.
- **config-version 7.** New `datapacks:` section (see config.yml). Every new key has its
  default in code, so existing configs keep working unchanged and get the feature
  enabled; no rewrite of `config.yml` happens.

## [1.3.0] - 2026-10-13

Delivery reliability: every player gets the pack, every time, and the pack that is
advertised is always the pack that is served. Self-hosting works out of the box, and
tells you exactly what to fix when it can't.
Plugin packs are discovered from many more plugins and re-merged when a plugin
rebuilds its pack, and colliding item definitions, models and overlays are merged
the way the client actually reads them.

### Added
- **Self-heal resend**: `FAILED_DOWNLOAD` or `DISCARDED` triggers a resend after `distribution.retry.delay-ticks` (default 40), at most `distribution.retry.max-attempts` (default 3) times per session. `INVALID_URL` and `FAILED_RELOAD` are not retried; a specific diagnosis is logged instead.
- **`distribution.enforce-required`** (default off): with `required: true`, kick players who decline the pack, or whose download still fails after the retries, with a configurable MiniMessage `kick-message`.
- **`distribution.skip-bedrock-players`** (default `true`): Floodgate (Bedrock) players are not sent the Java pack. Detected through the Floodgate API when Floodgate is installed.
- **Reachability verification** (`upload.self-host.verify`, default `true`): after every upload the first KiB of the pack is fetched from `127.0.0.1:<port>` and from the advertised URL and compared byte for byte (the latter catches closed ports, missing NAT hairpinning and misrouted proxies). It runs off the main thread, and the new pack is only served at `/pack` once it is published (the check uses a one-off `?pm-verify=` token), so the advertised SHA-1 always matches what `/pack` serves. Failures are logged, sent to online admins and shown in `/pm status`.
- **`upload.fallback`** (default `[]`): providers to publish through, in order, when `upload.provider` fails to upload or (self-host) fails verification or has a non-routable auto host, e.g. `["s3"]`. If nothing better works, a self-host URL that failed its check is still used rather than sending no pack.
- **`upload.self-host.public-host`**: host name or IP for the auto-built URL.
- **`upload.self-host.detect-public-ip`** (default `false`) and `public-ip-services`: opt-in lookup of the server's public IP. This contacts a third party (by default Amazon checkip, then ipify), which learns the server's IP; it runs once per start/reload and only when `public-url` and `public-host` are empty.
- **`/pm status`** shows the hosting route (and why a fallback was used), the self-host port and whether it is listening, the resolved host and where it came from (with the exact setting to change when it is not routable), and the last verification result with its reason and time.
- Admins (`packmerger.admin`) get a notice a few seconds after joining when players probably can't download the pack.
- Self-host warns when its port is out of range, equals the Minecraft port, or collides with `rcon.port`/`query.port` (when enabled).
- `messages_en.yml` keys missing from an older copy on disk now fall back to the bundled text instead of showing the raw key.

- **13 more plugin-pack integrations**: Nova, BetterHUD, ValhallaMMO, vane-core,
  BackpackPlus, BetterStructures, CannonRTP, EternalTD, InfiniteVehicles,
  MegaBlockSurvivors and ResurrectionChest from disk, plus MMOInventory and
  RealisticSurvival, whose packs are downloaded from the author's published link
  only while the plugin is installed (opt out with
  `plugin-packs.sources.<alias>.enabled: false`).
- **Cluster sources**: a folder holding several packs is unioned into one staged
  pack (lang/atlas/sounds/model JSON merged, first pack wins other clashes).
  Folders of packs are detected automatically; `cluster: true` forces it.
- **Operator-defined adapters**: any alias under `plugin-packs.sources` that is not
  built in becomes an adapter (`plugin`, `path` (string or list), `cluster`,
  `enabled`), so new plugins need no release. Built-ins accept the same keys, and
  `url` for the two download-only plugins.
- **Plugin pack watcher** (`plugin-packs.watch.enabled`, `interval-seconds`,
  default on / 5 s): polls the resolved source paths and re-merges when a plugin
  rebuilds its pack, so `/oraxen reload`-style rebuilds no longer need a `/pm`
  command.
- **Stability check** (`plugin-packs.stability.polls` / `interval-millis`, default
  3 / 1000): a changed source is copied only once its size and mtime hold steady,
  so half-written zips are never staged; a still-changing source is retried.
- **`/pm merge`**: re-stages plugin packs, merges and uploads without reloading the
  config. It was documented before but did not exist.
- `/pm status` lists the plugin packs merged on the last pass.
- ItemsAdder zip protection and `compress-json-files` are detected and reported in
  the admin advisory.

- **`merge.model-policy`** (`whole-file` | `deep`) controls how colliding models
  and blockstates are combined. See "Changed" for the new default.
- **Merge notes in provenance**: every collision warning and automatic rewrite a
  merge strategy makes is stored with the file in the provenance sidecar and shown
  by `/pm inspect collisions` and `/pm inspect export`. The console prints one
  summary line per merge.
- **Overlay format repair**: when two packs' overlay lists are combined and any
  entry reaches format 64 or below, entries that only declare
  `min_format`/`max_format` gain the matching `formats` range, which 1.21.9+
  clients require for the list to load. The merged `pack.mcmeta` also declares the
  union of both packs' format ranges in a consistent shape (`min_format`/
  `max_format`, plus `supported_formats` and an in-range `pack_format` when the
  range reaches format 64 or below).

- **Pack registration API**: `PackMergerApi.registerPack(plugin, alias, Path|URI[, PackOptions])`,
  `unregisterPack(alias)` and `getRegisteredPacks()`. Registered packs are staged
  into `packs/.api-packs/<alias>.zip` with the same validation, cluster union and
  stability check as plugin packs, are placed in `priority:` by alias, and are
  dropped automatically when the owning plugin is disabled. Registering schedules a
  (coalesced) merge. `PackMergerApi.get()` returns the API (it is also registered
  with Bukkit's `ServicesManager`).
- **`PackMergerCollectPacksEvent`**: fired asynchronously at the start of every merge
  so plugins can contribute packs lazily; packs registered from it are part of that
  merge.
- **Other pack hosts**: PackMerger detects ItemsAdder (`resource-pack.hosting.*`),
  Oraxen (`Pack.upload.enabled`, `Pack.dispatch.send`) and Nexo (`Pack.server.type`)
  hosting or sending their own pack, plus ItemsAdder unzip protection and
  `compress-json-files`, and reports them on the console, in `/pm status` and to
  admins on join with the exact setting to change.
- **`/pm fixup <itemsadder|oraxen|nexo>`** backs up that plugin's config
  (`<file>.packmerger-backup-<date>`), writes the fix (keeping comments) and says
  which reload command to run; **`/pm fixup`** lists the findings and
  **`/pm fixup dismiss`** hides the current ones (persisted in
  `dismissed-warnings.yml`).
- **`/pm verbose [on|off]`** switches debug logging at runtime and saves it as
  `log-level` (`debug`/`info`).
- **`merge.output-copy-to`** (default `[]`): folders that get a copy of every
  merged zip (written via a temp file; folders inside `packs/` are refused).
- **`/pm status`** also shows the last upload result, each installed
  pack-generating plugin and its state, API-registered packs, other pack hosts,
  the Bedrock/Floodgate/Geyser state and the log level.
- **Bedrock**: Geyser's folder is detected (an installed `Geyser-*` plugin's data
  folder, then `plugins/Geyser-Spigot`, then `plugins/Geyser-Paper`) instead of
  assuming `Geyser-Spigot`.

- **BungeeCord proxy plugin** (`packmerger-bungee`, new jar in every release). Bungee
  has no resource-pack API, so it asks PackMerger on the player's backend to send the
  network pack with a signed request; needs `secret` on both sides and PackMerger on
  the backends. Same config and behaviour as the Velocity plugin otherwise.
- **Signed proxy messages**: `distribution.proxy-secret` (backend) and `secret`
  (proxy `config.properties`), `${ENV_VAR}` supported. Messages on `packmerger:pack`
  carry an HMAC-SHA256; with a secret set the proxy rejects unsigned, forged and
  replayed (older) updates. Without one it accepts any backend's update and warns.
- **Proxy modes**: `mode=network` (default; one pack, optionally limited to the
  backends in `accept-from=`) or `mode=per-server` (each backend's own pack, offered
  when a player connects to it). The proxy warns when two backends publish
  competing network packs.
- `/pm status` shows the proxy link: notify on/off, signed or not, last relay time
  and carrier, or "update pending until a player joins".

### Fixed
- Hosting route wording distinguishes a failed reachability check from a non-routable auto host; the file watcher warns when it cannot watch every folder (inotify limit); the `/pm reload` republish works on a stable copy of the output zip.
- **Returning players got no pack.** The persistent player cache skipped the send on rejoin when the hash matched, but the client drops server packs on disconnect, so those players played without the pack (and `required` was never applied to them). The pack is now sent on every join; the client's own SHA-1 cache still avoids re-downloading an unchanged pack.
- **Every merge was a "new pack".** Zip entries carried the current time, so identical content produced a different SHA-1 each merge (notify/resend spam, client re-downloads, S3 object churn). Merged and staged plugin zips are now deterministic (sorted entries, fixed timestamps).
- **Hash/URL mismatch window.** The new SHA-1 was advertised before the upload finished, and a failed upload left the new hash paired with the old URL. The `(URL, SHA-1, pack UUID)` record is now published as one unit only after the upload succeeds; a failed upload keeps the previous pack live (and fires `PackUploadFailedEvent`). Self-host serves a snapshot (`output/.self-host/<sha1>.zip`), so a running merge never changes the bytes behind an advertised hash, and `upload()` fails instead of advertising a URL when the HTTP server could not bind.
- **No pack after a restart or `/pm reload` until a merge succeeded.** The existing merged pack is now re-published immediately on startup and after `/pm reload`, so validation rollback really keeps the previous pack live, and self-host no longer answers 503 after a reload. The self-host HTTP server keeps running through `/pm reload` when its port is unchanged.
- **Players who joined before the first merge never got the pack** (with the default `on-new-pack: notify`). They are now sent it as soon as the first pack is published.
- **Pack stacking and stripping other packs.** The pack UUID was derived from the hash, so add-mode stacked a new copy next to the stale one, and replace mode called `clearResourcePacks()`, removing packs sent by the proxy or other plugins. PackMerger now uses one stable UUID per server (`nameUUIDFromBytes("packmerger:" + server-name)`) and only ever removes its own pack.
- **Status handling ignored the pack id.** A status report for another plugin's pack was treated as PackMerger's. Reports are now filtered by PackMerger's pack UUID.
- **Self-host advertised `http://localhost:<port>/pack` on most servers**, silently. The URL host is now resolved from `public-url`, then the new `public-host`, then an opt-in public IP lookup, then `server-ip`, then the bind address, preferring the first publicly routable one. A loopback/private/link-local/CGNAT/`0.0.0.0`/ULA result is still used (LAN players can download) but logged as a warning on every merge, shown to admins on join and explained in `/pm status`.
- **`public-url` could not point at an arbitrary path**: `/pack` was appended unless the URL already ended in `/pack`, so `https://cdn.example.com/rp.zip` became `.../rp.zip/pack`. `public-url` is now a complete URL; `/pack` is only appended when the URL has no path at all (`http://host:port` or `http://host:port/`). URLs ending in `/pack` behave as before.
- **No check that the pack could actually be downloaded.** See "Reachability verification" below.
- **Self-host HTTP handler**: `/pack` was a prefix match (`/packfoo` served the pack), `HEAD` returned 405, and there was no `ETag`, `If-None-Match` or `Range` support. Now: exact path matching, `GET`/`HEAD`, strong SHA-1 `ETag` with `304`, single-range `206`/`416`, `Cache-Control: no-cache`; the rate limiter is unchanged (HEAD and 304 don't take a download slot). A download streams from the file it opened, so publishing a new pack mid-download can't break it, and old snapshots that are still open (Windows) no longer make the upload fail.
- The self-host request threads are shut down with the HTTP server (they leaked on every provider switch).
- Config/README drift: `debug: false` (the key is `log-level`), the provider list now includes `s3`, and the rollback comment no longer says "once enabled in 1.1.0". (`/pm merge`, which the docs already mentioned, now exists; see Added.)

- **1.21.4+ item definitions are merged correctly.** Two packs defining the same
  `items/*.json` as `range_dispatch` on the same property now keep both packs'
  `entries` (unioned by threshold, sorted, higher priority wins a shared threshold
  with a warning naming both packs); `select` nodes on the same property have
  their `cases` unioned by `when`; matching `fallback` nodes are merged too.
  Before, the lower-priority pack's entries were silently dropped, and mismatched
  node types produced an invalid hybrid with both `cases` and `entries`.
  Non-combinable files now go to the higher-priority pack whole, with a warning.
- **Overlay directories are merged format-aware.** `<overlay>/assets/...` files used
  to bypass every merge strategy (plain overwrite); they now get the same lang,
  model, item-definition, atlas, font, sounds and blockstate handling as `assets/`.
- **Legacy `overrides` are sorted by `custom_model_data`** after merging (entries
  without one first), so CMD thresholds from different packs resolve correctly.
- **Hot reload sees nested edits.** The `packs/` watcher now watches every folder
  inside it (dot-folders excluded), so editing a file inside an unzipped pack
  folder triggers a merge.
- **EliteMobs and FreeMinecraftModels** are read from their current locations:
  `EliteMobs/resource_pack` (a folder of packs) and
  `FreeMinecraftModels/output/FreeMinecraftModels.zip` plus the
  `FreeMinecraftModels/resource_pack` folder of packs. The old paths stay as
  fallbacks.
- **Broken fallbacks removed**: `Nexo/pack/assets`, `ItemsAdder/contents` and
  `Oraxen/pack` produced packs with nothing usable at the root. Every staged
  source is now validated (`pack.mcmeta` or `assets/` at the root; a zip wrapped in
  one folder is unwrapped); a source that fails is skipped, logged, and listed in
  the admin advisory.
- **Stale staged packs no longer merge**: disabling an adapter, removing the
  plugin, or deleting its output now deletes `packs/.plugin-packs/<alias>.zip`;
  turning `plugin-packs.enabled` off clears the folder. Cached downloads in
  `packs/.remote-cache/` whose alias was removed from `remote-packs` are deleted
  too.

- **The plugin API and events did not work from other plugins.** PackMerger runs its
  code in an isolated classloader, so other plugins saw different `PackMergerApi`
  and event classes: the documented `((PackMerger) plugin).getApi()` did not even
  compile (there is no `PackMerger` class), and listeners for `PackMergedEvent`,
  `PackUploadedEvent` etc. never fired. The `sh.pcx.packmerger.api` package (and
  `MergeProvenance`, `PackValidator.ValidationResult` used in its signatures) is now
  loaded once and shared, and an end-to-end test drives the API from a separate
  plugin.
- **Bedrock clients kept stale packs**: the `.mcpack` manifest version was always
  `1.0.0` with fixed UUIDs, so clients that had it cached did not download updated
  icons. The version is now derived from the converted content.
- The default `update-check.url` (used when the key is missing) pointed at a `main`
  branch that does not exist; it now matches the `master` URL in config.yml.
- Docs drift: README's logging section described a `debug` key; the documented
  `PackMerger` class / `getApi()` example is replaced by `PackMergerApi.get()`.

- **Proxy: a pack published with nobody online never reached the proxy.** The push
  needs a connected player; it now waits and goes out through the next player who
  joins (as soon as their connection listens on the channel). A warning names the
  likely cause when no connection listens (proxy plugin not installed).
- **Proxy: a proxy restart fell back to the stale `url` in config.properties.** The
  last pack each backend pushed is kept in `state.properties`; editing `url=` still
  takes over on the next start.
- **Proxy: players already online kept the old pack after an update.** The proxy now
  offers the updated pack in place (`resend-on-update`, default `true`), under one
  stable pack id, and offers a given pack once per session instead of on every
  server switch.
- **Proxy: backend and proxy both sending the pack went unnoticed.** The backend
  warns on startup and reload when `proxy-notify` is on while `distribution.enabled`
  is true, and when proxy messages are unsigned.
- **The Velocity plugin reported a hard-coded version (`1.2.0`).** The version now
  comes from the build. It is also compiled for Java 21 (Velocity's minimum) instead
  of Java 25; the Bungee jar and the shared code target Java 17.
- `config.yml` mentioned a Bungee proxy that did not exist; it does now.

### Changed
- **Paper 26.3 support.** The pack-format registry maps 26.3 to format 97 (26.2 → 88 verified against the server jar). The jar stays compiled against `paper-api 26.1.2` on purpose: Paper 26.3 ships Adventure 5, and a jar compiled against it binds Adventure-5-only descriptors that throw `NoSuchMethodError` on 26.1/26.2, while Adventure 5 keeps the Adventure-4 descriptors as bridges. `api-version` stays `26.1`.
- **End-to-end suite runs on Paper 26.3** (was 26.1.2) through the pcxgg fork of plugwright (`3.1.0-pcx.1`), whose bots use the pcxgg mineflayer / minecraft-protocol / minecraft-data forks with 26.3 support. The Gradle plugin resolves from `mavenLocal()` and the runner is linked from a sibling `../plugwright` checkout (see README, End-to-end tests). The fixture packs declare `min_format` 84 / `max_format` 97, so the same 61 tests also pass on 26.1.2.
- **GitHub org renamed to `pcxgg`.** The update check reads `versions.json` from `github.com/pcxgg/PackMerger`, and the generated proxy config and docs link there too. The old `PCX-Network` URLs redirect.
- **`upload.self-host.port` defaults to `-1` (Minecraft port + 1)** instead of `8080`. Configs that set a port explicitly (the generated config.yml always did, with `8080`) keep that port; only a config without the key moves to Minecraft port + 1. On hosting panels, allocate that port (or set an allocated one).
- **`public-url` is used as a complete URL** (see Fixed). If you relied on `/pack` being appended to a URL with another path (e.g. `https://example.com/mc` meaning `https://example.com/mc/pack`), write the full URL.
- **`distribution.cache` was removed.** Existing configs keep working; the section is ignored and a one-line notice suggests deleting it. `plugins/PackMerger/cache/player-cache.json` is no longer read or written and can be deleted.
- **`use-add-resource-pack: false` no longer clears every server pack.** It removes PackMerger's own previous pack and sends the new one; packs from a proxy or other plugins stay applied. `true` sends without the explicit removal (the stable UUID makes the client replace PackMerger's pack in place).
- **`distribution.required` only sets the client flag**, as before, but the config no longer claims that players are kicked; enable `enforce-required` for that.
- **Bedrock players no longer receive the Java pack** by default (`skip-bedrock-players: true`).
- `PackSentToPlayerEvent` is fired on the player's region thread; `bypassedCache()` now means "forced send" (`/pm apply`, `on-new-pack: resend`, self-heal resend, or the first publish reaching an early joiner).
- `getCurrentPackUrl()` / `getCurrentPackSha1Hex()` describe the published pack and always change together.
- A re-merge with identical content logs `Merged pack SHA1: <sha1> (unchanged)` and does not trigger `on-new-pack`.

- **Default model/blockstate merge is now whole-file** (`merge.model-policy:
  whole-file`). When two packs ship the same model or blockstate, the
  higher-priority file wins whole; only model `overrides` and blockstate
  `multipart` (when both files use it) are still combined. The old key-by-key deep
  merge could build broken hybrids (an `item/generated` model inheriting another
  pack's `elements`, a blockstate with both `variants` and `multipart`). Configs
  without the key get the new default; add `merge.model-policy: deep` to keep the
  previous output.
- `config-version` is now 6 (was 2). New keys: `distribution.enforce-required`,
  `distribution.retry`, `distribution.skip-bedrock-players`,
  `distribution.proxy-secret`, `upload.self-host.public-host`, `detect-public-ip`,
  `public-ip-services`, `verify`, `upload.fallback`, `plugin-packs.watch`,
  `plugin-packs.stability`, the extra `plugin-packs.sources` keys,
  `merge.model-policy` and `merge.output-copy-to`. All default safely when
  missing; `distribution.cache` was removed.
- The plugin-pack watcher is **on by default**. It only reads file sizes and
  timestamps; set `plugin-packs.watch.enabled: false` to get the old behaviour
  (re-stage only on merge).

- ItemsAdder zip protection / `compress-json-files` moved from the plugin-pack
  advisory to the new other-pack-host report (console, `/pm status`, admin join
  notice, `/pm fixup itemsadder`). The older `protect-file-from-unzip.enabled` /
  `.extreme` keys are detected too.
- **Proxy message format v2.** Update the proxy plugin together with the backends:
  the 1.2 proxy plugin ignores messages from newer backends (logged as malformed);
  newer proxies still accept the 1.2 format, but only when no secret is set. The
  Velocity `config.properties` gains `secret`, `mode`, `accept-from` and
  `resend-on-update` (appended with comments to an existing file).


## [1.2.0] — 2026-06-18

Brings PackMerger onto the 2026 Minecraft/Paper line, adds automatic discovery of
packs generated by other plugins, and closes the biggest tooling gaps.

### Changed

- **Built against Paper 26.1.2 (Minecraft's new year-based versioning) on Java 25.**
  Mojang switched from the `1.21.x` scheme to `<year>.<drop>.<patch>` after 1.21.11;
  the build now targets `io.papermc.paper:paper-api:26.1.2.build.+`, the Gradle
  toolchain is Java 25, and `plugin.yml` `api-version` is `26.1`.
- **Pack-format registry brought current.** Added the late 1.21 line (1.21.7–1.21.8
  → 64, 1.21.9–1.21.10 → 69, 1.21.11 → 75) and the new 26.x scheme (26.1–26.1.2 →
  84, 26.2 → 88). The registry had stopped at 1.21.6, so the `pack_format` drift
  check was silently returning `UNKNOWN` (a no-op) on every server newer than that.
  Startup now logs the registry coverage vs. the running server version at debug.
- **Pack-format guardrail understands 26.1's `min_format`/`max_format`.** Since
  1.21.9 the `pack.mcmeta` format moved from `pack_format` / `supported_formats` to
  `min_format` / `max_format` (plain ints, or `[major, minor]`). The validator now
  reads both schemas, so the drift check actually runs on 26.1 packs — previously it
  saw no `pack_format` and silently skipped. A merged pack still declaring a stale
  format for an older version is now surfaced instead of shipping silently.

### Added

- **Automatic plugin-pack discovery.** PackMerger now detects installed
  pack-generating plugins — Oraxen, Nexo, ItemsAdder, ModelEngine, EliteMobs,
  FreeMinecraftModels — stages each one's current generated pack into
  `packs/.plugin-packs/<alias>.zip` before every merge, and **deep-merges** them
  through the format-aware strategies (not just whole-file overwrite). Reference an
  alias in `priority:` to control precedence; override a plugin's source path or
  disable it under `plugin-packs.sources.<alias>`. Re-staged on every merge, so
  `<plugin> reload` + `/pm merge` always picks up fresh output. Config:
  `plugin-packs` (`enabled`, `merge-delay-seconds`, `sources`).
- **Missing-integration advisory.** When a pack-generating plugin is installed but
  not being merged (disabled, or no generated pack found), admins are warned on the
  console at startup and on join.
- **Auto self-host port.** `upload.self-host.port: -1` derives the HTTP port from the
  Minecraft server port + 1, so operators don't have to pick a free port manually.
- **Bedrock / Geyser conversion (opt-in, experimental).** New `:packmerger-bedrock` module
  converts the merged Java pack's custom items into a Bedrock pack + Geyser
  custom-item mappings so Bedrock/Floodgate players see the same custom items.
  Targets the 1.21.4+ item-definition subset (`custom_model_data` → model → `layer0`
  texture, i.e. 2D item icons; 3D geometry is not yet converted). Writes a `.mcpack`
  + `<name>.geyser.json` to `output/bedrock/` and can auto-deploy them into Geyser's
  `packs/` and `custom_mappings/` folders. Config: `bedrock` (`enabled` — **off by
  default**, `auto-deploy-to-geyser`, `geyser-folder`, `debug`); new
  `PackBedrockConvertedEvent`. Verify against a live Geyser/Bedrock client before use.
- **Velocity proxy module (network-wide distribution).** New `packmerger-velocity`
  plugin offers the merged pack to every player from the proxy, so distribution is
  network-wide instead of per-backend. The proxy reuses the backend's existing
  hosting — give it the pack URL in its `config.properties`, and (optionally) set
  `distribution.proxy-notify: true` on backends to push live URL/hash updates over
  the `packmerger:pack` plugin channel. Shares a new `:packmerger-common` module (the
  `PackInfo` + message codec) with the backend.
- **CI workflow** (`.github/workflows/ci.yml`) running `./gradlew build` (full test
  suite + shaded jar) on every push and PR. Until now nothing ran the tests in CI.
- **Dependabot** (`.github/dependabot.yml`) for the Gradle and GitHub-Actions
  ecosystems, keeping dependencies and Action pins current via CI-gated PRs.
- **Gradle version catalog** (`gradle/libs.versions.toml`) as the single source of
  dependency versions; de-duplicates the MinIO coordinate that was declared twice.
- **`docs/TESTING.md`** documenting the per-release Paper + Folia smoke test and the
  integration-test roadmap for the (currently Bukkit-coupled) I/O layer.
- **`config-version` field** in `config.yml`. PackMerger logs a one-line notice when
  a config predates the current schema, so silently-defaulted new keys are visible.
- **bStats metrics** (plugin id `32086`), shaded + relocated. Anonymous usage stats
  only; opt out globally in `plugins/bStats/config.yml`. Init is guarded so a
  scheduler incompatibility never blocks enable.

### Build / dependencies

- **Monorepo.** Restructured into a Gradle multi-module build under a uniform
  `packmerger-*` naming scheme: `:packmerger-plugin` (the backend jar,
  `packmerger-plugin-<version>.jar`), `:packmerger-velocity` (the proxy jar,
  `packmerger-velocity-<version>.jar`), and the shaded-in libraries
  `:packmerger-bedrock` and `:packmerger-common`. Dependency versions live in the
  shared root `gradle/libs.versions.toml`.
- Gradle wrapper `8.12` → `9.6.0` (required for Java 25); pinned with a checksum.
- Shadow plugin `8.3.6` → `9.4.2` (required for Gradle 9).
- gson `2.11.0` → `2.14.0`, commons-compress `1.27.1` → `1.28.0`,
  minio `8.5.10` → `9.0.3`, JUnit `5.11.3` → `6.1.0`. MinIO 9.x is a major API
  rewrite — `S3UploadProvider` was migrated (`io.minio.http.Method` →
  `io.minio.Http.Method`); the runtime S3 upload path isn't CI-verified.
- GitHub Actions bumped: `checkout` v4 → v7, `setup-java` v4 → v5,
  `gradle/actions` v4 → v6, `action-gh-release` v2 → v3.
- The release workflow now runs `./gradlew build` (tests gate the release) on Java 25
  and publishes both jars.

### Fixed

- `PolymathUploadProvider` no longer echoes an unbounded upstream response body into
  the console on a failed upload; error messages are collapsed to a single,
  length-capped snippet.
- Update-check manifest URL pointed at the non-existent `/main/` branch (default is
  `master`), so the check silently 404'd; both the config default and
  `UpdateChecker.DEFAULT_URL` now use `/master/`. The admin-facing "update available"
  link points to the SpigotMC page.

## [1.1.0] — 2026-04-16

Operator-experience release. Correctness of the merge engine is settled from
1.0.x; this one focuses on observability, validation, admin workflow, and
external integrations.

### Added

- **Per-file merge provenance log.** Every output path now records which pack
  wrote it, every contributor (in merge order), the merge strategy used, and
  whether it was a true merge vs single-contributor pass-through. Persisted
  to `output/<merged-pack>.zip.provenance.json` so restarts don't blank the
  state. Exposed via `PackMerger.getLastMergeProvenance()`.
- **`/pm inspect` command family.**
  - `/pm inspect` — top-line summary of the last merge
  - `/pm inspect <pack>` — per-pack detail (files won + files overridden)
  - `/pm inspect collisions` — list of every path touched by 2+ packs
  - `/pm inspect export` — writes the full plain-text report to
    `output/last-merge-report.txt`
- **Plugin API + Bukkit events.** New `sh.pcx.packmerger.api.PackMergerApi`
  interface accessible via `plugin.getApi()` with accessors for the current
  pack URL, SHA-1, last merge time, and provenance, plus `triggerMerge()`.
  Six new Bukkit events fire at their natural call sites:
  `PackMergeStartedEvent`, `PackMergedEvent`, `PackUploadedEvent`,
  `PackUploadFailedEvent`, `PackValidationFailedEvent`,
  `PackSentToPlayerEvent`. See `docs/api-example.java` for a sample listener.
  Tagged `@Experimental` until 1.2 to allow iteration in 1.1.x.
- **`pack_format` vs server-version guardrail.** PackValidator now warns
  when the merged pack's `pack_format` doesn't match the running Minecraft
  version. Honors `supported_formats` ranges (int, array, and
  `{min_inclusive, max_inclusive}` object shapes). Config key:
  `validation.pack-format-check` (`warn` | `error` | `off`).
- **Rollback on validation failure.** Merges now write to
  `<output>.new.zip` first; validation runs against the temp, and the
  previous output is kept live if validation errors trip. Fires
  `PackValidationFailedEvent` with `rolledBack=true` so listeners can
  page someone. Config: `validation.rollback-on-errors` (default `true`)
  and `validation.fail-on-warnings` (default `false`).
- **Orphan asset detection.** New `OrphanDetector` scans the merged output
  for unreferenced `.png` and `.ogg` files and reports them as warnings.
  Reference discovery covers models, item definitions, blockstates, atlases
  (with directory glob expansion), font providers, and `sounds.json`. Config:
  `validation.detect-orphans` (default `true`) and
  `validation.orphan-report-limit` (default `20`).
- **`/pm priority` in-game reordering.** No more YAML edit + reload:
  `/pm priority list|up|down|top|bottom|set <pack> <n>`. Persists via
  `plugin.saveConfig()` and triggers an immediate re-merge. Note: Bukkit's
  config writer doesn't preserve comments on save — documented tradeoff.
- **Profiles / presets.** New `profiles:` + `active-profile:` config keys
  let operators flip between whole pack compositions atomically via
  `/pm profile switch <name>`. When profiles aren't in use (or the section
  is absent), PackMerger falls back to root-level keys — fully backwards-
  compatible with 1.0.x configs.
- **Remote pack sources (HTTP).** New `remote-packs:` config section lets
  admins declare pack aliases whose contents come from an HTTP(S) URL.
  Packs are downloaded into `packs/.remote-cache/<alias>.zip` and
  recognized in the merge pipeline by their alias. ETag / Last-Modified
  caching, env-var substitution for secrets, bearer + basic auth, HTTPS-
  required-by-default. New `/pm fetch [alias]` command. Zero new runtime
  deps — uses the JDK's `HttpClient`.
- **S3-compatible upload provider.** New `provider: "s3"` setting with
  support for AWS S3, Cloudflare R2, and Backblaze B2 (all via the S3
  API). Bundled MinIO SDK, fully shaded + relocated. Supports
  content-addressed or stable key strategies, public-read or presigned
  (private) ACLs, and a retention policy for content-addressed buckets.
  Jar grows from ~270 KB to ~13 MB as a result; document in release notes.
- **Two new `PluginLogger` categories:** `validation()` (light purple) and
  `remote()` (blue).
- **Runtime dependency loader.** New `PackMergerLoader` downloads MinIO and
  its transitive closure from Maven Central on first enable, verifies each
  artifact against a build-time SHA-256, and loads them through an isolated
  classloader. Cached in `plugins/PackMerger/libraries/` for subsequent
  starts. Drops the shipped jar from ~13 MB to ~360 KB.
- **Update check.** On enable, the plugin polls `versions.json` in the repo
  to see if a newer release is available and surfaces it in the console +
  as a chat notice to admins on join. Advisory only — no auto-download.
  Config: `update-check.enabled` / `update-check.url`.
- **Actual Folia support.** Swapped every `BukkitScheduler` call to the
  right Folia scheduler (AsyncScheduler for periodic async work,
  GlobalRegionScheduler / entity scheduler where a specific thread matters).
  `PackDistributor.sendPack` now self-schedules on the player's region so
  callers don't have to know about threading. `plugin.yml` declares
  `folia-supported: true`. Paper behavior is unchanged — the scheduler
  APIs we use exist on both.

### Changed

- `PackMergeEngine.merge()` now accepts an optional target-file override
  (`merge(File)`), used by `PackMerger` for the write-to-temp-then-validate
  flow. Backwards-compatible: `merge()` keeps writing to
  `plugin.getOutputFile()`.
- Merge provenance moved from a single fixed-name file
  (`output/.merge-provenance.json`) to a sidecar keyed by output name
  (`output/<merged-pack>.zip.provenance.json`). Lets rollback rename the
  zip and sidecar together.
- `FileWatcher` now explicitly ignores dot-prefixed entries so the
  `.remote-cache/` subdirectory can't trigger cascading merges.

### Dependencies

- MinIO Java SDK 8.5.10 + its transitive closure (OkHttp, Okio, Kotlin
  stdlib, Jackson, BouncyCastle, Guava, Xerial Snappy) is now downloaded
  at runtime by the loader rather than shaded into the plugin jar.
  Manifest and SHA-256 digests live in `RuntimeDependencies.java`
  (auto-generated at build time from the `runtimeDownload` Gradle
  configuration).

## [1.0.5] — 2026-04-16

### Fixed

- **Language file merging.** `assets/<ns>/lang/*.json` translations now
  key-union across packs instead of last-write-wins, so stacking multiple
  plugins that localize messages into `en_us.json` no longer silently drops
  one side's strings.
- **`pack.mcmeta` `filter.block[]` preservation.** Filter entries (used
  to hide specific vanilla assets) are now concat-deduped by
  `namespace|path` across packs, mirroring the 1.0.4 `overlays.entries`
  fix.
- **CustomModelData collision warnings.** When two packs claim the same
  `custom_model_data` predicate on an item model, a warning is now logged
  at merge time with the file path and predicate — no more silent
  "my knife turned into a pistol" bug reports.

## [1.0.4] — 2026-04-16

### Fixed

- **`pack.mcmeta` overlays preservation.** `overlays.entries[]` declarations
  (used by QualityArmory and other packs for version-specific asset
  directories) are now concat-deduped by `directory` instead of being
  dropped when a higher-priority pack's `pack.mcmeta` wins.

## [1.0.3] — 2026-04-16

### Added

- **Path-specific merge strategies.** The JSON merger is split into
  dedicated strategies per Minecraft format: models, blockstates, atlases,
  item definitions, equipment, sounds, font, pack.mcmeta.
- **QualityArmory compatibility.** Item-model `overrides` arrays from
  multiple packs now concat-dedup by predicate instead of being replaced,
  so CustomModelData entries survive.
- **1.21.4 item definitions.** `assets/<ns>/items/*.json` files are now
  recognised and deep-merged.
- **1.21.2+ equipment models.** `assets/<ns>/equipment/*.json` deep-merged
  per slot.
- **1.19.3+ texture atlases.** `sources` arrays concatenated with
  structural dedup instead of replaced.
- **Font providers.** `assets/<ns>/font/*.json` `providers` arrays now
  concat so custom chat-icon packs compose cleanly.
- Comprehensive strategy-level test suite.

## [1.0.2] — earlier

- Fix `saveResource` warning when `messages_en.yml` already exists.

## [1.0.1] — earlier

- Externalize player-facing messages into configurable `messages_en.yml`.
- Add `PluginLogger` with colored categories and configurable log levels.
