<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
<!-- Updated 2026-12-16T15:03:00Z for 0.5.0, 2026-12-17T06:26:29Z for 0.5.1, 2026-12-21T08:44:32Z for 0.5.2, a user per page 2026-12-22T19:58:28Z, the memory 2026-12-23T11:08:48Z, one label before a domain 2026-12-23T14:42:27Z, a bundle of files by path 2026-12-23T14:43:13Z, a bundle's instructions 2026-12-23T20:14:28Z, a person's sign-in 2026-12-23T20:33:11Z, a server install 2026-12-24T08:32:55Z, released 2026-12-28T11:21:25Z -->
# Changelog

## 0.5.2 - 2026-12-28

A setup starts on a machine that has no Maven repository set and no Raposza
OIDC jar, an install states a login user per page, and a network takes less
memory.

- **Files named by Maven coordinate are fetched from Maven Central**, without
  a login, when `labnet/maven.properties` of the Raposza home names no
  repository. A repository that is named is still the only one asked.
- **Raposza OIDC is downloaded from Maven Central** when its jar is not on the
  machine: version 0.5.1, kept in `labnet/repository` of the Raposza home.
- **A login user per page**: `login.<host>.user`, and `login.<host>.password`
  when it is not `login.password`, in the install's `labnet.properties`. Each
  user opens only its own pages. The start prints each front with its user,
  and with the password when the file states one: up to 0.5.1 it said only
  where the password is. `WebLogin.isSignedIn` and `WebLogin.handle` are no
  longer public.
- **Less memory.** Canton, Splice, each unit's PQS and Raposza OIDC start with
  a heap limit, Canton's and Splice's by the number of participants; up to
  0.5.1 each took what the machine's memory allowed. Each node's database pool
  is 8 connections in place of the Splice bundle's 32. The four programs are
  told of 12 processors at the most, by which they size threads and buffers.
  An install sets them with `memory.canton`, `memory.splice`, `memory.pqs`,
  `memory.oidc`, `db.connections` and `jvm.processors`, a program with
  `LocalNetRunner.useMemory`. Canton ends when
  it runs out of heap.
- **A network of eight units and more comes up.** PostgreSQL refused its nodes
  connections above 1000; the number now follows the participants and the
  pools.
- **A LabNet that is stopped while it is still starting**, with Ctrl-C or by a
  service manager, stops what it had started. Up to 0.5.1 it left PostgreSQL,
  Canton and Splice running, and the next start was refused.
- **One wildcard certificate covers every page.** With a web domain a
  participant's wallet and name service are `<unit>-wallet.<domain>` and
  `<unit>-ans.<domain>`; up to 0.5.1 they were `<unit>.wallet.<domain>` and
  `<unit>.ans.<domain>`, which a certificate for `*.<domain>` does not cover.
  The names on `localhost` are unchanged. A front that takes the name of such a
  page is refused.
- **A server bundle packs files named by path**: `SetupBundle` takes a setup's
  DARs, jars and web fronts by path as well as by coordinate, so no Maven
  repository is needed. Up to 0.5.1 a path was refused. A program packs with
  `SetupBundle.pack`.
- **A server bundle says how to start it**: `instructions.md` at its top, for
  the setup it holds, step by step.
- **A person signs in at Raposza OIDC from another machine.** The entry point
  serves the provider's sign-in and sign-out as `oidc.<domain>`; an app server
  is given that address as `raposza.unit.oidc.browser-url`, and where its
  sign-in returns as `raposza.unit.oidc.redirect-url`, which is registered at
  the provider. A front named `oidc` is refused when the setup runs the
  provider.
- **A server install keeps PostgreSQL's programs in its own directory**,
  `run/tmp`, open to the account that runs it alone. Up to 0.5.1 they were
  under `/tmp`, where a server cleans away what is old and every account of the
  machine could replace them.
- **A newer server bundle can be unpacked over an install**: the start loads the
  jars of that bundle only and runs its Canton. Up to 0.5.1 it loaded every jar
  in `lib/`, the older LabNet's among them, and ran the Canton with the highest
  file name.
- **The ports an install may use are stated**, in the settings file LabNet
  writes and in the README. The file named first ports up to 0.5.1 that a setup
  is refused at. The README and a bundle's `instructions.md` say what SELinux
  needs behind nginx.
- **A guide from a workstation to a server**, `docs/workstation_to_server.md`:
  packing, copying, settings, certificate, nginx, the service, and a newer
  bundle.
- **Two messages name no other product**: the notice that PQS cannot be
  started (`PqsSpec.strNotice`) and the refusal of a snapshot written by
  another PostgreSQL major.

## 0.5.1 - 2026-12-17

Tightenings after a security assessment of 0.5.0, LabNet's login, an
install behind a reverse proxy with https, and reset to fresh with the init
file.

- **Reset to fresh and the init file**: the control page and the commands
  `reset fresh`, `load <file>` and `export <file>`. A reset to fresh deletes
  the cluster and founds a new network on the same units, DARs and users. An
  init file, format 1, names parties, users and first contracts; it loads
  once into a fresh network, each step sent as the user it names. An export
  writes the running network's parties and users as one, without contracts.

- **Every page LabNet serves asks for LabNet's login**: the entry point with
  the control page, the units' fronts and Splice's pages, and each
  participant's own page port. A form, `/_labnet/login`, and a session
  cookie; the user and the password are in the install's
  `labnet.properties`, or in `labnet/login.properties` of the Raposza home,
  written with a new password at the first start that finds none. The
  public constructor of `LocalNetWeb` takes the login.
- **Behind a reverse proxy with https**: `web.public.scheme` and
  `web.public.port` in the install's settings make every address a browser
  is given - a page's link, Splice's `config.js`, a sign-in's return
  address registered at the identity provider - the proxy's.

- **The nodes listen on `127.0.0.1`.** Up to 0.5.0 every port of the Canton
  and Splice nodes listened on every network interface, as the Splice bundle
  states them, so on a server the other machines of the network reached the
  participants' Ledger APIs directly, whatever `web.bind` said. On LabNet's
  own numbering each is now bound to `127.0.0.1`. The bundle's own numbering,
  which the Windows runner binds, is unchanged.
- **The control interface refuses a POST from a page of another origin**,
  with 403: a page of another site, open in a browser that reaches LabNet,
  could start and stop a setup's apps and reset it to a snapshot. A request
  without `Origin` and `Sec-Fetch-Site` is taken as before, and so is every
  GET. The entry point now states the host it was asked for as
  `X-Forwarded-Host` to everything it forwards to.
- **A Maven login is only sent over https**, or over http to this machine
  itself. A `user` in `maven.properties` with any other `url` refuses the
  setup before a request is sent.
- **A unit that runs PQS has a name of at most 37 characters**, refused
  where the description file is read. A longer one was refused after the
  network was up, with a message about a database prefix.

## 0.5.0 - 2026-12-16

LabNet runs a whole application setup from one description file, on a
workstation and on a server.

- **A setup from one file**, `<setup>.labnet.json`, format 2, started with
  `SetupRunner`: each unit as a participant with its DARs, users, app servers
  and web front; standalone apps; Raposza OIDC as the setup's identity
  provider; one entry point for everything web, Splice's own pages behind it.
  The units replace the bundle's app provider and app user.
- **Files by Maven coordinate**: a DAR, a jar or a web front named
  `<group>:<artifact>:<version>` is fetched before anything starts and kept
  under the Raposza home.
- **Secrets by reference**: the description file names a reference; the
  secret is in a file of the machine and reaches the app as an environment
  variable.
- **The provider's tokens on the participants**: a setup's participants
  verify the tokens of its identity provider beside the bundle's own, and an
  app server has a ledger user of its own.
- **PQS per unit**: a unit with `pqs` true gets scribe on its participant and
  a database of its own; its app servers are given its JDBC address.
- **The control page and its HTTP interface**: what runs, the logs, one app
  started, stopped or restarted on its own. The page follows Raposza Design
  and loads nothing from another host.
- **Snapshots**: taken, reset to and deleted on the control page while the
  setup stays up. `Snapshots` and `SnapshotRules` moved here from Raposza
  Tech; the snapshot format is unchanged.
- **The server bundle**: `SetupBundle` packs a setup with everything it
  needs into one `tar.gz` for a server without the Internet or a Maven
  repository. It is unpacked and started with `bin/start.sh`; nothing is
  installed, and it carries no secret.
- **An install's settings file**, `labnet.properties`: the web domain, the
  address the pages listen on and the three port blocks. Written with the
  defaults when it is not there. Two installs with different ports run on
  one machine at the same time. `SetupRunner` also takes `--web-domain` and
  `--install`.
- **The sequencer's BFT peer endpoint follows the port block** and binds
  `127.0.0.1`. It was the bundle's fixed 5010 on every interface, which is
  what kept a second LabNet from starting on the same machine. On a block
  numbering it is the first port + 8.
- PQS's classes (`ScribeProcess`, `PqsSpec`, `PqsOAuth`, `PqsInstallation`,
  `PqsInstallations`) moved here from Raposza Tech, under
  `com.raposza.labnet.pqs`.
- Splice 0.11.0 with Canton 3.8.1 is what the setups were run on.
- Built on `com.raposza:raposza-runtime` 0.10.0, which brings the app
  supervisor. New dependencies: `jackson-databind` 2.23.1, which reads the
  description file, and `com.raposza.design:raposza-design` 0.4.0, the
  control page's fonts, tokens and logo.

## 0.4.0 - 2026-12-13

First release of `com.raposza:raposza-labnet`, on Maven Central. LabNet was
Raposza Tech's LocalNetND until 2026-12-10.

- The classes moved out of Raposza Tech's `raposza-runtime` 0.7.0 and its
  Windows runner, under the package `com.raposza.labnet` and
  `com.raposza.labnet.win`.
- Built on `com.raposza:raposza-runtime` 0.8.0, and so on PostgreSQL 17.12. A
  kept cluster another PostgreSQL major created is refused before anything
  starts, with the way out: start with `--fresh`, or remove the cluster's
  directory. Nothing is migrated.
- The Splice directory is the key `dir.splice` in the Raposza settings file,
  read through raposza-runtime's `RaposzaHome`; blank or absent is
  `~/.splice`, as before.
- The web UIs can be served under a domain of a private network in place of
  `.localhost`, and bound to an address other machines reach: `--web-domain`
  and `--web-bind` on the command line, `LocalNetRunner.useWebHosting` for a
  caller. The default is unchanged: `.localhost` on `127.0.0.1`.
- Sources and javadoc jars beside the jar; the pom carries Central's
  metadata. Released by `.github/workflows/deploy.yml`, signed.
- SpotBugs runs in the build and fails it on a finding; the findings of the
  moved code are mended, and the four it is told to leave alone are named
  with their reasons in `spotbugs-exclude.xml`.
