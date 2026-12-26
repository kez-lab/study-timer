"""Local accounts and friendship boundaries for the sample API."""
import hashlib
import hmac
import re
import secrets
import sqlite3
import threading
import unicodedata
import uuid


class Problem(Exception):
    def __init__(self, status, error):
        self.status = status
        self.error = error


def require(value, error="invalid_request", status=400):
    if not value:
        raise Problem(status, error)


def initialize(db):
    db.executescript("""
        CREATE TABLE IF NOT EXISTS accounts (
            id TEXT PRIMARY KEY, login TEXT UNIQUE NOT NULL, salt BLOB NOT NULL,
            verifier BLOB NOT NULL, nickname TEXT NOT NULL, code TEXT UNIQUE NOT NULL,
            equipped TEXT NOT NULL DEFAULT 'bunny');
        CREATE TABLE IF NOT EXISTS tokens (
            digest BLOB PRIMARY KEY, owner TEXT NOT NULL REFERENCES accounts(id),
            expires INTEGER NOT NULL, seen INTEGER NOT NULL DEFAULT 0,
            activity TEXT NOT NULL DEFAULT 'idle', until_ms INTEGER NOT NULL DEFAULT 0);
        CREATE INDEX IF NOT EXISTS active_owner ON tokens(owner, seen);
        CREATE TABLE IF NOT EXISTS friends (
            sender TEXT NOT NULL REFERENCES accounts(id),
            recipient TEXT NOT NULL REFERENCES accounts(id), accepted INTEGER NOT NULL DEFAULT 0,
            CHECK(sender <> recipient), PRIMARY KEY(sender, recipient));
        CREATE UNIQUE INDEX IF NOT EXISTS friend_pair ON friends(
            min(sender,recipient), max(sender,recipient));
        CREATE TABLE IF NOT EXISTS focus (
            owner TEXT NOT NULL REFERENCES accounts(id), id TEXT NOT NULL,
            ended INTEGER NOT NULL, seconds INTEGER NOT NULL, spans TEXT,
            PRIMARY KEY(owner,id));
        CREATE INDEX IF NOT EXISTS by_end ON focus(owner, ended);
        CREATE TABLE IF NOT EXISTS purchases (
            owner TEXT NOT NULL REFERENCES accounts(id), character TEXT NOT NULL,
            cost INTEGER NOT NULL CHECK(cost >= 0), PRIMARY KEY(owner, character));
    """)


def nickname(value):
    require(isinstance(value, str), "invalid_nickname")
    name = unicodedata.normalize("NFC", value).strip()
    require(1 <= len(name) <= 16 and all(c.isalnum() or c in " _-" for c in name)
            and any(c.isalnum() for c in name), "invalid_nickname")
    return name


def profile(db, owner):
    return dict(db.execute("SELECT id,nickname,code FROM accounts WHERE id=?", (owner,)).fetchone())


def digest(token):
    return hashlib.sha256(token.encode()).digest()


# Bound memory even on simultaneous requests to the development server.
slots = threading.BoundedSemaphore(2)


def sign_in(db, data, register, now):
    keys = {"login", "password"} | ({"nickname"} if register else set())
    require(data.keys() == keys and all(isinstance(v, str) for v in data.values()))
    login = data["login"].strip().lower()
    require(re.fullmatch(r"[a-z0-9_]{4,24}", login), "invalid_login")
    require(8 <= len(data["password"]) <= 128 and data["password"].strip(), "invalid_password")
    if register:
        name = nickname(data["nickname"])
    row = db.execute("SELECT * FROM accounts WHERE login=?", (login,)).fetchone()
    salt = secrets.token_bytes(16) if register or not row else row["salt"]
    with slots:
        verifier = hashlib.scrypt(data["password"].encode(), salt=salt, n=2**15, r=8, p=3,
                                  maxmem=64 * 1024 * 1024)
    db.execute("BEGIN IMMEDIATE")
    if register:
        owner = str(uuid.uuid4())
        while True:
            code = f"{secrets.randbelow(100_000_000):08d}"
            if not db.execute("SELECT 1 FROM accounts WHERE code=?", (code,)).fetchone():
                break
        try:
            db.execute("INSERT INTO accounts(id,login,salt,verifier,nickname,code) VALUES(?,?,?,?,?,?)",
                       (owner, login, salt, verifier, name, code))
        except sqlite3.IntegrityError:
            raise Problem(409, "login_taken") from None
    else:
        require(row and hmac.compare_digest(verifier, row["verifier"]), "invalid_credentials", 401)
        owner = row["id"]
    token = secrets.token_urlsafe(32)
    db.execute("DELETE FROM tokens WHERE expires<=?", (now,))
    db.execute("INSERT INTO tokens(digest,owner,expires) VALUES(?,?,?)",
               (digest(token), owner, now + 30 * 86_400_000))
    return (201 if register else 200), {"token": token, "profile": profile(db, owner)}


def authenticate(db, header, now):
    require(header.startswith("Bearer "), "unauthorized", 401)
    key = digest(header[7:])
    row = db.execute("SELECT owner FROM tokens WHERE digest=? AND expires>?", (key, now)).fetchone()
    require(row, "unauthorized", 401)
    return row["owner"], key


def change_friend(db, owner, data):
    action = data.get("action")
    if action == "request":
        code = data.get("code")
        require(isinstance(code, str) and re.fullmatch("[0-9]{8}", code), "invalid_code")
        row = db.execute("SELECT id FROM accounts WHERE code=?", (code,)).fetchone()
        require(row, "unknown_code", 404)
        require(row["id"] != owner, "self_request")
        result = db.execute("INSERT OR IGNORE INTO friends(sender,recipient) VALUES(?,?)",
                            (owner, row["id"]))
        require(result.rowcount, "already_requested", 409)
    else:
        other = data.get("id")
        require(isinstance(other, str) and action in ("accept", "decline", "cancel", "remove"))
        if action == "remove":
            result = db.execute(
                "DELETE FROM friends WHERE accepted=1 AND "
                "((sender=? AND recipient=?) OR (sender=? AND recipient=?))",
                (owner, other, other, owner))
        else:
            pair = (owner, other) if action == "cancel" else (other, owner)
            if action == "accept":
                result = db.execute("UPDATE friends SET accepted=1 WHERE sender=? AND recipient=? "
                                    "AND accepted=0", pair)
            else:
                result = db.execute("DELETE FROM friends WHERE sender=? AND recipient=? "
                                    "AND accepted=0", pair)
        require(result.rowcount, "request_unavailable", 403)
    return {"ok": True}
