<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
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
`src/main/java/com/raposza/labnet/`, `win/` included, its `pom.xml`, and
`test.sh` and `.github/workflows/deploy.yml`, which build, test and release
it.

**Not in scope:** `com.raposza:raposza-runtime`, which has its own
`SECURITY.md`; Canton, the Splice bundle and its web UIs, which LabNet runs as
they are; the PostgreSQL JDBC driver. Report anything in them to their
maintainers.

## Supported versions

Only the newest release. There are no maintenance branches and no backports; a
fix arrives as a new version.

## When this was last reviewed

**Reviewed 2026-12-13 for 0.4.0**, against the tree as it stands. This is the
first review of LabNet as an artifact of its own. Until 2026-12-11 the same
classes were Raposza Tech's LocalNetND and covered by its review, the last of
which was 2026-12-05 for Tech 0.7.0.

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
  established here.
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
* **It reads one settings file and never writes it**, through raposza-runtime's
  `RaposzaHome`: the key `dir.splice`.
* **Its children bypass a machine-wide proxy for loopback**:
  `-Dhttp.nonProxyHosts=localhost|127.*|[::1]` is added to their
  `JAVA_TOOL_OPTIONS` unless that already names a list.
* **Nothing it does needs privileges.** Nothing runs as root or elevated;
  `/etc/hosts` is never written - LabNet prints the lines it would like there
  and leaves them to the user.
* **Its own network calls go to the stack.** The readiness gates, the probe
  and the forwarding proxy dial the nodes on `127.0.0.1`. The pages' own
  configuration names a favicon on `www.hyperledger.org`, copied from the
  vendor's; the browser fetches it, not LabNet.

## Dependencies

| Dependency | Version | Scope |
| --- | --- | --- |
| `com.raposza:raposza-runtime` | 0.8.0 | compile - PostgreSQL, the port classes, the stack lifecycle, the Raposza home; brings embedded-postgres 2.2.3 with the PostgreSQL 17.12 binaries and SLF4J 2.0.16 |
| `org.postgresql:postgresql` | 42.7.13 | compile - JDBC, and the base class of the Windows data source |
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
