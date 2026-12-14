# aerticket

AerTicket (India) flights connector. See [ADR 0010](../../../docs/adr/0010-aerticket-connector.md) for how AerTicket's sessions, polled search, asynchronous ticketing and booking requirements map onto the connector contract.

```bash
./gradlew :aerticket:test     # against the in-process stand-in (AerTicketStandIn)

# Certification against AerTicket's dev environment (books and cancels sandbox tickets):
AERTICKET_REFRESH_TOKEN=... ./gradlew :aerticket:test --tests '*SandboxTest'
```

Enable in the supplier gateway with `AERTICKET_ENABLED=true` and `AERTICKET_REFRESH_TOKEN`; optional `AERTICKET_BASE_URL` (defaults to the dev environment) and `AERTICKET_FARE_TYPES` (default `PUBLISHED`; add `STUDENT`, `SENIOR_CITIZEN`, `ARMED_FORCES`). A bank's own AerTicket account can be passed per call as the `refreshToken` credential.

The stand-in picks scenarios by the first traveller's surname: `Soldout` (airline refuses), `Slow` (ticketing stays in progress), `Softfail` (pending, settled later), `Fareup` / `Faredown` / `Timechange` (book breaks).
