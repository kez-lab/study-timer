"""Authenticated focus ledger, purchases and consent-scoped snapshots."""
import json
import re
import sqlite3
from contextlib import closing
from datetime import datetime, timedelta, timezone
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from accounts import (Problem, authenticate, change_friend, nickname, profile, require, sign_in)

PRICES = {"bunny": 0, "otter": 5, "owl": 25, "fox": 60}
FOCUS_PATH = re.compile(r"/v1/sessions/([0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})")


def to_record(row):
    result = dict(id=row["id"], seconds=row["seconds"], endedAtMs=row["ended"])
    if row["spans"]:
        result["spans"] = json.loads(row["spans"])
    return result


def intervals(record):
    end = record["endedAtMs"]
    return record.get("spans", [{"startMs": end - record["seconds"] * 1000, "endMs": end}])


def save(db, owner, key, data, now):
    require(set(data) in ({"seconds", "endedAtMs"}, {"seconds", "endedAtMs", "spans"}))
    seconds, end = data["seconds"], data["endedAtMs"]
    require(type(seconds) is int and 1 <= seconds <= 5940 and type(end) is int
            and 0 < end <= now + 60_000, "invalid_session")
    spans = intervals(data)
    require(isinstance(spans, list) and 1 <= len(spans) <= 1024, "invalid_intervals")
    last, total = 0, 0
    for span in spans:
        require(isinstance(span, dict) and set(span) == {"startMs", "endMs"}
                and all(type(x) is int for x in span.values())
                and last <= span["startMs"] < span["endMs"], "invalid_intervals")
        last = span["endMs"]
        total += last - span["startMs"]
    require(last == end and total == seconds * 1000, "invalid_intervals")
    record = dict(data, id=key)
    old = db.execute("SELECT * FROM focus WHERE owner=? AND id=?", (owner, key)).fetchone()
    if old:
        require(to_record(old) == record, "conflict", 409)
        return 200, record
    db.execute("INSERT INTO focus(owner,id,ended,seconds,spans) VALUES(?,?,?,?,?)",
               (owner, key, end, seconds, json.dumps(spans) if "spans" in data else None))
    return 201, record


def study_ms(db, owner, start=0, end=2**63-1):
    # Multiple devices may report overlapping intervals for the same account.
    rows = db.execute("SELECT * FROM focus WHERE owner=? AND ended>?", (owner, start))
    spans = sorted((s["startMs"], s["endMs"]) for r in rows for s in intervals(to_record(r)))
    cursor, total = start, 0
    for left, right in spans:
        total += max(0, min(right, end) - max(left, cursor))
        cursor = max(cursor, right)
    return total


def wallet(db, owner):
    seconds = study_ms(db, owner) // 1000
    items = db.execute("SELECT character,cost FROM purchases WHERE owner=?", (owner,)).fetchall()
    equipped = db.execute("SELECT equipped FROM accounts WHERE id=?", (owner,)).fetchone()[0]
    return dict(points=seconds // 60 - sum(r["cost"] for r in items), earnedSeconds=seconds,
                owned=["bunny"] + [r["character"] for r in items], equipped=equipped)


def shop(db, owner, data):
    require(data.keys() == {"character", "action"})
    item = data["character"]
    require(isinstance(item, str) and item in PRICES and data["action"] in ("buy", "equip"))
    current = wallet(db, owner)
    if data["action"] == "buy":
        if item not in current["owned"]:
            require(current["points"] >= PRICES[item], "insufficient_points", 409)
            db.execute("INSERT INTO purchases VALUES(?,?,?)", (owner, item, PRICES[item]))
    else:
        require(item in current["owned"], "not_owned", 403)
        db.execute("UPDATE accounts SET equipped=? WHERE id=?", (item, owner))
    return wallet(db, owner)


def boundaries(name, now):
    require(isinstance(name, str) and len(name) <= 80, "invalid_zone")
    offset = re.fullmatch(r"(?:GMT|UTC)?([+-])(\d{2}):(\d{2})", name)
    try:
        if offset:
            sign, hours, minutes = offset.groups()
            zone = timezone(timedelta(hours=int(hours), minutes=int(minutes)) * (-1 if sign == "-" else 1))
        else:
            zone = ZoneInfo(name)
    except (ZoneInfoNotFoundError, ValueError):
        raise Problem(400, "invalid_zone") from None
    today = datetime.fromtimestamp(now / 1000, zone).replace(hour=0, minute=0, second=0, microsecond=0)
    monday = today - timedelta(days=today.weekday())
    return [int(d.timestamp() * 1000) for d in (monday, today, today + timedelta(days=1))]


def summary(db, person, dates, now):
    monday, today, tomorrow = dates
    week_ms = study_ms(db, person["id"], monday, tomorrow)
    today_ms = study_ms(db, person["id"], today, tomorrow)
    last = db.execute("SELECT activity,until_ms FROM tokens WHERE owner=? AND expires>? AND seen>? "
                      "ORDER BY (activity != 'idle' AND until_ms>?) DESC, seen DESC, rowid DESC LIMIT 1",
                      (person["id"], now, now - 25_000, now)).fetchone()
    state = "offline" if not last else (last["activity"] if now < last["until_ms"] else "idle")
    return dict(id=person["id"], nickname=person["nickname"], character=person["equipped"],
                state=state, todayMs=today_ms, weekMs=week_ms)


def dashboard(db, owner, key, data, now):
    activity = data.get("activity")
    remaining = data.get("remainingMs")
    require(activity in ("idle", "studying", "resting") and type(remaining) is int
            and 0 <= remaining <= 5_940_000)
    dates = boundaries(data.get("zone"), now)
    db.execute("UPDATE tokens SET seen=?,activity=?,until_ms=? WHERE digest=?",
               (now, activity, now + remaining, key))
    me = db.execute("SELECT * FROM accounts WHERE id=?", (owner,)).fetchone()
    members, incoming, outgoing = [summary(db, me, dates, now)], [], []
    for friend in db.execute(
            "SELECT a.id,a.nickname,a.equipped,f.accepted,f.sender FROM friends f JOIN accounts a "
            "ON a.id=CASE WHEN f.sender=? THEN f.recipient ELSE f.sender END "
            "WHERE f.sender=? OR f.recipient=?", (owner, owner, owner)):
        if friend["accepted"]:
            members.append(summary(db, friend, dates, now))
        else:
            queue = outgoing if owner == friend["sender"] else incoming
            queue.append(dict(id=friend["id"], nickname=friend["nickname"]))
    return dict(profile=profile(db, owner), members=members, incoming=incoming,
                outgoing=outgoing, wallet=wallet(db, owner))


def route(server, header, method, path, body):
    now = server.clock()
    require(isinstance(body, dict))
    with closing(sqlite3.connect(server.db)) as db, db:
        db.row_factory = sqlite3.Row
        db.execute("PRAGMA foreign_keys=ON")
        if method == "POST" and path in ("/v1/register", "/v1/login"):
            return sign_in(db, body, path.endswith("/register"), now)
        db.execute("BEGIN" if method == "GET" else "BEGIN IMMEDIATE")
        owner, key = authenticate(db, header, now)
        if method == "GET" and path == "/v1/sessions":
            return 200, [to_record(row) for row in db.execute(
                "SELECT * FROM focus WHERE owner=? ORDER BY ended", (owner,))]
        match = FOCUS_PATH.fullmatch(path)
        if method == "PUT" and match:
            return save(db, owner, match[1], body, now)
        if method == "POST":
            if path == "/v1/logout":
                db.execute("DELETE FROM tokens WHERE digest=?", (key,))
                return 200, {"ok": True}
            if path == "/v1/nickname":
                db.execute("UPDATE accounts SET nickname=? WHERE id=?", (nickname(body.get("nickname")), owner))
                return 200, profile(db, owner)
            if path == "/v1/friends":
                return 200, change_friend(db, owner, body)
            if path == "/v1/dashboard":
                return 200, dashboard(db, owner, key, body, now)
            if path == "/v1/shop":
                return 200, shop(db, owner, body)
        raise Problem(404, "not_found")
