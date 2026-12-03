#!/usr/bin/env bash
# Smoke test for CONTRACT §10 end-to-end flow against a running ExamGuard backend.
set -uo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080}"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

PASS_COUNT=0
FAIL_COUNT=0

report_step() {
  local name="$1"
  local ok="$2"
  local detail="${3:-}"
  if [[ "$ok" == "PASS" ]]; then
    PASS_COUNT=$((PASS_COUNT + 1))
    echo "[PASS] $name${detail:+ — $detail}"
  else
    FAIL_COUNT=$((FAIL_COUNT + 1))
    echo "[FAIL] $name${detail:+ — $detail}"
  fi
}

json_get() {
  local file="$1"
  local expr="$2"
  python3 - "$file" "$expr" <<'PY'
import json, sys
with open(sys.argv[1], 'r', encoding='utf-8') as f:
    data = json.load(f)
val = eval(sys.argv[2], {"__builtins__": {}}, {"data": data})
if val is None:
    print("")
elif isinstance(val, (dict, list)):
    print(json.dumps(val))
else:
    print(val)
PY
}

# 1. Login as seeded users
login_user() {
  local role="$1"
  local user="$2"
  local pass="$3"
  local jar="$TMP_DIR/$role.cookies"
  local out="$TMP_DIR/login_$role.json"
  local code
  code=$(curl -sS -o "$out" -w "%{http_code}" -c "$jar" -H "Content-Type: application/json" \
    -d "{\"username\":\"$user\",\"password\":\"$pass\"}" "$BASE_URL/api/auth/login")
  if [[ "$code" == "200" ]]; then
    report_step "login:$role" "PASS" "$user (HTTP $code)"
  else
    report_step "login:$role" "FAIL" "$user HTTP $code: $(cat "$out")"
  fi
}

login_user admin admin admin123
login_user proctor proctor1 proctor123
login_user candidate candidate1 cand123

# 2. Create exam
EXAM_OUT="$TMP_DIR/exam.json"
CODE=$(curl -sS -o "$EXAM_OUT" -w "%{http_code}" -b "$TMP_DIR/admin.cookies" -H "Content-Type: application/json" \
  -d '{"title":"Smoke Test Exam","description":"Automated monitor smoke check","durationMinutes":60,"noticeText":"This demo exam monitors only first-party page visibility and unexpected DOM elements on this page."}' \
  "$BASE_URL/api/exams")
if [[ "$CODE" == "201" ]]; then
  EXAM_ID=$(json_get "$EXAM_OUT" "data['id']")
  NOTICE_VER=$(json_get "$EXAM_OUT" "data['noticeVersion']")
  report_step "create_exam" "PASS" "examId=$EXAM_ID"
else
  report_step "create_exam" "FAIL" "HTTP $CODE: $(cat "$EXAM_OUT")"
  echo "Summary: $PASS_COUNT passed, $FAIL_COUNT failed"
  exit 1
fi

# 3. Assign proctor1 & candidate1, then activate exam
PROCTORS_OUT="$TMP_DIR/proctors.json"
CANDS_OUT="$TMP_DIR/cands.json"
C1=$(curl -sS -o "$PROCTORS_OUT" -w "%{http_code}" -b "$TMP_DIR/admin.cookies" "$BASE_URL/api/admin/users?q=proctor1")
C2=$(curl -sS -o "$CANDS_OUT" -w "%{http_code}" -b "$TMP_DIR/admin.cookies" "$BASE_URL/api/admin/users?q=candidate1")
if [[ "$C1" == "200" && "$C2" == "200" ]]; then
  PROCTOR_ID=$(json_get "$PROCTORS_OUT" "next(u['id'] for u in data['items'] if u['username']=='proctor1')")
  CAND_ID=$(json_get "$CANDS_OUT" "next(u['id'] for u in data['items'] if u['username']=='candidate1')")
  A1=$(curl -sS -o "$TMP_DIR/a1.json" -w "%{http_code}" -b "$TMP_DIR/admin.cookies" -H "Content-Type: application/json" \
    -d "{\"userId\":\"$PROCTOR_ID\",\"assignmentRole\":\"PROCTOR\"}" "$BASE_URL/api/exams/$EXAM_ID/assignments")
  A2=$(curl -sS -o "$TMP_DIR/a2.json" -w "%{http_code}" -b "$TMP_DIR/admin.cookies" -H "Content-Type: application/json" \
    -d "{\"userId\":\"$CAND_ID\",\"assignmentRole\":\"CANDIDATE\"}" "$BASE_URL/api/exams/$EXAM_ID/assignments")
  if [[ "$A1" == "201" && "$A2" == "201" ]]; then
    report_step "assign_users" "PASS" "proctor1 & candidate1 assigned"
  else
    report_step "assign_users" "FAIL" "HTTP $A1 / $A2"
  fi
else
  report_step "assign_users" "FAIL" "user lookup HTTP $C1 / $C2"
fi

ACT_OUT="$TMP_DIR/activate.json"
CODE=$(curl -sS -o "$ACT_OUT" -w "%{http_code}" -b "$TMP_DIR/admin.cookies" -H "Content-Type: application/json" \
  -d '{"status":"ACTIVE"}' "$BASE_URL/api/exams/$EXAM_ID/status")
if [[ "$CODE" == "200" ]]; then
  report_step "activate_exam" "PASS" "status=ACTIVE"
else
  report_step "activate_exam" "FAIL" "HTTP $CODE: $(cat "$ACT_OUT")"
fi

# 4. Start session
SESS_OUT="$TMP_DIR/session.json"
CODE=$(curl -sS -o "$SESS_OUT" -w "%{http_code}" -b "$TMP_DIR/candidate.cookies" -X POST "$BASE_URL/api/exams/$EXAM_ID/sessions")
if [[ "$CODE" == "200" || "$CODE" == "201" ]]; then
  SESSION_ID=$(json_get "$SESS_OUT" "data['sessionId']")
  report_step "start_session" "PASS" "sessionId=$SESSION_ID (HTTP $CODE)"
else
  report_step "start_session" "FAIL" "HTTP $CODE: $(cat "$SESS_OUT")"
  echo "Summary: $PASS_COUNT passed, $FAIL_COUNT failed"
  exit 1
fi

# 5. Ack notice
ACK_OUT="$TMP_DIR/ack.json"
CODE=$(curl -sS -o "$ACK_OUT" -w "%{http_code}" -b "$TMP_DIR/candidate.cookies" -H "Content-Type: application/json" \
  -d "{\"noticeVersion\":$NOTICE_VER}" "$BASE_URL/api/sessions/$SESSION_ID/ack-notice")
if [[ "$CODE" == "200" ]]; then
  report_step "ack_notice" "PASS" "version=$NOTICE_VER"
else
  report_step "ack_notice" "FAIL" "HTTP $CODE: $(cat "$ACK_OUT")"
fi

# 6. Post synthetic overlay batch
NOW_ISO=$(python3 -c 'import datetime; print(datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z")')
BATCH1=$(python3 -c 'import uuid; print(uuid.uuid4())')
SIG1_OUT="$TMP_DIR/sig1.json"
CODE=$(curl -sS -o "$SIG1_OUT" -w "%{http_code}" -b "$TMP_DIR/candidate.cookies" -H "Content-Type: application/json" \
  -d "{\"batchId\":\"$BATCH1\",\"clientSentAt\":\"$NOW_ISO\",\"signals\":[{\"type\":\"DOM_ELEMENT_ADDED\",\"clientTime\":\"$NOW_ISO\",\"seq\":1,\"payload\":{\"tag\":\"div\",\"selector\":\"body > div#smoke-overlay\",\"id\":\"smoke-overlay\",\"classes\":[],\"position\":\"fixed\",\"zIndex\":2147483647,\"opacity\":0.01,\"pointerEvents\":\"none\",\"coveragePct\":85.0,\"rect\":{\"x\":0,\"y\":0,\"w\":1280,\"h\":720},\"textLen\":0,\"attrs\":{},\"allowlisted\":false}}]}" \
  "$BASE_URL/api/sessions/$SESSION_ID/signals")
if [[ "$CODE" == "202" ]]; then
  report_step "post_overlay_batch" "PASS" "HTTP 202"
else
  report_step "post_overlay_batch" "FAIL" "HTTP $CODE: $(cat "$SIG1_OUT")"
fi

# 7. Poll proctor flags for HIGH flag
FLAG_ID=""
FLAG_COUNT=0
FLAGS_OUT="$TMP_DIR/flags.json"
for _ in $(seq 1 15); do
  CODE=$(curl -sS -o "$FLAGS_OUT" -w "%{http_code}" -b "$TMP_DIR/proctor.cookies" "$BASE_URL/api/exams/$EXAM_ID/flags?sessionId=$SESSION_ID")
  if [[ "$CODE" == "200" ]]; then
    FLAG_ID=$(python3 - "$FLAGS_OUT" <<'PY'
import json, sys
with open(sys.argv[1], 'r', encoding='utf-8') as f:
    items = json.load(f).get('items', [])
high = [x['id'] for x in items if x.get('severity') == 'HIGH']
print(high[0] if high else "")
PY
)
    FLAG_COUNT=$(json_get "$FLAGS_OUT" "len(data.get('items', []))")
    if [[ -n "$FLAG_ID" ]]; then
      break
    fi
  fi
  sleep 0.3
done

if [[ -n "$FLAG_ID" ]]; then
  report_step "assert_high_flag" "PASS" "flagId=$FLAG_ID (total=$FLAG_COUNT)"
else
  report_step "assert_high_flag" "FAIL" "No HIGH flag observed via proctor API"
fi

# 8. Post benign batch (allowlisted toast)
NOW_ISO2=$(python3 -c 'import datetime; print(datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%S.%f")[:-3] + "Z")')
BATCH2=$(python3 -c 'import uuid; print(uuid.uuid4())')
SIG2_OUT="$TMP_DIR/sig2.json"
CODE=$(curl -sS -o "$SIG2_OUT" -w "%{http_code}" -b "$TMP_DIR/candidate.cookies" -H "Content-Type: application/json" \
  -d "{\"batchId\":\"$BATCH2\",\"clientSentAt\":\"$NOW_ISO2\",\"signals\":[{\"type\":\"DOM_ELEMENT_ADDED\",\"clientTime\":\"$NOW_ISO2\",\"seq\":2,\"payload\":{\"tag\":\"div\",\"selector\":\"body > div.toast\",\"id\":\"\",\"classes\":[\"toast\"],\"position\":\"fixed\",\"zIndex\":2000,\"opacity\":1.0,\"pointerEvents\":\"auto\",\"coveragePct\":3.0,\"rect\":{\"x\":10,\"y\":10,\"w\":200,\"h\":40},\"textLen\":24,\"attrs\":{\"data-exam-ui\":\"toast\"},\"allowlisted\":true}}]}" \
  "$BASE_URL/api/sessions/$SESSION_ID/signals")
if [[ "$CODE" == "202" ]]; then
  report_step "post_benign_batch" "PASS" "HTTP 202"
else
  report_step "post_benign_batch" "FAIL" "HTTP $CODE: $(cat "$SIG2_OUT")"
fi

# 9. Assert no new flag
sleep 1
FLAGS2_OUT="$TMP_DIR/flags2.json"
CODE=$(curl -sS -o "$FLAGS2_OUT" -w "%{http_code}" -b "$TMP_DIR/proctor.cookies" "$BASE_URL/api/exams/$EXAM_ID/flags?sessionId=$SESSION_ID")
if [[ "$CODE" == "200" ]]; then
  FLAG_COUNT2=$(json_get "$FLAGS2_OUT" "len(data.get('items', []))")
  if [[ "$FLAG_COUNT2" == "$FLAG_COUNT" && "$FLAG_COUNT2" -ge 1 ]]; then
    report_step "assert_no_new_flag" "PASS" "flagCount stayed $FLAG_COUNT2"
  else
    report_step "assert_no_new_flag" "FAIL" "flagCount before=$FLAG_COUNT after=$FLAG_COUNT2"
  fi
else
  report_step "assert_no_new_flag" "FAIL" "HTTP $CODE"
fi

# 10. Review the flag
if [[ -n "$FLAG_ID" ]]; then
  REV_OUT="$TMP_DIR/review.json"
  CODE=$(curl -sS -o "$REV_OUT" -w "%{http_code}" -b "$TMP_DIR/proctor.cookies" -X PATCH -H "Content-Type: application/json" \
    -d '{"status":"CONFIRMED","note":"Reviewed synthetic overlay cue during smoke test."}' \
    "$BASE_URL/api/flags/$FLAG_ID/review")
  if [[ "$CODE" == "200" ]]; then
    report_step "review_flag" "PASS" "flagId=$FLAG_ID reviewed"
  else
    report_step "review_flag" "FAIL" "HTTP $CODE: $(cat "$REV_OUT")"
  fi
else
  report_step "review_flag" "FAIL" "skipped because no flagId"
fi

# 11. Fetch timeline
TL_OUT="$TMP_DIR/timeline.json"
CODE=$(curl -sS -o "$TL_OUT" -w "%{http_code}" -b "$TMP_DIR/proctor.cookies" "$BASE_URL/api/sessions/$SESSION_ID/timeline")
if [[ "$CODE" == "200" ]]; then
  TL_LEN=$(json_get "$TL_OUT" "len(data)")
  if [[ "$TL_LEN" -ge 1 ]]; then
    report_step "fetch_timeline" "PASS" "$TL_LEN timeline items"
  else
    report_step "fetch_timeline" "FAIL" "empty timeline"
  fi
else
  report_step "fetch_timeline" "FAIL" "HTTP $CODE: $(cat "$TL_OUT")"
fi

echo "Summary: $PASS_COUNT passed, $FAIL_COUNT failed"
[[ "$FAIL_COUNT" -eq 0 ]]
