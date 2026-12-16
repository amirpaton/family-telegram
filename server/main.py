import os
import hashlib
import json
import secrets
import sqlite3
import time
from typing import Dict, List, Optional

import jwt
from fastapi import FastAPI, HTTPException, Header, WebSocket, WebSocketDisconnect
from pydantic import BaseModel

SECRET_KEY = "CHANGE_THIS_TO_A_LONG_RANDOM_SECRET_KEY_2026"
ALGORITHM = "HS256"
DB_PATH = "family_messenger.db"

app = FastAPI(title="Family Telegram Server - Phase 1")


# -------------------- دیتابیس SQLite --------------------
def get_db():
    conn = sqlite3.connect(DB_PATH, check_same_thread=False)
    conn.row_factory = sqlite3.Row
    return conn


def init_db():
    conn = get_db()
    cur = conn.cursor()
    cur.executescript("""
    CREATE TABLE IF NOT EXISTS users (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        username TEXT UNIQUE NOT NULL,
        display_name TEXT NOT NULL,
        password_hash TEXT NOT NULL,
        is_admin INTEGER DEFAULT 0,
        avatar_color INTEGER DEFAULT 0,
        created_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS invites (
        code TEXT PRIMARY KEY,
        max_uses INTEGER DEFAULT 1,
        used_count INTEGER DEFAULT 0,
        is_admin_code INTEGER DEFAULT 0
    );

    CREATE TABLE IF NOT EXISTS chats (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT,
        is_group INTEGER DEFAULT 0,
        created_at INTEGER NOT NULL
    );

    CREATE TABLE IF NOT EXISTS chat_members (
        chat_id INTEGER NOT NULL,
        user_id INTEGER NOT NULL,
        PRIMARY KEY (chat_id, user_id)
    );

    CREATE TABLE IF NOT EXISTS messages (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        client_id TEXT UNIQUE NOT NULL,
        chat_id INTEGER NOT NULL,
        sender_id INTEGER NOT NULL,
        text TEXT NOT NULL,
        created_at INTEGER NOT NULL,
        status INTEGER DEFAULT 1 -- 1: Sent (یک تیک), 2: Read (دو تیک)
    );
    """)

    # ساخت گروه خانوادگی پیش‌فرض
    cur.execute("SELECT id FROM chats WHERE id = 1")
    if not cur.fetchone():
        cur.execute(
            "INSERT INTO chats (id, title, is_group, created_at) VALUES (1, 'گروه خانواده', 1, ?)",
            (int(time.time() * 1000),),
        )

    # ساخت کد دعوت اولیه ادمین و کد دعوت آزمایشی خانواده
    cur.execute(
        "INSERT OR IGNORE INTO invites (code, max_uses, used_count, is_admin_code) VALUES ('ADMIN-2026', 1, 0, 1)"
    )
    cur.execute(
        "INSERT OR IGNORE INTO invites (code, max_uses, used_count, is_admin_code) VALUES ('FAMILY-2026', 20, 0, 0)"
    )
    conn.commit()
    conn.close()


init_db()


# -------------------- توابع کمکی احراز هویت --------------------
def hash_password(password: str) -> str:
    return hashlib.sha256(f"salt_family_{password}".encode()).hexdigest()


def create_token(user_id: int) -> str:
    return jwt.encode({"uid": user_id, "iat": int(time.time())}, SECRET_KEY, algorithm=ALGORITHM)


def verify_token(token: str) -> int:
    try:
        payload = jwt.decode(token, SECRET_KEY, algorithms=[ALGORITHM])
        return int(payload["uid"])
    except Exception:
        raise HTTPException(status_code=401, detail="توکن نامعتبر است")


def get_current_user_id(authorization: Optional[str] = Header(None)) -> int:
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="نیاز به ورود دارید")
    return verify_token(authorization.split(" ")[1])


# -------------------- مدل‌های ورودی --------------------
class RegisterReq(BaseModel):
    invite_code: str
    username: str
    display_name: str
    password: str


class LoginReq(BaseModel):
    username: str
    password: str


# -------------------- مدیریت اتصالات لحظه‌ای WebSocket --------------------
class ConnectionManager:
    def __init__(self):
        self.active: Dict[int, WebSocket] = {}

    async def connect(self, user_id: int, ws: WebSocket):
        await ws.accept()
        self.active[user_id] = ws

    def disconnect(self, user_id: int):
        self.active.pop(user_id, None)

    async def send_to_user(self, user_id: int, data: dict):
        ws = self.active.get(user_id)
        if ws:
            try:
                await ws.send_text(json.dumps(data, ensure_ascii=False))
            except Exception:
                self.disconnect(user_id)

    async def broadcast_to_chat(self, chat_id: int, data: dict, exclude_user: Optional[int] = None):
        conn = get_db()
        members = conn.execute(
            "SELECT user_id FROM chat_members WHERE chat_id = ?", (chat_id,)
        ).fetchall()
        conn.close()
        for row in members:
            uid = row["user_id"]
            if uid != exclude_user:
                await self.send_to_user(uid, data)


manager = ConnectionManager()


# -------------------- اندپوینت‌های REST --------------------
@app.post("/auth/register")
def register(req: RegisterReq):
    conn = get_db()
    cur = conn.cursor()
    invite = cur.execute(
        "SELECT * FROM invites WHERE code = ?", (req.invite_code.strip(),)
    ).fetchone()
    if not invite or invite["used_count"] >= invite["max_uses"]:
        conn.close()
        raise HTTPException(status_code=400, detail="کد دعوت نامعتبر یا منقضی شده است")

    try:
        now = int(time.time() * 1000)
        color_idx = secrets.randbelow(7)
        cur.execute(
            "INSERT INTO users (username, display_name, password_hash, is_admin, avatar_color, created_at) VALUES (?, ?, ?, ?, ?, ?)",
            (req.username.strip().lower(), req.display_name.strip(), hash_password(req.password),
             invite["is_admin_code"], color_idx, now),
        )
        user_id = cur.lastrowid
        cur.execute("UPDATE invites SET used_count = used_count + 1 WHERE code = ?", (invite["code"],))
        # عضویت خودکار در گروه خانواده
        cur.execute("INSERT OR IGNORE INTO chat_members (chat_id, user_id) VALUES (1, ?)", (user_id,))
        conn.commit()
    except sqlite3.IntegrityError:
        conn.close()
        raise HTTPException(status_code=400, detail="این نام کاربری قبلاً ثبت شده است")

    conn.close()
    return {
        "token": create_token(user_id),
        "user": {"id": user_id, "username": req.username.lower(), "display_name": req.display_name},
    }


@app.post("/auth/login")
def login(req: LoginReq):
    conn = get_db()
    user = conn.execute(
        "SELECT * FROM users WHERE username = ? AND password_hash = ?",
        (req.username.strip().lower(), hash_password(req.password)),
    ).fetchone()
    conn.close()
    if not user:
        raise HTTPException(status_code=401, detail="نام کاربری یا رمز عبور اشتباه است")
    return {
        "token": create_token(user["id"]),
        "user": {"id": user["id"], "username": user["username"], "display_name": user["display_name"]},
    }


@app.post("/admin/invites")
def create_invite(authorization: Optional[str] = Header(None)):
    uid = get_current_user_id(authorization)
    conn = get_db()
    user = conn.execute("SELECT is_admin FROM users WHERE id = ?", (uid,)).fetchone()
    if not user or not user["is_admin"]:
        conn.close()
        raise HTTPException(status_code=403, detail="فقط ادمین می‌تواند کد دعوت بسازد")
    code = f"FAM-{secrets.token_hex(3).upper()}"
    conn.execute("INSERT INTO invites (code, max_uses, used_count, is_admin_code) VALUES (?, 1, 0, 0)", (code,))
    conn.commit()
    conn.close()
    return {"invite_code": code}


@app.get("/users")
def list_users(authorization: Optional[str] = Header(None)):
    uid = get_current_user_id(authorization)
    conn = get_db()
    rows = conn.execute(
        "SELECT id, username, display_name, avatar_color FROM users WHERE id != ?", (uid,)
    ).fetchall()
    conn.close()
    return [
        {
            "id": r["id"],
            "username": r["username"],
            "display_name": r["display_name"],
            "avatar_color": r["avatar_color"],
            "online": r["id"] in manager.active,
        }
        for r in rows
    ]


@app.post("/chats/direct/{target_id}")
def get_or_create_direct_chat(target_id: int, authorization: Optional[str] = Header(None)):
    uid = get_current_user_id(authorization)
    conn = get_db()
    existing = conn.execute("""
        SELECT c.id FROM chats c
        JOIN chat_members m1 ON c.id = m1.chat_id AND m1.user_id = ?
        JOIN chat_members m2 ON c.id = m2.chat_id AND m2.user_id = ?
        WHERE c.is_group = 0
    """, (uid, target_id)).fetchone()

    if existing:
        chat_id = existing["id"]
    else:
        cur = conn.cursor()
        cur.execute("INSERT INTO chats (title, is_group, created_at) VALUES (NULL, 0, ?)", (int(time.time() * 1000),))
        chat_id = cur.lastrowid
        cur.execute("INSERT INTO chat_members (chat_id, user_id) VALUES (?, ?)", (chat_id, uid))
        cur.execute("INSERT INTO chat_members (chat_id, user_id) VALUES (?, ?)", (chat_id, target_id))
        conn.commit()
    conn.close()
    return {"chat_id": chat_id}


@app.get("/chats")
def get_chats(authorization: Optional[str] = Header(None)):
    uid = get_current_user_id(authorization)
    conn = get_db()
    rows = conn.execute("""
        SELECT c.id, c.title, c.is_group, c.created_at
        FROM chats c
        JOIN chat_members m ON c.id = m.chat_id
        WHERE m.user_id = ?
    """, (uid,)).fetchall()

    result = []
    for c in rows:
        chat_id = c["id"]
        title = c["title"]
        avatar_color = chat_id % 7
        is_online = False

        if not c["is_group"]:
            other = conn.execute("""
                SELECT u.id, u.display_name, u.avatar_color
                FROM users u JOIN chat_members m ON u.id = m.user_id
                WHERE m.chat_id = ? AND u.id != ?
            """, (chat_id, uid)).fetchone()
            if other:
                title = other["display_name"]
                avatar_color = other["avatar_color"]
                is_online = other["id"] in manager.active

        last_msg = conn.execute(
            "SELECT * FROM messages WHERE chat_id = ? ORDER BY created_at DESC LIMIT 1", (chat_id,)
        ).fetchone()
        unread = conn.execute(
            "SELECT COUNT(*) as cnt FROM messages WHERE chat_id = ? AND sender_id != ? AND status < 2",
            (chat_id, uid),
        ).fetchone()["cnt"]

        result.append({
            "id": chat_id,
            "title": title or "گفتگو",
            "is_group": bool(c["is_group"]),
            "avatar_color": avatar_color,
            "is_online": is_online,
            "last_message": last_msg["text"] if last_msg else "هنوز پیامی ارسال نشده",
            "last_timestamp": last_msg["created_at"] if last_msg else c["created_at"],
            "last_sender_is_me": (last_msg["sender_id"] == uid) if last_msg else False,
            "last_message_status": last_msg["status"] if last_msg else 1,
            "unread_count": unread,
        })

    conn.close()
    result.sort(key=lambda x: x["last_timestamp"], reverse=True)
    return result


@app.get("/chats/{chat_id}/messages")
def get_messages(chat_id: int, authorization: Optional[str] = Header(None)):
    uid = get_current_user_id(authorization)
    conn = get_db()
    rows = conn.execute("""
        SELECT m.*, u.display_name as sender_name
        FROM messages m
        JOIN users u ON m.sender_id = u.id
        WHERE m.chat_id = ?
        ORDER BY m.created_at ASC
    """, (chat_id,)).fetchall()
    conn.close()
    return [
        {
            "server_id": r["id"],
            "client_id": r["client_id"],
            "chat_id": r["chat_id"],
            "sender_id": r["sender_id"],
            "sender_name": r["sender_name"],
            "text": r["text"],
            "timestamp": r["created_at"],
            "is_mine": r["sender_id"] == uid,
            "status": r["status"],
        }
        for r in rows
    ]


# -------------------- وب‌سوکت لحظه‌ای --------------------
@app.websocket("/ws")
async def websocket_endpoint(ws: WebSocket, token: str):
    try:
        uid = verify_token(token)
    except HTTPException:
        await ws.close(code=4001)
        return

    await manager.connect(uid, ws)
    conn = get_db()
    me = conn.execute("SELECT display_name FROM users WHERE id = ?", (uid,)).fetchone()
    my_name = me["display_name"] if me else "کاربر"
    conn.close()

    try:
        while True:
            raw = await ws.receive_text()
            data = json.loads(raw)
            msg_type = data.get("type")

            if msg_type == "send_message":
                chat_id = int(data["chat_id"])
                client_id = str(data["client_id"])
                text = str(data["text"]).strip()
                if not text:
                    continue
                now = int(time.time() * 1000)

                conn = get_db()
                cur = conn.cursor()
                cur.execute(
                    "INSERT OR IGNORE INTO messages (client_id, chat_id, sender_id, text, created_at, status) VALUES (?, ?, ?, ?, ?, 1)",
                    (client_id, chat_id, uid, text, now),
                )
                server_id = cur.lastrowid
                conn.commit()
                conn.close()

                # تاییدیه تک‌تیک به فرستنده
                await manager.send_to_user(uid, {
                    "type": "message_ack",
                    "client_id": client_id,
                    "server_id": server_id,
                    "chat_id": chat_id,
                    "timestamp": now,
                })

                # ارسال لحظه‌ای به بقیه اعضای چت
                await manager.broadcast_to_chat(chat_id, {
                    "type": "new_message",
                    "message": {
                        "server_id": server_id,
                        "client_id": client_id,
                        "chat_id": chat_id,
                        "sender_id": uid,
                        "sender_name": my_name,
                        "text": text,
                        "timestamp": now,
                        "is_mine": False,
                        "status": 1,
                    },
                }, exclude_user=uid)

            elif msg_type == "mark_read":
                chat_id = int(data["chat_id"])
                conn = get_db()
                conn.execute(
                    "UPDATE messages SET status = 2 WHERE chat_id = ? AND sender_id != ? AND status < 2",
                    (chat_id, uid),
                )
                conn.commit()
                conn.close()
                await manager.broadcast_to_chat(chat_id, {
                    "type": "messages_read",
                    "chat_id": chat_id,
                    "reader_id": uid,
                }, exclude_user=uid)

            elif msg_type == "typing":
                chat_id = int(data["chat_id"])
                await manager.broadcast_to_chat(chat_id, {
                    "type": "typing",
                    "chat_id": chat_id,
                    "user_name": my_name,
                    "is_typing": bool(data.get("is_typing", False)),
                }, exclude_user=uid)

    except WebSocketDisconnect:
        manager.disconnect(uid)

if __name__ == "__main__":
    import uvicorn
    port = int(os.getenv("PORT", 8000))
    uvicorn.run("main:app", host="0.0.0.0", port=port)
