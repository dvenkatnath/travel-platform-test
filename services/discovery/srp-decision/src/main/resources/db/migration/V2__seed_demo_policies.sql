-- Demo policies: three banks, three strategies, so the same search ranks and prices differently.

INSERT INTO srp_policy (tenant_id, policy_json) VALUES ('aurora', '{
  "strategy": "BALANCED",
  "defaultMarkup": {"name": "Standard", "percent": 3, "fixedInr": 99},
  "markupRules": [
    {"name": "Metro routes", "match": {"origin": "DEL", "destination": "BOM"}, "percent": 2.5, "fixedInr": 99}
  ],
  "promotions": [
    {"id": "aurora-card-300", "label": "₹300 off with Aurora card", "fixedOffInr": 300, "fundedBy": "BANK"}
  ],
  "guardrails": {"minMarginInr": 100, "maxMarkupPercent": 8, "maxTopPickPremiumPercent": 10}
}');

INSERT INTO srp_policy (tenant_id, policy_json) VALUES ('meridian', '{
  "strategy": "CUSTOMER_FIRST",
  "defaultMarkup": {"name": "Standard", "percent": 1.5, "fixedInr": 49},
  "markupRules": [
    {"name": "Private banking: no markup", "match": {"segment": "PRIVATE"}, "percent": 0, "fixedInr": 0}
  ],
  "promotions": [
    {"id": "meridian-card-750", "label": "₹750 off with Meridian card", "fixedOffInr": 750, "fundedBy": "BANK"}
  ],
  "guardrails": {"minMarginInr": 0, "maxMarkupPercent": 5, "maxTopPickPremiumPercent": 5}
}');

INSERT INTO srp_policy (tenant_id, policy_json) VALUES ('saffron', '{
  "strategy": "MARGIN_FIRST",
  "defaultMarkup": {"name": "Standard", "percent": 4, "fixedInr": 149},
  "markupRules": [],
  "promotions": [
    {"id": "saffron-festive", "label": "Festive sale: 5% off", "percentOff": 5, "maxOffInr": 400, "fundedBy": "PLATFORM"}
  ],
  "guardrails": {"minMarginInr": 120, "maxMarkupPercent": 9, "maxTopPickPremiumPercent": 10}
}');
