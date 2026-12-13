# loyalty

Points balance for the app, and hold, commit and release for the booking saga, over each bank's own loyalty system (`LoyaltyAdapter` in `libs/java/loyalty-kit`). Holds no data itself: the bank's LMS is the record. Demo banks use the in-memory mock LMS (`connectors/loyalty/mock-lms`), which resets on restart.

| Method and path | Use |
| --- | --- |
| `GET /api/v1/members/{memberId}/points` | Available points, their rupee value and the programme |
| `POST /api/v1/points/holds` | Hold points (`memberId`, `points`, `idempotencyKey`) |
| `POST /api/v1/points/holds/{id}/commit` and `/release` | Spend or return held points |

Demo programmes: Aurora Points (₹0.50 each), Meridian Miles (₹0.40), Saffron Coins (₹1). Port 8086.
