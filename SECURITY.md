<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
<!-- Updated 2026-12-16T15:03:00Z for 0.5.0, the control interface 2026-12-16T19:50:24Z -->
# Security

## Reporting a vulnerability

Write to **info@raposza.com**. Say what you found, how to reproduce it, and
what you think it lets an attacker do. You will get an acknowledgement; if the
finding is valid you will be told what is being done about it and when the fix
lands.

Please do not open a public issue for a vulnerability before it is fixed.

There is no bug bounty.

## What is in scope

The library `com.raposza:raposza-labnet`: the classes under
`src/main/java/com/raposza/labnet/`, `win/` and `pqs/` included, the two
scripts of a server bundle under `src/main/resources/com/raposza/labnet/bundle/`,
its `pom.xml`, and `test.sh` and `.github/workflows/deploy.yml`, which build,
test and release it.

**Not in scope:** `com.raposza:raposza-runtime`, which has its own
`SECURITY.md`; Canton, the Splice bundle and its web UIs, scribe and Raposza
OIDC, which LabNet runs as they are; the apps of a setup; the PostgreSQL JDBC
driver, Jackson and Raposza Design. Report anything in them to their
maintainers.

## Supported versions

Only the newest release. There are no maintenance branches and no backports; a
fix arrives as a new version.

## When this was last reviewed

**Reviewed 2026-12-16 for 0.5.0**, against the tree as it stands: what a
setup adds to the network - the identity provider, the apps, the files
fetched by coordinate, the secrets, PQS, the control interface, the
snapshots, the server bundle and an install's settings file. The review
before it was 2026-12-13 for 0.4.0, the first of LabNet as an artifact of its
own.

## The short statement of the model

**LabNet runs a Canton Network topology for development and demonstration,
and it is insecure by design.** Every credential in it is a published test
value. It is meant for a workstation, or for a server on a private network;
it must never be reachable from the Internet. It runs with the privileges of
the account that starts it and adds no boundary of its own. What it does:

* **It starts a PostgreSQL server with published test credentials**, through
  raposza-runtime's `SandboxPostgres`: trust authentication, `postgres` /
  `postgres`, on port 32101 or the numbering's own, with its cluster in the run
  directory. Before it starts on a kept cluster it reads `PG_VERSION` there and
  refuses a cluster another PostgreSQL major created, telling the user to start
  with `--fresh` or remove the directory; nothing is migrated.
* **It runs two programs it does not ship**, as processes of the current
  user: a stock `canton-open-source-<version>.jar` - the newest by name in the
  directory `RAPOSZA_CANTON_IMAGE` names, else `canton-image` under the
  Raposza home (`~/.raposza`, `%APPDATA%\raposza` on Windows), or the jar
  `--canton-jar` names - and the Splice bundle's `bin/splice-node`, or on
  Windows its `lib/splice-node.jar` under the running JVM's `java`, from the
  directory `dir.splice` in the Raposza settings file names, else `~/.splice`.
  LabNet downloads neither and checks neither: whoever can write those
  directories chooses what runs. Before a bundle's first start it runs that
  bundle's `splice-node` once against an empty configuration in a temporary
  directory, and writes `CHECKED.txt` beside the bundle when it passes. A
  caller may put a directory of classes first on both programs' classpaths
  (`LocalNetRunner.useDataSource`); whoever can write it chooses code that
  runs inside them.
* **Its nodes listen where the Splice bundle's configuration says.** LabNet
  moves their ports - 30010 upwards, ten a participant, the shared nodes
  above - and does not set their bind address; where they listen was NOT
  established here. The one exception is the sequencer's BFT peer endpoint,
  which the bundle states on `0.0.0.0`: on LabNet's own numbering it is bound
  to `127.0.0.1`, on the first port + 8.
* **It serves the bundle's web UIs and forwards to the nodes, with no
  authentication of its own.** One port per participant from 31000 upwards,
  bound to `127.0.0.1` unless the caller names another address with
  `--web-bind` or `LocalNetRunner.useWebHosting` - `0.0.0.0` binds every
  interface. Behind those ports it forwards to the validator, scan and SV app
  APIs and to each participant's JSON Ledger API, answering the JSON API hosts
  with `Access-Control-Allow-Origin: *`. **Bound to an address another machine
  reaches, all of that is reachable from that machine**, as authenticated as
  the APIs themselves and no more: that is the private-network case, and the
  reason LabNet must not face the Internet. `--web-domain` changes only the
  names the pages are served under, `.localhost` by default.
* **Its tokens are signed with a published secret and never expire.** By
  default every participant verifies HS256 over the secret `unsafe`, the
  `/config.js` each page is served carries that secret because the vendor's
  UIs sign their own tokens in the browser, and the tokens LabNet mints carry
  no expiry. A caller may configure JWKS against an identity provider instead
  (`LocalNetAuth`). A participant added beyond the bundle's three onboards with
  `<name>-validator-onboarding-secret`, which anyone can derive from its name.
* **A setup's participants also verify the tokens of its identity
  provider.** When a setup runs Raposza OIDC, each participant fetches that
  provider's public keys from `127.0.0.1` and accepts its RS256 tokens for
  the audience `labnet-<setup>`, with a lifetime of up to 24 hours, beside
  the HS256 ones.
* **A setup runs more programs it does not ship**, as processes of the
  current user: Raposza OIDC, the newest `raposza-oidc-server-*-app.jar` in
  the local Maven repository or the jar `--oidc-jar` names, with the
  administrator `admin` and every password `123456`; scribe for a unit with
  PQS, found in the DPM cache, under `~/.pqs` or by `file.pqs` of the
  Raposza settings file, speaking to the participant as `participant_admin`
  with an HS256 token that never expires; and every jar the description file
  names. Whoever writes the description file, or the directories those jars
  are found in, chooses what runs.
* **It fetches what a description file names by Maven coordinate**, over
  HTTP(S) from the one repository `labnet/maven.properties` of the Raposza
  home names, with that file's login as HTTP Basic and no redirect followed,
  into `labnet/repository` there. Nothing fetched is checked against a
  checksum or a signature: a release that is there is not fetched again, and
  whoever controls that repository chooses what runs. A web front's zip is
  unpacked beside its place; an entry that would leave that directory refuses
  the setup.
* **A setup's secrets are read from a file in clear**,
  `labnet/secrets/<setup>.properties` of the Raposza home, and handed to the
  app in its environment, never on its command line. A client secret for
  each app server is made at every start and handed over the same way.
* **The control interface has no login.** It listens on `127.0.0.1`, the web
  block's first port + 231, and is forwarded by the entry point as
  `labnet.<domain>`. Whoever reaches the entry point can read the end of
  every app's log, start, stop and restart any app, take and delete
  snapshots, and RESET THE SETUP TO A SNAPSHOT, which stops the network and
  replaces its database. Bound to an address another machine reaches, that
  is every machine of that network. It checks no origin: a page open in a
  browser that reaches the entry point can make the same calls. The page
  loads its fonts, colours and
  logo from the same server, out of the Raposza Design jar, and nothing from
  another host; it answers only names that end as a font, a style sheet, an
  image or a text file of that jar.
* **One entry point forwards everything web**, the web block's first port +
  230: each unit's front and what it forwards to its app servers, each
  standalone app's pages, Splice's own pages and the JSON Ledger API hosts,
  by host name, on the address `--web-bind` or `web.bind` names.
* **A snapshot is the whole database, in clear**: a copy of the stopped
  PostgreSQL cluster under `snapshots/setup/` of the Raposza home, with every
  node's keys and every party's contracts in it. Resetting to one replaces
  the run directory's cluster with it.
* **A server bundle is everything a setup runs, in one file**: LabNet, a
  Java runtime, the Splice bundle, Canton, Raposza OIDC, scribe and the
  setup's own jars and DARs, copied from the machine that packs and checked
  against nothing. It carries no secret and no settings file: both are
  written on the server. `bin/start.sh` runs with the caller's privileges,
  reads `bin/bundle.env` as shell, writes LabNet's settings into the unpacked
  directory and puts the bundle's own Java first on the `PATH` of everything
  it starts. `bin/unit.sh` only prints a systemd unit.
* **An install's settings file is read at every start and written once**:
  `labnet.properties`, with the defaults, when `--install` names a file that
  is not there. `web.bind` in it decides who reaches the pages, the control
  interface among them.
* **It writes in clear, with the umask's permissions,** into the run
  directory, `~/.splice/native-localnet` by default: the PostgreSQL cluster,
  the staged configuration with the HS256 secret, each process's log and
  command line, the pages' request log `web.log` rotated at 10 MB into one
  `web.log.1`, and while the stack runs `localnet.properties`, which carries
  the database password, the HS256 secret and a token with no expiry.
  `--fresh` deletes the run directory, cluster included. The standalone probe
  uses the fixed directory `${java.io.tmpdir}/localnet-probe`, whose name
  another local account can predict.
* **It prints the same test credentials** at start - the database user and
  password, the HS256 secret and a `curl` line with a signed token - because
  that is how a developer is told how to call the stack.
* **It reads the Raposza settings file and never writes it**, through
  raposza-runtime's `RaposzaHome`: the keys `dir.home`, `dir.splice`,
  `dir.dpm` and `file.pqs`. A server bundle's `bin/start.sh` writes a file of
  that kind into its own directory and points LabNet at it.
* **Its children bypass a machine-wide proxy for loopback**:
  `-Dhttp.nonProxyHosts=localhost|127.*|[::1]` is added to their
  `JAVA_TOOL_OPTIONS` unless that already names a list.
* **Nothing it does needs privileges.** Nothing runs as root or elevated;
  `/etc/hosts` is never written - LabNet prints the lines it would like there
  and leaves them to the user.
* **Its own network calls go to the stack, and to the one Maven repository
  of a setup.** The readiness gates, the probe, the forwarding proxy and a
  setup's calls to its participants and its identity provider dial
  `127.0.0.1`. The pages' own
  configuration names a favicon on `www.hyperledger.org`, copied from the
  vendor's; the browser fetches it, not LabNet.

## Dependencies

| Dependency | Version | Scope |
| --- | --- | --- |
| `com.raposza:raposza-runtime` | 0.10.0 | compile - PostgreSQL, the port classes, the stack lifecycle, the Raposza home, the app supervisor; brings embedded-postgres 2.2.3 with the PostgreSQL 17.12 binaries and SLF4J 2.0.16 |
| `org.postgresql:postgresql` | 42.7.13 | compile - JDBC, and the base class of the Windows data source |
| `com.fasterxml.jackson.core:jackson-databind` | 2.23.1 | compile - reads the description file, writes the control interface's JSON |
| `com.raposza.design:raposza-design` | 0.4.0 | compile - the control page's fonts, tokens and logo, served from the classpath |
| `org.junit.jupiter:junit-jupiter` | 5.11.3 | test |

## How a release is built

The build declares no repository, states every plugin version and bans
dynamic and SNAPSHOT versions (the enforcer execution `supply-chain`), and
SpotBugs fails it on any finding not excluded with its reason in
`spotbugs-exclude.xml`. Before a release every dependency and plugin, the
signing plugin included, is listed with its hash, checked against advisories
and approved, on the Superuser++ server. The release tag on
`github.com/raposza/labnet` starts `.github/workflows/deploy.yml`: every
action pinned by commit, one Maven checked against Apache's SHA-512, the tag
held equal to the pom's version, the tests, then a signed upload to the Maven
Central portal with the project's key. The job waits for the maintainer's
approval before it sees a secret, and the upload waits in the portal until he
publishes it.
