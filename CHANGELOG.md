<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
<!-- Updated 2026-12-16T15:03:00Z for 0.5.0 -->
# Changelog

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
