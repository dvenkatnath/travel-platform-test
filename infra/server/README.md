# Deploying the demo on one server

This guide is for the engineer who sets up the travel platform demo on a single Linux server. You need no knowledge of the code. Everything runs in Docker, and you start it with one command.

**What you are deploying.** This is a white-label travel booking app that runs inside bank apps, plus a console for bank staff. The demo has three fictional banks (Aurora Bank, Meridian Bank and Saffron Finance). Each bank has its own look and its own separate database. Flight suppliers, the banks' sign-in, their loyalty points systems and card payments are all built-in mocks, so you need no outside accounts or keys and no real money moves. All names, customers and bookings are made up.

**What runs.** The demo is 14 containers:
- 4 Postgres databases: one shared configuration database plus one per bank.
- A workflow engine for bookings.
- 6 Java services.
- 2 small Node services.
- A Caddy web server that is the only thing exposed to the internet.

---

## 1. Server

| | Minimum | Recommended |
| --- | --- | --- |
| OS | Ubuntu 22.04 or 24.04 LTS, 64-bit (x86_64 or arm64) | same |
| CPU | 2 vCPU | 4 vCPU |
| Memory | 6 GB | 8 GB |
| Disk | 25 GB free | 40 GB |

Any cloud VM or on-premise machine works, for example AWS EC2 t3.large or Hetzner CX32.

**Network**
- Inbound, **domain mode** (recommended): open ports 80 and 443.
- Inbound, **IP mode** (quick test): open ports 80 and 8081.
- Outbound: the server must be able to reach Docker Hub, Maven Central (repo.maven.apache.org), the npm registry and GitHub while it builds.
- Close every other inbound port except SSH.

## 2. Install Docker

```bash
curl -fsSL https://get.docker.com | sudo sh
sudo usermod -aG docker "$USER"   # then log out and back in
docker compose version            # should print v2.x
```

## 3. Get the code

The repository is private. Accept the GitHub invitation that was emailed to you, then clone it with your own GitHub account:

```bash
sudo apt-get install -y git
git clone https://github.com/govindsandhu/travel-platform.git
cd travel-platform
```

When git asks for a password, use a GitHub personal access token with read access to this repository. You can create one at https://github.com/settings/tokens. You can also run `gh auth login` first.

## 4. Configure

Pick one of the two modes.

**Domain mode (recommended, HTTPS).** You need two host names, for example `travel.example.com` for the customer app and `console.example.com` for the bank console.
1. Point both names at the server with DNS A records, and wait until `ping travel.example.com` resolves to the server.
2. Run:

```bash
./infra/server/setup.sh --customer-domain travel.example.com --console-domain console.example.com
```

Caddy gets free Let's Encrypt certificates for both names the first time it starts.

**IP mode (quick test, plain HTTP).**

```bash
./infra/server/setup.sh --host 203.0.113.10      # the server's public IP or host name
```

`setup.sh` writes `infra/server/.env` with the public addresses, a fresh random secret for every database and service, and a **demo password**.
- It prints the password once, so note it down.
- Add `--password '<something>'` to choose the password yourself.
- Keep `.env` private and never commit it. It is already git-ignored.

## 5. Start

```bash
cd infra/server
docker compose up -d --build
```

The first build takes 5 to 15 minutes. Later starts take under a minute. The databases are created and the demo data is loaded automatically on first start.

## 6. Check it works

```bash
docker compose ps
```

Every service should show `running` and the databases `healthy`.
- `booking` may restart once or twice in the first minute while the workflow engine starts. That is normal.
- Then run `curl -s http://localhost/healthz`, which should print `ok`.

In a browser:
1. Open the customer app address. The browser asks for a user name and password: use `demo` and the demo password. The browser asks once for each of the two sites.
2. Open `<customer address>/sso/mock/login?bank=aurora&persona=asha`. You should see Aurora Bank's dark Premium home screen, with Asha's points balance.
3. Search for flights, pick a fare and pay with points plus the test card. You should get a confirmed booking with a PNR.
4. Open `<console address>/auth/mock/login?bank=aurora&staff=priya`. You should see the console, with a phone preview of the customer app on the right.

## 7. Demo addresses and logins

Replace `<customer>` and `<console>` with your addresses:
- Domain mode: `https://travel.example.com` and `https://console.example.com`.
- IP mode: `http://IP` and `http://IP:8081`.

**Customer app.** These links stand in for "open travel from the bank's app":

| Bank (theme) | Customer | Link |
| --- | --- | --- |
| Aurora Bank (Premium) | Asha, Infinite cardholder | `<customer>/sso/mock/login?bank=aurora&persona=asha` |
| Aurora Bank | Kabir, student fares | `<customer>/sso/mock/login?bank=aurora&persona=kabir` |
| Meridian Bank (Classic) | Rahul, Signature cardholder | `<customer>/sso/mock/login?bank=meridian&persona=rahul` |
| Meridian Bank | Vikram, private banking, senior citizen | `<customer>/sso/mock/login?bank=meridian&persona=vikram` |
| Saffron Finance (Vivid) | Meera, Gold cardholder | `<customer>/sso/mock/login?bank=saffron&persona=meera` |
| Saffron Finance | Arjun, armed forces fares | `<customer>/sso/mock/login?bank=saffron&persona=arjun` |

**Bank console.** Open `<console>` and pick a person, or use the link directly:

| Bank | Staff member | What they can change | Link |
| --- | --- | --- | --- |
| Aurora Bank | Priya Menon | everything | `<console>/auth/mock/login?bank=aurora&staff=priya` |
| Aurora Bank | Rahul Iyer | branding and layout only | `<console>/auth/mock/login?bank=aurora&staff=rahul` |
| Meridian Bank | Neha Kapoor | everything | `<console>/auth/mock/login?bank=meridian&staff=neha` |
| Meridian Bank | Karan Shah | search rules and suppliers | `<console>/auth/mock/login?bank=meridian&staff=karan` |
| Saffron Finance | Farah Qureshi | everything | `<console>/auth/mock/login?bank=saffron&staff=farah` |
| Saffron Finance | Dev Malhotra | read only | `<console>/auth/mock/login?bank=saffron&staff=dev` |

**Test payments.** On the payment screen, the bank's card "ending 4242" always succeeds. To show failures:
- Declined card: choose "Demo: a card that will be declined".
- Failed UPI payment: choose UPI with the id `fail@upi`.
- Airline rejects the booking: use the traveller surname `Soldout`.

In each failure case the points are returned automatically.

## 8. Everyday operations

All commands run from `infra/server`:

| Task | Command |
| --- | --- |
| Update to the latest code | `git pull && docker compose up -d --build` |
| See logs | `docker compose logs -f --tail 100 booking` (or any service name) |
| Restart everything | `docker compose restart` |
| Stop (keeps data) | `docker compose down` |
| Start again | `docker compose up -d` |
| Change the demo password only | `docker run --rm caddy:2 caddy hash-password --plaintext 'new-password'`, put the result in `.env` as `DEMO_PASSWORD_HASH='...'` (single quotes), then `docker compose up -d web` |
| **Wipe all demo data** and start fresh | `docker compose down -v && docker compose up -d` (deletes bookings and console changes) |

The server only holds made-up demo data, so backups are optional. To keep one, use `docker compose exec aurora-db pg_dump -U travel travel > aurora.sql`, and the same for `meridian-db`, `saffron-db` and `control-plane-db`.

### Connecting AerTicket (real flights)

Leave this alone until AerTicket has issued sandbox credentials. Then add to `.env`:

```bash
AERTICKET_ENABLED=true
AERTICKET_BASE_URL=https://dev-booking.elkanio.com/api   # AerTicket's dev environment
AERTICKET_REFRESH_TOKEN='...'                             # from AerTicket; keep it secret
AERTICKET_FARE_TYPES=PUBLISHED                            # optionally ,STUDENT,SENIOR_CITIZEN,ARMED_FORCES
```

Run `docker compose up -d supplier-gateway`. AerTicket then shows under Suppliers in each bank's console, switched off; switch it on for a bank to sell its flights there. Its bookings are real bookings in AerTicket's environment, paid from the AerTicket wallet.

## 9. Troubleshooting

| Symptom | Fix |
| --- | --- |
| `run ./setup.sh first` when starting | `.env` is missing. Run step 4. |
| `port is already allocated` | Something else uses port 80, 443 or 8081. Stop it (often nginx or apache: `sudo systemctl disable --now nginx`), or set `CUSTOMER_PORT`, `CONSOLE_PORT` or `HTTPS_PORT` in `.env`. In IP mode, also re-run `setup.sh --force` with the new address and rebuild. |
| Build fails with `429 Too Many Requests` or a timeout | A package registry is rate-limiting you. Wait a minute and run the same command again. Finished layers are cached. |
| HTTPS certificate errors in domain mode | Check that both DNS names point at this server, that ports 80 and 443 are open to the internet, then run `docker compose logs web`. |
| The console's phone preview stays blank | The public addresses in `.env` are wrong (for example the IP changed). Run `./setup.sh ... --force` with the right values, then `docker compose up -d --build`. `--force` also changes every secret and the demo password. |
| A Java service keeps restarting | Run `docker compose logs <service>`. "Killed" or an out-of-memory error means the server needs more RAM (see section 1). |
| "Please open travel from your bank app again" | The customer session expired after 30 minutes. Use a login link from section 7 again. |
| Anything else | Send `docker compose ps` and `docker compose logs --tail 200` to the person who sent you this guide. |

## 10. Security notes

- This is a demo. The mock sign-in lets anyone who passes the demo password act as any demo customer or staff member, so share the password only with people who should see the demo.
- Never load real customer, card or bank data into it.
- Only Caddy is exposed. The databases and services have no published ports.
- Secrets live only in `.env` on the server.
