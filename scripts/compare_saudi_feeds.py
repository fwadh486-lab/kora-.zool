"""Read-only SportScore/API-Football coverage probe. No keys or raw responses in output."""
import argparse
import json
import os
import re
from datetime import date, datetime
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

WORKER = "https://korazol-push.fwadh486.workers.dev"
API = "https://v3.football.api-sports.io"
ORIGIN = "https://fwadh486-lab.github.io"

def get(host, path, query, headers):
    try:
        req = Request(host + path + "?" + urlencode(query), headers=headers)
        with urlopen(req, timeout=15) as r:
            return json.load(r)
    except HTTPError as e:
        return {"probe_error": f"http_{e.code}"}
    except (URLError, TimeoutError, ValueError):
        return {"probe_error": "unavailable"}

def api_error(result):
    if result.get("probe_error"):
        return result["probe_error"]
    if result.get("errors"):
        msg = str(result["errors"]).lower()
        return "account_suspended" if "suspended" in msg else "plan_restricted" if "plan" in msg else "provider_rejected"
    return None if isinstance(result.get("response"), list) else "invalid_response"

def team(name):
    return re.sub(r"(?:fc|sfc|sc)$", "", re.sub(r"[^a-z]", "", name.lower()))

def utc_time(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()

def candidates(match, rows):
    return [r for r in rows if
            r["league"]["country"] == "Saudi-Arabia" and r["league"]["name"] == "Super Cup"
            and team(r["teams"]["home"]["name"]) == team(match["home"])
            and team(r["teams"]["away"]["name"]) == team(match["away"])
            and abs(utc_time(r["fixture"]["date"]) - utc_time(match["date"])) <= 15*60]

def compare(day, key):
    current = get(WORKER, "/fixtures", {"date": day}, {"Origin": ORIGIN})
    matches = [r for r in current.get("matches", []) if r.get("league") == "sasc"]
    result = {"date": day, "current": current.get("probe_error") or ("partial" if current.get("partial") or current.get("stale") else "ok"),
              "fixtures": [{k:m.get(k) for k in ("id","home","away","date","status","homeScore","awayScore")} for m in matches]}
    if not key:
        result["alternative"] = "missing_credentials"
        return result
    headers = {"x-apisports-key": key, "Accept": "application/json"}
    alt = get(API, "/fixtures", {"date": day, "timezone": "UTC"}, headers)
    result["alternative"] = api_error(alt) or "ok"
    if result["alternative"] != "ok":
        return result
    for match, out in zip(matches, result["fixtures"]):
        hits = candidates(match, alt["response"])
        out["alternativeExactMatches"] = len(hits)
        if len(hits) != 1:
            continue
        hit = hits[0]
        out["alternativeStatus"] = hit["fixture"]["status"]["short"]
        out["alternativeScore"] = [hit["goals"]["home"], hit["goals"]["away"]]
        if out["alternativeStatus"] in ("NS", "TBD", "PST", "CANC"):
            continue
        detail = get(API, "/fixtures", {"id": hit["fixture"]["id"]}, headers)
        out["alternativeDetail"] = api_error(detail) or "ok"
        if out["alternativeDetail"] == "ok" and len(detail["response"]) == 1:
            d = detail["response"][0]
            goals = [e for e in d.get("events", []) if e.get("type") == "Goal" and e.get("detail") != "Missed Penalty"]
            out.update(goalEvents=len(goals), namedScorers=sum(bool(e.get("player", {}).get("id")) for e in goals),
                       namedAssists=sum(bool(e.get("assist", {}).get("id")) for e in goals),
                       varEvents=sum(e.get("type") == "Var" for e in d.get("events", [])),
                       startingXI=[len(x.get("startXI", [])) for x in d.get("lineups", [])])
    return result

if __name__ == "__main__":
    cli = argparse.ArgumentParser()
    cli.add_argument("dates", nargs="+", type=date.fromisoformat)
    args = cli.parse_args()
    print(json.dumps([compare(str(day), os.environ.get("API_FOOTBALL_KEY")) for day in args.dates], indent=2))
