#!/bin/sh
# Run from the project root while the stack is up.
set -e
ID=$(date +%s)
docker compose exec -T db psql -U tomato -d tomato -c "insert into orders(id,status,total) values($ID,'PLACED',100)"
BODY="{\"id\":\"evt_$ID\",\"type\":\"payment.succeeded\",\"data\":{\"order_id\":\"$ID\",\"amount\":100}}"
SIG=$(printf '%s.%s' "$ID" "$BODY" | openssl dgst -sha256 -hmac "${PAYMENT_WEBHOOK_SECRET:-whsec_aiopen_r2_test}" | awk '{print $NF}')
for i in 1 2; do curl -sS -X POST localhost:8080/api/payments/webhook -H "X-Signature: t=$ID,v1=$SIG" -H 'Content-Type: application/json' -d "$BODY"; echo; done
