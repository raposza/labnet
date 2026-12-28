<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
<!-- Updated 2026-12-16T15:03:00Z for 0.5.0, 2026-12-17T07:05:13Z for 0.5.1, 2026-12-21T08:44:32Z for 0.5.2, a user per page 2026-12-22T19:58:28Z, the memory 2026-12-23T11:08:48Z, one label before a domain 2026-12-23T14:42:27Z, a bundle of files by path 2026-12-23T14:43:13Z, a bundle's instructions 2026-12-23T20:14:28Z, a person's sign-in 2026-12-23T20:33:11Z, a server install 2026-12-24T08:34:15Z -->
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
    <version>0.5.2</version>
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
anything starts. When no `url` is set there, or there is no such file, it
fetches from Maven Central, without a login; a repository that is set is the
only one asked. With a `user`, the `url` is https - or http on this machine
itself: a login is not sent over http to another machine, and the setup is
refused.

Raposza OIDC is the jar `--oidc-jar` names, else the newest in the local Maven
repository, else version 0.5.1, which LabNet downloads from Maven Central and
keeps in `~/.raposza/labnet/repository`.

One command brings up, in order: the setup's identity provider (Raposza OIDC,
when the file names it), the network with one participant per unit, each
unit's DARs, users and PQS, the standalone apps and the app servers, and the
entry point. Everything web is behind that one port, 31230 by default, by
host name: `<unit>.<domain>` for a unit's front, Splice's own pages beside
them - `<unit>-wallet.<domain>` and `<unit>-ans.<domain>` for a participant's
wallet and name service - and `labnet.<domain>` for the control page. Every
name has one label before the domain. On `localhost` those two are
`<unit>.wallet.localhost` and `<unit>.ans.localhost`. A front may not take the
name of such a page.

**A person's sign-in** at Raposza OIDC works from every machine that reaches
the pages: the entry point serves the provider's sign-in and sign-out, and
nothing else of it, as `oidc.<domain>`. No front may take that name. An app
server is given `raposza.unit.oidc.browser-url`, the address to send a browser
to in place of the issuer, and `raposza.unit.oidc.redirect-url`, where its
sign-in returns: its front, the first prefix forwarded to it and
`/oidc/callback`, registered at the provider. The issuer stays an address of
the machine itself, where app servers fetch tokens; a page that signs in from
the browser without an app server therefore works on that machine only.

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

**`docs/workstation_to_server.md` takes a setup from a workstation to a server,
step by step**, to a service behind nginx with https. This section says what the
parts are.

For a server that reaches neither the Internet nor a Maven repository, a
setup is packed into one file on a machine that has everything:

```
java com.raposza.labnet.SetupBundle <setup>.labnet.json [<out>.tar.gz] [--canton-jar <path>] [--oidc-jar <path>] [--no-java]
```

`labnet-<setup>.tar.gz` holds LabNet and its dependencies, the Java it runs
on, the Splice bundle, the Canton jar, Raposza OIDC, scribe, the description
file and every file it names. LabNet puts no secret in it. A DAR, a jar and a
web front may be named by path or by coordinate. What is named by path is
packed with the setup - a web front's directory whole - and the packed
description names it at its new place; a path that is not there refuses the
setup. The setup must name its Splice by version. A setup without coordinates
needs no Maven when `--oidc-jar` names Raposza OIDC's jar. A program packs with
`SetupBundle.pack`. The Java and the PostgreSQL binaries are those of the machine that
packs, so the server is the same operating system and processor.

On the server:

```
tar xzf labnet-<setup>.tar.gz
labnet-<setup>/bin/start.sh
```

`labnet-<setup>/instructions.md` says the same on the server, step by step and
for that setup.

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
| `login.<host>.user` | none | the user of one page - below |
| `login.<host>.password` | `login.password` | that user's password |
| `port.first` | 30010 | the node block: participants, identity provider, apps; 30000 to 30748, one less for each app after the first |
| `port.ui.first` | 31000 | the web block; the entry point is this + 230; 31000 to 31768 |
| `port.postgres` | 32101 | the embedded PostgreSQL; 32000 to 32767 |
| `memory.canton` | 2048 + 256 per participant | Canton's heap limit, MiB; `0` for none |
| `memory.splice` | 1024 + 64 per participant | Splice's heap limit, MiB; `0` for none |
| `memory.pqs` | 512 | the heap limit of each unit's PQS, MiB; `0` for none |
| `memory.oidc` | 128 | Raposza OIDC's heap limit, MiB; `0` for none |
| `db.connections` | 8 | the database connections in each node's pool; `0` for the Splice bundle's own 32 |
| `jvm.processors` | 12 | the processors Canton, Splice, PQS and Raposza OIDC are told of at the most; `0` for the machine's |

**Memory.** Canton runs every participant in one process and Splice every
validator app in another, so their limits count the participants: the units
and the super validator. The limit is of the heap; a process holds its classes,
threads and buffers beside it, the last two by the number of processors. A
ledger that holds many contracts may need a larger `memory.canton`: when
Canton runs out of heap it ends, and `canton.out` in the run directory says `OutOfMemoryError`. Without an install
the defaults hold, and a heap limit in `JAVA_TOOL_OPTIONS` replaces those of
Canton and Splice. PostgreSQL's `max_connections` follows the participants and
`db.connections`.

**A user per page.** `<host>` is the first part of a page's name: with
`web.domain=demo.example`,

```properties
login.user=labnet
login.password=<the password>
login.seller.user=anna
login.buyer.user=bo
```

gives `seller.demo.example` the user `anna`, `buyer.demo.example` the user
`bo`, both with `login.password`, and every other page, the control page
among them, the user `labnet`. A unit's name covers the unit's front and its
participant's pages: `anna` also opens `seller-wallet.demo.example`. A
session opens its own user's pages only, and a page with a user of its own
asks for a sign-in of its own. The sign-in page of Raposza OIDC,
`oidc.<domain>`, opens to every user of the file. `wallet`, `ans`, `canton` and
`json-ledger-api` are names the participants share: such a page has its
participant's user. The start is refused when a user names a page the setup
does not have, when a password is stated without its user, or when one user
is stated with two passwords.

The start prints each front with its user, and with the password when the
file states one. A password LabNet made is not printed; it is told by its
shape, 32 characters of `A-Z a-z 0-9 _ -`, so one of your own of that shape
is not printed either.

The nodes' own ports - the participants' Ledger APIs among them - listen on
`127.0.0.1` whatever `web.bind` says.

A start with a port outside its range is refused.

The same bundle is unpacked as many times as wanted. Two installs run on one
machine at the same time when all three ports differ; keep 300 between two
blocks. The ports of a network are fixed when it is founded: to change them
later, start once with `--fresh`, which deletes that install's network.

**The secrets** the setup asks for are named in `labnet-<setup>/SECRETS.txt`
and written on each server into
`labnet-<setup>/home/labnet/secrets/<setup>.properties`.

`bin/unit.sh [name]` prints a systemd unit that runs the install as a
service; installing it is root's.

One wildcard DNS record, `*.<web.domain>`, takes the browsers of the network
to the server, and one wildcard certificate for the same name covers every
page. A public certificate authority gives a wildcard certificate only against
a DNS record, at every renewal again. A certificate it checks over HTTP names
every page instead, and is made anew when a setup gets another page.

**Behind nginx with https**, the way LabNet is run on a server: LabNet stays
on `web.bind=127.0.0.1`, the install's settings say `web.public.scheme=https`
and `web.public.port=443`, and nginx forwards every name under the domain to
the entry point, with the host the browser asked for and the scheme:

```nginx
server {
    listen 443 ssl;
    server_name *.demo.example;
    ssl_certificate     /etc/nginx/tls/demo.example.crt;
    ssl_certificate_key /etc/nginx/tls/demo.example.key;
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

Where SELinux is enforcing, as on Rocky Linux and Red Hat, nginx connects only
to a port labelled for it. Root labels the entry point's, once:

```
semanage port -a -t http_port_t -p tcp 31230
```

## Build

`./test.sh` builds the jar with its sources and javadoc jars, runs SpotBugs
and the tests. It needs JDK 21 and Maven; releases are built with Maven
3.9.16. The tests are unit tests: none starts a stack.

## Security

`SECURITY.md` says what LabNet does, what it exposes, and how to report a
vulnerability.

## Licence

Apache License 2.0 - `LICENSE`.
