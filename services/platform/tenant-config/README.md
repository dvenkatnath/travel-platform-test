# tenant-config

Each bank's look and home layout, in the shared control-plane database. See [ADR 0004](../../../docs/adr/0004-tenant-experience-config.md).

```bash
make up                                  # control-plane Postgres on :5432
./gradlew :tenant-config:bootRun         # http://localhost:8081, migrates and seeds the demo banks
```

| Method and path | Use |
| --- | --- |
| `GET /api/v1/tenants` | List banks |
| `GET /api/v1/tenants/{id}/experience` | Branding, effective fonts and active layout for the customer app (ETag) |
| `GET` / `PUT /api/v1/tenants/{id}/branding` | Read or replace colours, logo, fonts, points name |
| `PUT /api/v1/tenants/{id}/theme` | `{"theme":"VIVID","applyPresetLayout":true}` switches theme in one call |
| `GET /api/v1/tenants/{id}/layouts` | Layout history, newest first |
| `POST /api/v1/tenants/{id}/layouts` | `{"widgets":["GREET","SEARCH",...],"note":"..."}` publishes and activates a new version |
| `POST /api/v1/tenants/{id}/layouts/{version}/activate` | Roll back to an earlier version |

Errors are RFC 9457 problem JSON with a readable `detail`, for example a primary colour too light for white text.

## How fares show points

`branding.pointsDisplay` is `{ "mode": "OFF_FARE" | "EARN", "earnPercent": "3" }` (default money
off, 2%). The customer app turns it into a line on each fare: money off uses the live balance;
earn uses points = amount paid x earnPercent / 100 / rupees per point, where rupees per point comes
from the bank's loyalty system (loyalty service), never from here. Set from the console's Branding
page. Migration `V4__points_display.sql` (Meridian demo bank shows earning at 3%).
