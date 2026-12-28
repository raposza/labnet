<!-- Copyright (c) 2026 bentzn -->
<!-- SPDX-License-Identifier: Apache-2.0 -->
<!-- Author Claude/bentzn -->
<!-- Generated 2026-12-24T08:34:15Z, the commands of the move 2026-12-24T08:45:10Z -->
# From a workstation to a server

How a setup that runs on a workstation is moved to a server, where it runs as
a service behind nginx with https. These are the steps of a move made on
2026-12-24, from Linux Mint Debian Edition 6 to Rocky Linux 9.8 with SELinux
enforcing, with three participants and five apps.

In the examples the setup is `demo` and the domain `demo.example`. The name of
your setup takes the place of `demo` in `labnet-demo`, `demo.labnet.json` and
`demo.properties`. LabNet belongs on a private network, never on the Internet:
`SECURITY.md`.

```
browser --https 443--> nginx, one server block for *.demo.example
                         --http--> 127.0.0.1:31230, LabNet's entry point
                                     by host name: the fronts, the control
                                     page, the wallets, Splice's pages
                       everything else of LabNet is on 127.0.0.1 only
```

## What goes along, and what does not

| | Goes along |
| --- | --- |
| Everything that runs: LabNet, Java, PostgreSQL, Splice, Canton, Raposza OIDC, scribe | yes, in the bundle |
| The description file, and every DAR, jar and web front it names | yes, in the bundle |
| The ledger, its contracts and the snapshots | no: the server founds a network of its own, with new party ids |
| Parties and users made while it ran | as an init file, step 9 |
| Secrets | no: they are written on the server, step 5 |
| The domain, the ports, LabNet's login | no: they are the server's own, step 5 |

## The server

* Linux on the same kind of processor as the workstation. The Java and the
  PostgreSQL in the bundle are the workstation's; they ran on a server with an
  older glibc, 2.34 after 2.36. When the packed Java does not start on a server,
  pack with `--no-java`, and the server's own Java 21 is used.
* 8 GB of memory free for three participants and five small apps: that setup
  peaked at 6.4 GB. README.md, *Memory*, has the limits.
* An account with sudo, and nginx. No Maven, no Docker, no database, and no way
  to the Internet.
* Free ports. `ss -Hltn` lists those taken. LabNet's defaults begin at 30010,
  31000 and 32101; step 5 changes them.

The commands from step 3 on are for the server, as the account with sudo. Run
`sudo -v` by itself first: a password prompt swallows lines pasted after it.

## 1. Pack the setup, on the workstation

Run the setup to the end there first. Then, with LabNet and its dependencies on
the classpath:

```
java com.raposza.labnet.SetupBundle demo.labnet.json
```

A program that runs LabNet inside it may have a command of its own for this,
built on `SetupBundle.pack`; the file is the same. It is
`labnet-demo.tar.gz`, about 1.6 GB. The description file names Splice by its
version, not by a directory. The last lines printed give the file's sha256.

## 2. Copy it to the server

```
scp labnet-demo.tar.gz <account>@<server>:
```

`sha256sum labnet-demo.tar.gz` on the server gives the sha256 of step 1.

## 3. DNS and the certificate

**DNS.** The record `*.demo.example` leads to the server.

**A wildcard certificate** for `*.demo.example` covers every page. A company's
own certificate authority gives one; a public one asks for a DNS record for it,
at every renewal again. With one at hand, go to step 4.

**A certificate over HTTP** lists every page's name instead, and is what the
move was made with. The certificate authority has to reach port 80 of the
server. nginx answers it from a directory of its own:

```
sudo mkdir -p /var/www/labnet-demo/.well-known/acme-challenge
sudo restorecon -R /var/www/labnet-demo
sudo tee /etc/nginx/conf.d/labnet-demo.conf > /dev/null << 'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name *.demo.example;
    location /.well-known/acme-challenge/ { root /var/www/labnet-demo; }
    location / { return 301 https://$host$request_uri; }
}
EOF
sudo nginx -t && sudo systemctl reload nginx
```

`restorecon` is for SELinux: without it nginx may not read the directory, and
every name answers 403. Leave it out where there is no SELinux.

The names are LabNet's fixed pages and those of the description file:

| Name before `.demo.example` | Page |
| --- | --- |
| `labnet` | the control page |
| `oidc` | the sign-in at Raposza OIDC |
| each `web.host` in the description file | the units' fronts and the standalone apps' pages |
| `<unit>-wallet`, `<unit>-ans` | a participant's wallet and name service |
| `sv`, `scan`, `sv-wallet` | the super validator's pages |
| `wallet`, `ans`, `canton`, `json-ledger-api` | names the participants share |

This reads them out of the bundle and asks for the certificate, with a dry run
first, since failed attempts are limited:

```
DOMAIN=demo.example
NAMES=$(tar xzOf ~/labnet-demo.tar.gz --occurrence=1 labnet-demo/setups/demo.labnet.json | python3 -c '
import json, sys
d = json.load(sys.stdin)
n = ["labnet", "oidc", "sv", "scan", "sv-wallet", "wallet", "ans", "canton", "json-ledger-api"]
n += [u["name"] + e for u in d["units"] for e in ("-wallet", "-ans")]
n += [x["web"]["host"] for x in d["units"] + d.get("standalone", []) if "web" in x]
print(" ".join("-d %s.%s" % (x, sys.argv[1]) for x in dict.fromkeys(n)))' "$DOMAIN")
CERT="sudo certbot certonly --webroot -w /var/www/labnet-demo --cert-name $DOMAIN $NAMES"
$CERT --dry-run && $CERT --deploy-hook 'systemctl reload nginx'
```

certbot renews it by itself. A setup that gets another page needs the last
block again.

## 4. The account and the install

```
sudo useradd --system --no-create-home --home-dir /opt/labnet --shell /sbin/nologin labnet
sudo install -d -o labnet -g labnet -m 0750 /opt/labnet
sudo -u labnet tar xzf - -C /opt/labnet < ~/labnet-demo.tar.gz
sudo restorecon -R /opt/labnet
```

Everything LabNet reads and writes is then in `/opt/labnet/labnet-demo`, the
unpacked programs of PostgreSQL included.

## 5. The settings and the secrets

The settings, before the first start:

```
sudo -u labnet tee /opt/labnet/labnet-demo/labnet.properties > /dev/null << 'EOF'
web.domain=demo.example
web.bind=127.0.0.1
web.public.scheme=https
web.public.port=443
port.first=30010
port.ui.first=31000
port.postgres=32101
login.user=labnet
EOF
```

The ports have to stay in their ranges: `port.first` in 30000 to 30748, one
less for each app after the first, `port.ui.first` in 31000 to 31768,
`port.postgres` in 32000 to 32767. They are fixed when the network is founded, so
choose them now. The entry point is `port.ui.first` + 230; where it is not 31230,
put it in the place of 31230 below. README.md, *A server*, has every setting, a
user per page among them.

The secrets the setup asks for are named by
`sudo cat /opt/labnet/labnet-demo/SECRETS.txt`. When there are any, make their
file and write one line for each into it, `<reference>=<secret>`, a `:` or a `=`
inside a reference written `\:` or `\=`:

```
sudo -u labnet install -d -m 0700 /opt/labnet/labnet-demo/home/labnet/secrets
sudo -u labnet install -m 0600 /dev/null /opt/labnet/labnet-demo/home/labnet/secrets/demo.properties
sudo vi /opt/labnet/labnet-demo/home/labnet/secrets/demo.properties
```

## 6. The first start, by hand

```
sudo -u labnet /opt/labnet/labnet-demo/bin/start.sh
```

It took three minutes. It is up when it prints `=== demo is UP`; the lines above
name the fronts, each with its user. When it does not start, the last lines say
why, and the logs are in `run/setup-demo/` of the install. Leave it running for
step 7. Ctrl-C stops it and keeps the ledger.

## 7. nginx

`/etc/nginx/conf.d/labnet-demo.conf`, in place of what step 3 wrote there:

```nginx
server {
    listen 80;
    listen [::]:80;
    server_name *.demo.example;
    location /.well-known/acme-challenge/ { root /var/www/labnet-demo; }
    location / { return 301 https://$host$request_uri; }
}

server {
    listen 443 ssl;
    listen [::]:443 ssl;
    server_name *.demo.example;

    ssl_certificate     /etc/letsencrypt/live/demo.example/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/demo.example/privkey.pem;

    location / {
        proxy_pass http://127.0.0.1:31230;
        proxy_set_header Host $http_host;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_buffering off;
    }
}
```

With a certificate of another origin the two `ssl_certificate` lines name its
files, and the line for `acme-challenge` is left out.

**When port 443 is reached from further than the network LabNet is for**, let
nginx answer the addresses you name and nobody else, above `location /`:

```nginx
    allow <address>;
    deny all;
```

One `allow` line per address. Every other address gets a 403. Not `auth_basic`:
it takes the `Authorization` header, which Splice's pages use for their token.

Where SELinux is enforcing - `getenforce` says so - nginx connects only to a
port labelled for it. Without the label it answers 502. `semanage` is in the
package `policycoreutils-python-utils`:

```
sudo semanage port -a -t http_port_t -p tcp 31230
```

Then:

```
sudo nginx -t && sudo systemctl reload nginx
```

Open `https://labnet.demo.example` from another machine and sign in. The user
and the password, which the first start made, are printed by:

```
sudo grep login /opt/labnet/labnet-demo/labnet.properties
```

The control page leads to every other page.

## 8. The service

Stop the start of step 6 with Ctrl-C. Then:

```
sudo -u labnet /opt/labnet/labnet-demo/bin/unit.sh > ~/labnet-demo.service
sudo install -m 0644 ~/labnet-demo.service /etc/systemd/system/labnet-demo.service
sudo systemctl daemon-reload && sudo systemctl start labnet-demo
journalctl -u labnet-demo -f
```

`sudo systemctl enable labnet-demo` starts it with the server too. A stop, by
`sudo systemctl stop labnet-demo`, keeps the ledger and leaves no process.

What to look at:

| Command | Shows |
| --- | --- |
| `sudo ss -Hltne \| grep "uid:$(id -u labnet) "` | every port of LabNet, on 127.0.0.1 only |
| `sudo systemctl restart labnet-demo` | the same contracts afterwards |
| `sudo systemctl stop labnet-demo; pgrep -u labnet -a` | nothing: no process is left |

## 9. Bring parties and users along

The units, their DARs and the users the description file names are on the
server already. Parties and users that were made while the setup ran on the
workstation go along as an init file: on the workstation's control page,
*Export init file*; on the server's, *Load init file*. It is loaded once, into
a network nothing was loaded into before. Contracts are not in an export.

## A newer bundle

It is unpacked over the install:

```
sudo systemctl stop labnet-demo
sudo -u labnet tar xzf - -C /opt/labnet < ~/labnet-demo.tar.gz
sudo restorecon -R /opt/labnet
sudo systemctl start labnet-demo
```

The settings, the secrets, the ledger and the snapshots stay: no bundle carries
them.

## Take it away

This deletes the install with its ledger and cannot be undone:

```
sudo systemctl stop labnet-demo
sudo rm /etc/systemd/system/labnet-demo.service /etc/nginx/conf.d/labnet-demo.conf
sudo systemctl daemon-reload
sudo nginx -t && sudo systemctl reload nginx
sudo semanage port -d -t http_port_t -p tcp 31230
sudo certbot delete --cert-name demo.example
sudo userdel labnet
sudo rm -rf /opt/labnet /var/www/labnet-demo
```
