<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
<!-- Updated 2026-12-16T15:03:00Z for 0.5.0, 2026-12-17T07:05:13Z for 0.5.1 -->
# raposza-labnet

LabNet runs Digital Asset's Splice LocalNet topology natively, without
Docker: one process owns an embedded PostgreSQL, the Canton nodes on the stock
`canton-open-source` jar, the Splice nodes from the Splice bundle, and the
bundle's web UIs, served in process.

Since 0.5.0 it also runs **a whole application setup from one description
file**: each unit as a participant of the network with its PQS, its app
servers and its web front, an identity provider for the setup, one address
for everything web, and a control page.

It is for a workstation, or for a server on a private network. It is insecure
by design and must never face the Internet: `SECURITY.md`.

**Every page LabNet serves asks for LabNet's login.** The user and the
password are `login.user` and `login.password` in an install's
`labnet.properties`, or in `~/.raposza/labnet/login.properties` when LabNet is
started without an install. The first start that finds no password makes
one, writes it there and prints where. A program signs in by POSTing
`user` and `password` to `/_labnet/login` and keeps the cookie
`labnet_session`.

## Use

```xml
<dependency>
    <groupId>com.raposza</groupId>
    <artifactId>raposza-labnet</artifactId>
    <version>0.5.1</version>
</dependency>
```

Java 21, on Linux or Windows, amd64. LabNet downloads no Splice and no
Canton: a Splice bundle goes under `~/.splice/<version>/splice-node` (or the
directory `dir.splice` names in `~/.raposza/settings.properties`), and a
`canton-open-source-<version>.jar` in `~/.raposza/canton-image` (or the
directory `RAPOSZA_CANTON_IMAGE` names).

## The network alone

With the jar and its dependencies on the classpath:

```
java com.raposza.labnet.LocalNetRunner <splice-version|bundle-path> [rundir] [--fresh] [--once] [--no-ui] [--canton-jar <path>] [--web-domain <domain>] [--web-bind <address>]
```

The participants are the bundle's three - the SV, the app provider and the
app user. The stack stays up until Ctrl-C unless `--once` is given. A program
embeds it through `LocalNetRunner.of(...)`, `useWebHosting`, then `start()`
and `stop()`.

## A setup

```
java com.raposza.labnet.SetupRunner <setup>.labnet.json [rundir] [--fresh] [--once] [--canton-jar <path>] [--oidc-jar <path>] [--web-bind <address>] [--web-domain <domain>] [--install <file>]
```

The description file, format 2, names the Splice version, the web domain, the
units and the standalone apps. A unit is a participant with its DARs, its
users, optionally its PQS, any number of app servers and a web front. A DAR,
a jar or a web front is a path, or a Maven coordinate
`<group>:<artifact>:<version>` that LabNet fetches from the repository named
in `~/.raposza/labnet/maven.properties` (`url`, `user`, `password`) before
anything starts. With a `user`, the `url` is https - or http on this machine
itself: a login is not sent over http to another machine, and the setup is
refused.

One command brings up, in order: the setup's identity provider (Raposza OIDC,
when the file names it), the network with one participant per unit, each
unit's DARs, users and PQS, the standalone apps and the app servers, and the
entry point. Everything web is behind that one port, 31230 by default, by
host name: `<unit>.<domain>` for a unit's front, Splice's own pages beside
them, and `labnet.<domain>` for the control page.

**The control page** shows what runs and its logs, starts, stops and restarts
one app on its own, and takes, resets to and deletes snapshots. It is a
client of an HTTP interface with stable names (`/api/setup`, `/api/apps`,
`/api/nodes`, `/api/snapshots`, `/api/fresh`, `/api/init`); the same verbs
are read from the standard input while the setup is up.

**A snapshot** is a copy of the stopped PostgreSQL cluster. Taking one, or
resetting to one, stops the apps and the network, copies, and starts them
again; the entry point, the control page and the identity provider stay up.

**Reset to fresh** deletes the cluster the same way and founds a new network
on the same units, DARs and users. **An init file**, `<setup>.init.json`,
holds parties, users and a few first contracts, each party named by its hint
and never by its id; it is loaded once into a fresh network, from the
control page or with `load <file>`, and each step is sent by the user it
names, as that user. `reset fresh` and `export <file>` are the other two
commands; an export writes the running network's parties and users as an
init file, without contracts.

**A secret** is never in the description file: the file names a reference,
and the secret is read from `~/.raposza/labnet/secrets/<setup>.properties`
and reaches the app as an environment variable.

## A server

For a server that reaches neither the Internet nor a Maven repository, a
setup is packed into one file on a machine that has everything:

```
java com.raposza.labnet.SetupBundle <setup>.labnet.json [<out>.tar.gz] [--canton-jar <path>] [--oidc-jar <path>] [--no-java]
```

`labnet-<setup>.tar.gz` holds LabNet and its dependencies, the Java it runs
on, the Splice bundle, the Canton jar, Raposza OIDC, scribe, every file the
description names by coordinate, and the description file. It holds no
secret. The setup must name its files by coordinate and its Splice by
version. The Java and the PostgreSQL binaries are those of the machine that
packs, so the server is the same operating system and processor.

On the server:

```
tar xzf labnet-<setup>.tar.gz
labnet-<setup>/bin/start.sh
```

Nothing is installed and no root is needed: the network, its database, the
snapshots and the logs are all in that directory.

**The install's settings** are in `labnet-<setup>/labnet.properties`. When
the file is not there the start writes it with the defaults and says where:

| Setting | Default | What it is |
| --- | --- | --- |
| `web.domain` | the description file's | the domain every page's host name ends in |
| `web.bind` | `127.0.0.1` | the address the pages listen on; `0.0.0.0` for the other machines of the network |
| `web.public.scheme` | `http` | how a browser reaches the pages; `https` behind a reverse proxy that terminates TLS |
| `web.public.port` | the entry point's | the port a browser reaches the pages on; `443` behind such a proxy |
| `login.user` | `labnet` | LabNet's login |
| `login.password` | made at the first start | LabNet's login |
| `port.first` | 30010 | the node block: participants, identity provider, apps |
| `port.ui.first` | 31000 | the web block; the entry point is this + 230 |
| `port.postgres` | 32101 | the embedded PostgreSQL |

The nodes' own ports - the participants' Ledger APIs among them - listen on
`127.0.0.1` whatever `web.bind` says.

The same bundle is unpacked as many times as wanted. Two installs run on one
machine at the same time when all three ports differ; keep 300 between two
blocks. The ports of a network are fixed when it is founded: to change them
later, start once with `--fresh`, which deletes that install's network.

**The secrets** the setup asks for are named in `labnet-<setup>/SECRETS.txt`
and written on each server into
`labnet-<setup>/home/labnet/secrets/<setup>.properties`.

`bin/unit.sh [name]` prints a systemd unit that runs the install as a
service; installing it is root's.

A wildcard DNS record for `*.<web.domain>` takes the browsers of the network
to the server.

**Behind nginx with https**, the way LabNet is run on a server: LabNet stays
on `web.bind=127.0.0.1`, the install's settings say `web.public.scheme=https`
and `web.public.port=443`, and nginx forwards every name under the domain to
the entry point, with the host the browser asked for and the scheme:

```nginx
server {
    listen 443 ssl;
    server_name *.pontes.example;
    ssl_certificate     /etc/nginx/tls/pontes.example.crt;
    ssl_certificate_key /etc/nginx/tls/pontes.example.key;
    location / {
        proxy_pass http://127.0.0.1:31230;
        proxy_set_header Host $http_host;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_buffering off;
    }
}
```

`proxy_buffering off` lets a page's live event stream through as it is
sent.

## Build

`./test.sh` builds the jar with its sources and javadoc jars, runs SpotBugs
and the tests. It needs JDK 21 and Maven; releases are built with Maven
3.9.16. The tests are unit tests: none starts a stack.

## Security

`SECURITY.md` says what LabNet does, what it exposes, and how to report a
vulnerability.

## Licence

Apache License 2.0 - `LICENSE`.
