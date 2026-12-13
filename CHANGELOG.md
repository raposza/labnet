<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-13T17:30:20Z -->
# Changelog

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
