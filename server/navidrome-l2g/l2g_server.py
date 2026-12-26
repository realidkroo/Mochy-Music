#!/usr/bin/env python3
"""
Navidrome Listen Together (/l2g) relay server for Mochy Music forks.

Zero external dependencies (Python 3.10+ stdlib only).
Implements Mochy's Listen Together HTTP + WebSocket protocol (v1),
with full support for Navidrome track IDs (svc:navidrome:<id>) and YouTube IDs.
"""

from __future__ import annotations

import asyncio
import base64
import hashlib
import json
import logging
import os
import re
import secrets
import signal
import struct
import time
from dataclasses import dataclass, field
from typing import Any

PROTOCOL_VERSION = 1
HELLO_TIMEOUT_MS = 10_000
GUEST_GRACE_MS = 30_000
HOST_FAILOVER_MS = 15_000
HOST_GRACE_MS = 60_000
EMPTY_ROOM_MS = 120_000
BARRIER_MS = 6_000
START_LEAD_MS = 700
MAX_SUGGESTIONS = 20
MAX_MESSAGE_BYTES = 16_384
MAX_HTTP_BODY_BYTES = 16_384
BURST_LIMIT = 80
BURST_WINDOW_MS = 5_000
MAX_ROOMS = 256

WS_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
YOUTUBE_ID_RE = re.compile(r"^[A-Za-z0-9_-]{11}$")
HANDLE_RE = re.compile(r"^[a-z0-9._]{2,24}$")
ISRC_RE = re.compile(r"^[A-Z]{2}[A-Z0-9]{3}\d{7}$")
ROOM_CODE_RE = re.compile(r"^[A-Za-z0-9]{4,12}$")

LOG = logging.getLogger("navidrome-l2g")


def now_ms() -> int:
    return int(time.time() * 1000)


def is_valid_track_id(value: Any) -> bool:
    if not isinstance(value, str):
        return False
    if YOUTUBE_ID_RE.match(value):
        return True
    if value.startswith("svc:navidrome:") and 15 <= len(value) <= 160 and not any(c.isspace() for c in value):
        return True
    return False


def clean_track(raw: Any) -> dict[str, Any] | None:
    if not isinstance(raw, dict):
        return None
    raw_title = raw.get("title")
    if not isinstance(raw_title, str):
        return None
    title = raw_title.strip()[:300]
    if not title:
        return None

    out: dict[str, Any] = {"title": title}
    yt = raw.get("yt")
    if is_valid_track_id(yt):
        out["yt"] = yt

    artists_raw = raw.get("artists")
    artists: list[str] = []
    if isinstance(artists_raw, list):
        for item in artists_raw:
            if isinstance(item, str):
                cleaned = item.strip()[:200]
                if cleaned:
                    artists.append(cleaned)
            if len(artists) >= 10:
                break
    out["artists"] = artists

    album = raw.get("album")
    if isinstance(album, str) and album.strip():
        out["album"] = album.strip()[:300]

    dur = raw.get("durationMs")
    if isinstance(dur, (int, float)) and not isinstance(dur, bool):
        dur_int = int(dur)
        if 1 <= dur_int < 86_400_000:
            out["durationMs"] = dur_int

    isrc = raw.get("isrc")
    if isinstance(isrc, str) and ISRC_RE.match(isrc.upper()):
        out["isrc"] = isrc.upper()

    thumb = raw.get("thumb")
    if isinstance(thumb, str) and (thumb.startswith("https://") or thumb.startswith("http://")) and len(thumb) <= 1000:
        out["thumb"] = thumb

    return out


class WebSocketConn:
    """Minimal RFC 6455 server-side WebSocket connection over asyncio streams."""

    def __init__(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        self.reader = reader
        self.writer = writer
        self.closed = False
        self._send_lock = asyncio.Lock()

    async def send_frame(self, opcode: int, payload: bytes = b"") -> None:
        if self.closed:
            return
        header = bytearray()
        header.append(0x80 | (opcode & 0x0F))
        length = len(payload)
        if length < 126:
            header.append(length)
        elif length < 65536:
            header.append(126)
            header.extend(struct.pack("!H", length))
        else:
            header.append(127)
            header.extend(struct.pack("!Q", length))
        async with self._send_lock:
            if self.closed:
                return
            try:
                self.writer.write(bytes(header) + payload)
                await self.writer.drain()
            except Exception:
                self.closed = True

    def send_json(self, message: dict[str, Any]) -> None:
        if self.closed:
            return
        payload = json.dumps(message, separators=(",", ":")).encode("utf-8")
        asyncio.create_task(self.send_frame(0x1, payload))

    def close(self, code: int = 1000, reason: str = "") -> None:
        if self.closed:
            return
        asyncio.create_task(self._close_async(code, reason))

    async def _close_async(self, code: int, reason: str) -> None:
        if self.closed:
            return
        payload = struct.pack("!H", code) + reason.encode("utf-8")[:120]
        try:
            await self.send_frame(0x8, payload)
        finally:
            self.closed = True
            try:
                self.writer.close()
                await self.writer.wait_closed()
            except Exception:
                pass

    async def read_text_messages(self):
        """Yields decoded UTF-8 text messages until the socket closes."""
        fragments: bytearray | None = None
        while not self.closed:
            try:
                head = await self.reader.readexactly(2)
            except (asyncio.IncompleteReadError, ConnectionError, OSError):
                break
            b0, b1 = head[0], head[1]
            fin = (b0 & 0x80) != 0
            opcode = b0 & 0x0F
            masked = (b1 & 0x80) != 0
            length = b1 & 0x7F
            try:
                if length == 126:
                    length = struct.unpack("!H", await self.reader.readexactly(2))[0]
                elif length == 127:
                    length = struct.unpack("!Q", await self.reader.readexactly(8))[0]
                if length > MAX_MESSAGE_BYTES * 2:
                    await self._close_async(1009, "message_too_big")
                    break
                mask_key = await self.reader.readexactly(4) if masked else None
                payload = await self.reader.readexactly(length) if length > 0 else b""
            except (asyncio.IncompleteReadError, ConnectionError, OSError):
                break

            if mask_key is not None and payload:
                payload = bytes(b ^ mask_key[i & 3] for i, b in enumerate(payload))

            if opcode == 0x8:  # Close
                await self._close_async(1000, "")
                break
            elif opcode == 0x9:  # Ping
                await self.send_frame(0xA, payload[:125])
            elif opcode == 0xA:  # Pong
                continue
            elif opcode == 0x1:  # Text
                if fin:
                    yield payload.decode("utf-8", errors="replace")
                else:
                    fragments = bytearray(payload)
            elif opcode == 0x0 and fragments is not None:  # Continuation
                fragments.extend(payload)
                if len(fragments) > MAX_MESSAGE_BYTES * 2:
                    await self._close_async(1009, "message_too_big")
                    break
                if fin:
                    msg = fragments.decode("utf-8", errors="replace")
                    fragments = None
                    yield msg
            else:
                await self._close_async(1003, "unsupported")
                break
        self.closed = True


@dataclass
class Member:
    id: str
    name: str
    host: bool
    handle: str | None = None
    avatar: str | None = None
    seat: int | None = None
    pos: dict[str, Any] | None = None
    away_since: int | None = None


@dataclass
class Peer:
    opened_at: int
    member_id: str | None = None
    spectator: bool = False
    burst: list[int] = field(default_factory=list)


@dataclass
class Suggestion:
    id: str
    track: dict[str, Any]
    by: str
    by_name: str


@dataclass
class PlayState:
    rev: int = 0
    track: dict[str, Any] | None = None
    position_ms: int = 0
    at: int = field(default_factory=now_ms)
    playing: bool = False
    speed: float = 1.0
    waiting: bool = False


@dataclass
class Barrier:
    rev: int
    since: int
    ready: set[str] = field(default_factory=set)


class Room:
    def __init__(
        self,
        code: str,
        host_key: str,
        size: int,
        room_based: bool,
        max_size: int,
        password: str | None,
        on_end,
    ) -> None:
        self.code = code
        self.host_key = host_key
        self.size = max(2, min(max_size, size))
        self.room_based = bool(room_based)
        self.max_size = max_size
        self.password = password or None
        self._on_end = on_end

        self.members: list[Member] = []
        self.peers: dict[WebSocketConn, Peer] = {}
        self.suggestions: list[Suggestion] = []
        self.state = PlayState(at=now_ms())
        self.barrier: Barrier | None = None
        self.next_track: dict[str, Any] | None = None
        self.empty_since: int | None = now_ms()
        self.ended = False

    def open_peer(self, conn: WebSocketConn) -> None:
        self.peers[conn] = Peer(opened_at=now_ms())

    def close_peer(self, conn: WebSocketConn) -> None:
        peer = self.peers.pop(conn, None)
        if peer is None or peer.member_id is None or self.ended:
            return
        member = self._member_by_id(peer.member_id)
        if member is None:
            return
        if self._conn_of(member.id) is not None:
            return
        member.away_since = now_ms()
        self._mark_empty()
        self._broadcast(self._members_message())
        self._check_barrier()

    def receive(self, conn: WebSocketConn, raw: str) -> None:
        peer = self.peers.get(conn)
        if peer is None or self.ended:
            return
        t = now_ms()
        peer.burst = [ts for ts in peer.burst if t - ts < BURST_WINDOW_MS]
        peer.burst.append(t)
        if len(peer.burst) > BURST_LIMIT or len(raw) > MAX_MESSAGE_BYTES:
            self._kick_conn(conn, 4008, "too_fast")
            return
        try:
            msg = json.loads(raw)
        except json.JSONDecodeError:
            self._error(conn, "bad_message")
            return
        if not isinstance(msg, dict):
            self._error(conn, "bad_message")
            return
        msg_type = msg.get("t")
        if not isinstance(msg_type, str):
            self._error(conn, "bad_message")
            return

        if msg_type == "ping":
            t0 = msg.get("t0", 0)
            conn.send_json({"t": "pong", "t0": int(t0) if isinstance(t0, (int, float)) else 0, "ts": t})
            return

        if peer.member_id is None and not peer.spectator:
            if msg_type == "hello":
                self._hello(conn, peer, msg)
            else:
                self._error(conn, "say_hello_first")
            return

        if peer.spectator:
            self._error(conn, "spectator", msg_type)
            return

        member = self._member_by_id(peer.member_id)
        if member is None:
            self._kick_conn(conn, 4004, "gone")
            return

        if msg_type == "seat":
            self._seat(conn, member, msg.get("seat") if "seat" in msg else msg.get("index"))
            return
        if msg_type == "pos":
            self._move_pos(conn, member, msg)
            return
        if msg_type == "ready":
            rev = msg.get("rev")
            self._ready(member, int(rev) if isinstance(rev, int) else None)
            return
        if msg_type == "suggest":
            self._suggest(conn, member, msg.get("track"))
            return
        if msg_type == "leave":
            self._leave(member)
            return

        if not member.host:
            self._error(conn, "not_host", msg_type)
            return

        if msg_type == "play":
            self._play(conn, msg)
        elif msg_type == "state":
            self._play_state(conn, msg)
        elif msg_type == "next":
            self._next_up(msg.get("track"))
        elif msg_type == "settings":
            self._settings(conn, msg)
        elif msg_type == "transfer":
            self._transfer_host(conn, member, msg.get("memberId"))
        elif msg_type == "kick":
            self._kick(msg.get("memberId"))
        elif msg_type == "unsuggest":
            self._unsuggest(msg.get("id"))
        elif msg_type == "end":
            self.end("ended")
        else:
            self._error(conn, "unknown", msg_type)

    def tick(self) -> None:
        if self.ended:
            return
        t = now_ms()
        for conn, peer in list(self.peers.items()):
            if peer.member_id is None and not peer.spectator and t - peer.opened_at >= HELLO_TIMEOUT_MS:
                self._kick_conn(conn, 4001, "no_hello")

        changed = False
        for m in list(self.members):
            if m.away_since is None:
                continue
            if m.host:
                if t - m.away_since < self._host_timeout_ms(m.id):
                    continue
                self._failover_or_end(m, None)
                if self.ended:
                    return
                changed = False
                continue
            if t - m.away_since < GUEST_GRACE_MS:
                continue
            self.members.remove(m)
            changed = True

        if changed:
            self._broadcast(self._members_message())
            self._check_barrier()

        if self.barrier is not None and t - self.barrier.since >= BARRIER_MS:
            self._start()

        if self.empty_since is not None and t - self.empty_since >= EMPTY_ROOM_MS:
            self.end("idle")

    def _hello(self, conn: WebSocketConn, peer: Peer, msg: dict[str, Any]) -> None:
        if msg.get("v") != PROTOCOL_VERSION:
            self._refuse(conn, "old_protocol")
            return
        is_host = isinstance(msg.get("hostKey"), str) and secrets.compare_digest(msg["hostKey"], self.host_key)
        if self.password and not is_host:
            given = msg.get("password")
            if not isinstance(given, str) or not secrets.compare_digest(given, self.password):
                self._refuse(conn, "wrong_password")
                return
        if msg.get("spectate") is True:
            peer.spectator = True
            conn.send_json(self._welcome(None))
            return

        raw_name = msg.get("name")
        name = raw_name.strip()[:32] if isinstance(raw_name, str) and raw_name.strip() else "Guest"
        raw_handle = msg.get("handle")
        handle = raw_handle.strip().lower() if isinstance(raw_handle, str) and HANDLE_RE.match(raw_handle.strip().lower()) else None
        raw_avatar = msg.get("avatar")
        avatar = raw_avatar if isinstance(raw_avatar, str) and (raw_avatar.startswith("https://") or raw_avatar.startswith("http://")) and len(raw_avatar) <= 500 else None

        member: Member | None = None
        if is_host:
            member = next((m for m in self.members if m.host), None)
        else:
            mid = msg.get("memberId")
            if isinstance(mid, str):
                member = next((m for m in self.members if m.id == mid and not m.host), None)

        if member is not None:
            old = self._conn_of(member.id)
            if old is not None and old is not conn:
                self.peers.pop(old, None)
                old.send_json({"t": "bye", "reason": "replaced"})
                old.close(1000, "replaced")
            member.name = name
            member.handle = handle
            member.avatar = avatar
            member.away_since = None
        else:
            if len(self.members) >= self.size:
                self._refuse(conn, "room_full")
                return
            member = Member(id=secrets.token_hex(8), handle=handle, name=name, avatar=avatar, host=is_host)
            self.members.append(member)

        peer.member_id = member.id
        self.empty_since = None
        conn.send_json(self._welcome(member))
        self._broadcast(self._members_message(), except_conn=conn)

    def _welcome(self, member: Member | None) -> dict[str, Any]:
        you = (
            {"memberId": member.id, "host": member.host}
            if member is not None
            else {"memberId": None, "host": False, "spectator": True}
        )
        return {
            "t": "welcome",
            "v": PROTOCOL_VERSION,
            "you": you,
            "serverNow": now_ms(),
            "room": {
                "code": self.code,
                "size": self.size,
                "roomBased": self.room_based,
                "official": False,
                "members": self._member_views(),
                "seats": self._seats_array(),
                "state": self._state_object(),
                "next": self.next_track,
                "suggestions": self._suggestions_array(),
            },
        }

    def _seat(self, conn: WebSocketConn, member: Member, raw: Any) -> None:
        if not self.room_based:
            self._error(conn, "not_room_based", "seat")
            return
        if raw is None:
            member.seat = None
        else:
            if not isinstance(raw, int) or isinstance(raw, bool) or raw < 0 or raw >= self.size:
                self._error(conn, "bad_seat", "seat")
                return
            if any(m.id != member.id and m.seat == raw for m in self.members):
                conn.send_json({"t": "error", "code": "seat_taken", "about": "seat", "index": raw})
                return
            member.seat = raw
        member.pos = None
        self._broadcast(self._members_message())

    def _move_pos(self, conn: WebSocketConn, member: Member, msg: dict[str, Any]) -> None:
        if not self.room_based:
            self._error(conn, "not_room_based", "pos")
            return
        raw_x, raw_z = msg.get("x"), msg.get("z")
        if not isinstance(raw_x, (int, float)) or not isinstance(raw_z, (int, float)) or isinstance(raw_x, bool) or isinstance(raw_z, bool):
            self._error(conn, "bad_pos", "pos")
            return
        x = round(max(-1.0, min(1.0, float(raw_x))), 3)
        z = round(max(-1.0, min(1.0, float(raw_z))), 3)
        pos: dict[str, Any] = {"x": x, "z": z}
        raw_yaw = msg.get("yaw")
        if isinstance(raw_yaw, (int, float)) and not isinstance(raw_yaw, bool):
            pos["yaw"] = round(max(-180.0, min(180.0, float(raw_yaw))), 1)
        member.pos = pos
        self._broadcast({"t": "pos", "memberId": member.id, "pos": pos}, except_conn=conn)

    def _play(self, conn: WebSocketConn, msg: dict[str, Any]) -> None:
        track = clean_track(msg.get("track"))
        if track is None:
            self._error(conn, "bad_track", "play")
            return
        raw_pos = msg.get("positionMs", 0)
        position = max(0, int(raw_pos)) if isinstance(raw_pos, (int, float)) and not isinstance(raw_pos, bool) else 0
        rev = self.state.rev + 1
        t = now_ms()
        self.state = PlayState(rev=rev, track=track, position_ms=position, at=t, playing=False, speed=1.0, waiting=True)
        self.barrier = Barrier(rev=rev, since=t)
        self._broadcast({"t": "load", "rev": rev, "track": track, "positionMs": position})

    def _ready(self, member: Member, rev: int | None) -> None:
        if self.barrier is None or rev != self.barrier.rev:
            return
        self.barrier.ready.add(member.id)
        self._check_barrier()

    def _check_barrier(self) -> None:
        if self.barrier is None:
            return
        present = [m for m in self.members if m.away_since is None]
        if present and all(m.id in self.barrier.ready for m in present):
            self._start()

    def _start(self) -> None:
        b = self.barrier
        if b is None:
            return
        self.barrier = None
        at = now_ms() + START_LEAD_MS
        self.state.at = at
        self.state.playing = True
        self.state.waiting = False
        self._broadcast({"t": "start", "rev": b.rev, "atServerMs": at, "positionMs": self.state.position_ms})

    def _play_state(self, conn: WebSocketConn, msg: dict[str, Any]) -> None:
        if msg.get("rev") != self.state.rev:
            self._error(conn, "old_rev", "state")
            return
        if self.state.waiting:
            return
        raw_pos = msg.get("positionMs", 0)
        raw_speed = msg.get("speed", self.state.speed)
        self.state.position_ms = max(0, int(raw_pos)) if isinstance(raw_pos, (int, float)) and not isinstance(raw_pos, bool) else 0
        self.state.playing = msg.get("playing") is True
        if isinstance(raw_speed, (int, float)) and not isinstance(raw_speed, bool):
            self.state.speed = min(4.0, max(0.25, float(raw_speed)))
        self.state.at = now_ms()
        self._broadcast({"t": "state", "state": self._state_object()})

    def _next_up(self, raw: Any) -> None:
        self.next_track = None if raw is None else clean_track(raw)
        self._broadcast({"t": "next", "track": self.next_track})

    def _settings(self, conn: WebSocketConn, msg: dict[str, Any]) -> None:
        if "size" in msg and isinstance(msg["size"], int) and not isinstance(msg["size"], bool):
            wanted = msg["size"]
            if wanted < max(2, len(self.members)) or wanted > self.max_size:
                self._error(conn, "bad_size", "settings")
                return
            self.size = wanted
        if isinstance(msg.get("roomBased"), bool):
            self.room_based = msg["roomBased"]
        for m in self.members:
            if not self.room_based or (m.seat is not None and m.seat >= self.size):
                m.seat = None
            if not self.room_based:
                m.pos = None
        self._broadcast({
            "t": "settings",
            "size": self.size,
            "roomBased": self.room_based,
            "members": self._member_views(),
            "seats": self._seats_array(),
        })

    def _suggest(self, conn: WebSocketConn, member: Member, raw: Any) -> None:
        track = clean_track(raw)
        if track is None:
            self._error(conn, "bad_track", "suggest")
            return
        if len(self.suggestions) >= MAX_SUGGESTIONS:
            self._error(conn, "suggestions_full", "suggest")
            return
        self.suggestions.append(Suggestion(id=secrets.token_hex(8), track=track, by=member.id, by_name=member.name))
        self._broadcast({"t": "suggestions", "items": self._suggestions_array()})

    def _unsuggest(self, sid: Any) -> None:
        before = len(self.suggestions)
        self.suggestions = [s for s in self.suggestions if s.id != sid]
        if len(self.suggestions) != before:
            self._broadcast({"t": "suggestions", "items": self._suggestions_array()})

    def _transfer_host(self, conn: WebSocketConn, from_member: Member, member_id: Any) -> None:
        target = next((m for m in self.members if m.id == member_id and not m.host and m.away_since is None), None)
        if target is None:
            self._error(conn, "no_such_member", "transfer")
            return
        from_member.host = False
        target.host = True
        self.host_key = secrets.token_hex(16)
        target_conn = self._conn_of(target.id)
        if target_conn is not None:
            target_conn.send_json({"t": "host", "hostKey": self.host_key})
        self._broadcast(self._members_message())

    def _kick(self, member_id: Any) -> None:
        target = next((m for m in self.members if m.id == member_id and not m.host), None)
        if target is None:
            return
        self.members.remove(target)
        target_conn = self._conn_of(target.id)
        if target_conn is not None:
            self._kick_conn(target_conn, 4003, "kicked")
        self._mark_empty()
        self._broadcast(self._members_message())

    def _leave(self, member: Member) -> None:
        if member.host:
            self._failover_or_end(member, "left")
            return
        self.members.remove(member)
        c = self._conn_of(member.id)
        if c is not None:
            self._kick_conn(c, 1000, "left")
        self._mark_empty()
        self._broadcast(self._members_message())
        self._check_barrier()

    def _failover_or_end(self, departed: Member, close_reason: str | None) -> None:
        if departed in self.members:
            self.members.remove(departed)
        if close_reason is not None:
            c = self._conn_of(departed.id)
            if c is not None:
                self._kick_conn(c, 1000, close_reason)
        nxt = self._next_host_candidate()
        if nxt is None:
            self.end("host_left")
            return
        nxt.host = True
        self.host_key = secrets.token_hex(16)
        c = self._conn_of(nxt.id)
        if c is not None:
            c.send_json({"t": "host", "hostKey": self.host_key})
        self._broadcast(self._members_message())
        self._check_barrier()

    def _next_host_candidate(self, excluding_id: str | None = None) -> Member | None:
        return next((m for m in self.members if m.id != excluding_id and not m.host and m.away_since is None), None)

    def _host_timeout_ms(self, host_id: str) -> int:
        return HOST_FAILOVER_MS if self._next_host_candidate(host_id) is not None else HOST_GRACE_MS

    def end(self, reason: str) -> None:
        if self.ended:
            return
        self.ended = True
        for conn in list(self.peers.keys()):
            self._kick_conn(conn, 1000, reason)
        self._on_end(self.code)

    def _mark_empty(self) -> None:
        if self.empty_since is None and all(m.away_since is not None for m in self.members):
            self.empty_since = now_ms()

    def _member_by_id(self, member_id: str | None) -> Member | None:
        return next((m for m in self.members if m.id == member_id), None)

    def _conn_of(self, member_id: str) -> WebSocketConn | None:
        return next((c for c, p in self.peers.items() if p.member_id == member_id), None)

    def _member_views(self) -> list[dict[str, Any]]:
        out: list[dict[str, Any]] = []
        for m in self.members:
            item: dict[str, Any] = {
                "id": m.id,
                "name": m.name,
                "avatar": m.avatar,
                "host": m.host,
                "seat": m.seat,
                "away": m.away_since is not None,
            }
            if m.handle is not None:
                item["handle"] = m.handle
            if m.pos is not None:
                item["pos"] = m.pos
            out.append(item)
        return out

    def _seats_array(self) -> list[str | None]:
        if not self.room_based:
            return []
        return [next((m.id for m in self.members if m.seat == i), None) for i in range(self.size)]

    def _state_object(self) -> dict[str, Any]:
        return {
            "rev": self.state.rev,
            "track": self.state.track,
            "positionMs": self.state.position_ms,
            "at": self.state.at,
            "playing": self.state.playing,
            "speed": self.state.speed,
            "waiting": self.state.waiting,
        }

    def _suggestions_array(self) -> list[dict[str, Any]]:
        return [{"id": s.id, "track": s.track, "by": s.by, "byName": s.by_name} for s in self.suggestions]

    def _members_message(self) -> dict[str, Any]:
        return {"t": "members", "members": self._member_views(), "seats": self._seats_array()}

    def _broadcast(self, message: dict[str, Any], except_conn: WebSocketConn | None = None) -> None:
        for conn in list(self.peers.keys()):
            if conn is not except_conn:
                conn.send_json(message)

    def _error(self, conn: WebSocketConn, code: str, about: str | None = None) -> None:
        payload: dict[str, Any] = {"t": "error", "code": code}
        if about is not None:
            payload["about"] = about
        conn.send_json(payload)

    def _refuse(self, conn: WebSocketConn, code: str) -> None:
        conn.send_json({"t": "error", "code": code, "about": "hello"})
        self._kick_conn(conn, 4003, code)

    def _kick_conn(self, conn: WebSocketConn, code: int, reason: str) -> None:
        self.peers.pop(conn, None)
        conn.send_json({"t": "bye", "reason": reason})
        conn.close(code, reason)


class ListenTogetherServer:
    def __init__(
        self,
        host: str = "127.0.0.1",
        port: int = 4534,
        server_name: str = "Navidrome Listen Together",
        max_room_size: int = 12,
    ) -> None:
        self.host = host
        self.port = port
        self.server_name = server_name
        self.max_room_size = max_room_size
        self.rooms: dict[str, Room] = {}
        self._server: asyncio.AbstractServer | None = None
        self._tick_task: asyncio.Task[None] | None = None

    async def start(self) -> int:
        self._server = await asyncio.start_server(self._handle_client, self.host, self.port)
        self._tick_task = asyncio.create_task(self._tick_loop())
        actual_port = self._server.sockets[0].getsockname()[1]
        LOG.info("Listen Together (/l2g) listening on %s:%d", self.host, actual_port)
        return actual_port

    async def stop(self) -> None:
        if self._tick_task is not None:
            self._tick_task.cancel()
        for room in list(self.rooms.values()):
            room.end("shutdown")
        if self._server is not None:
            self._server.close()
            await self._server.wait_closed()

    async def _tick_loop(self) -> None:
        while True:
            await asyncio.sleep(0.5)
            for room in list(self.rooms.values()):
                room.tick()

    def _remove_room(self, code: str) -> None:
        self.rooms.pop(code, None)

    def _new_code(self) -> str:
        for _ in range(32):
            code = "".join(str(secrets.randbelow(10)) for _ in range(6))
            if code not in self.rooms:
                return code
        return secrets.token_hex(4).upper()

    def _ws_url(self, headers: dict[str, str], code: str) -> str:
        proto = headers.get("x-forwarded-proto", "").split(",")[0].strip().lower()
        ws_scheme = "wss" if proto == "https" else "ws"
        host = headers.get("x-forwarded-host") or headers.get("host") or f"127.0.0.1:{self.port}"
        host = host.split(",")[0].strip()
        return f"{ws_scheme}://{host}/l2g/rooms/{code}/ws"

    async def _send_http(self, writer: asyncio.StreamWriter, status: int, reason: str, body: dict[str, Any]) -> None:
        data = json.dumps(body, separators=(",", ":")).encode("utf-8")
        resp = (
            f"HTTP/1.1 {status} {reason}\r\n"
            f"Content-Type: application/json; charset=utf-8\r\n"
            f"Content-Length: {len(data)}\r\n"
            f"Cache-Control: no-store\r\n"
            f"Connection: close\r\n\r\n"
        ).encode("ascii") + data
        writer.write(resp)
        await writer.drain()

    async def _handle_client(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter) -> None:
        upgraded = False
        try:
            raw_line = await asyncio.wait_for(reader.readline(), timeout=10.0)
            if not raw_line:
                return
            parts = raw_line.decode("latin-1").strip().split(" ")
            if len(parts) < 2:
                return
            method, raw_path = parts[0].upper(), parts[1]
            path = raw_path.split("?", 1)[0].rstrip("/") or "/"

            headers: dict[str, str] = {}
            while True:
                line = await asyncio.wait_for(reader.readline(), timeout=10.0)
                if not line or line in (b"\r\n", b"\n"):
                    break
                decoded = line.decode("latin-1").strip()
                if ":" in decoded:
                    k, v = decoded.split(":", 1)
                    headers[k.strip().lower()] = v.strip()

            content_length = int(headers.get("content-length", "0") or "0")
            if content_length > MAX_HTTP_BODY_BYTES:
                await self._send_http(writer, 413, "Payload Too Large", {"error": "body_too_large"})
                return
            body = await asyncio.wait_for(reader.readexactly(content_length), timeout=10.0) if content_length > 0 else b""

            # GET /l2g/health
            if method == "GET" and path == "/l2g/health":
                await self._send_http(
                    writer,
                    200,
                    "OK",
                    {
                        "name": self.server_name,
                        "protocol": PROTOCOL_VERSION,
                        "mode": "rooms",
                        "needsPassword": False,
                        "maxRoomSize": self.max_room_size,
                        "officialOnly": False,
                        "appVerified": True,
                    },
                )
                return

            # POST /l2g/rooms
            if method == "POST" and path == "/l2g/rooms":
                if len(self.rooms) >= MAX_ROOMS:
                    await self._send_http(writer, 503, "Service Unavailable", {"error": "server_full"})
                    return
                payload = json.loads(body.decode("utf-8")) if body else {}
                if not isinstance(payload, dict):
                    payload = {}
                size = payload.get("size", 4)
                if not isinstance(size, int) or isinstance(size, bool):
                    size = 4
                size = max(2, min(self.max_room_size, size))
                room_based = bool(payload.get("roomBased", False))
                pw = payload.get("password") or headers.get("x-room-password")
                if not isinstance(pw, str) or not pw.strip():
                    pw = None
                else:
                    pw = pw.strip()[:64]

                code = self._new_code()
                host_key = secrets.token_hex(16)
                room = Room(
                    code=code,
                    host_key=host_key,
                    size=size,
                    room_based=room_based,
                    max_size=self.max_room_size,
                    password=pw,
                    on_end=self._remove_room,
                )
                self.rooms[code] = room
                LOG.info("Created room %s (size=%d, roomBased=%s)", code, size, room_based)
                await self._send_http(
                    writer,
                    200,
                    "OK",
                    {
                        "code": code,
                        "hostKey": host_key,
                        "socket": self._ws_url(headers, code),
                        "size": room.size,
                        "roomBased": room.room_based,
                    },
                )
                return

            # /l2g/rooms/<code> and /l2g/rooms/<code>/ws
            if path.startswith("/l2g/rooms/"):
                tail = path[len("/l2g/rooms/"):]
                segs = tail.split("/")
                code = segs[0] if segs else ""
                if not ROOM_CODE_RE.match(code):
                    await self._send_http(writer, 404, "Not Found", {"error": "no_such_room"})
                    return
                room = self.rooms.get(code)
                if room is None or room.ended:
                    await self._send_http(writer, 404, "Not Found", {"error": "no_such_room"})
                    return

                # GET /l2g/rooms/<code>
                if method == "GET" and len(segs) == 1:
                    if room.password:
                        given = headers.get("x-room-password", "")
                        if not secrets.compare_digest(given, room.password):
                            await self._send_http(writer, 403, "Forbidden", {"error": "wrong_password"})
                            return
                    await self._send_http(
                        writer,
                        200,
                        "OK",
                        {
                            "code": room.code,
                            "size": room.size,
                            "roomBased": room.room_based,
                            "socket": self._ws_url(headers, room.code),
                        },
                    )
                    return

                # GET /l2g/rooms/<code>/ws
                if method == "GET" and len(segs) == 2 and segs[1] == "ws":
                    ws_key = headers.get("sec-websocket-key")
                    if not ws_key or headers.get("upgrade", "").lower() != "websocket":
                        await self._send_http(writer, 400, "Bad Request", {"error": "upgrade_required"})
                        return
                    accept = base64.b64encode(hashlib.sha1((ws_key + WS_GUID).encode("ascii")).digest()).decode("ascii")
                    handshake = (
                        "HTTP/1.1 101 Switching Protocols\r\n"
                        "Upgrade: websocket\r\n"
                        "Connection: Upgrade\r\n"
                        f"Sec-WebSocket-Accept: {accept}\r\n\r\n"
                    ).encode("ascii")
                    writer.write(handshake)
                    await writer.drain()
                    upgraded = True

                    conn = WebSocketConn(reader, writer)
                    room.open_peer(conn)
                    try:
                        async for message in conn.read_text_messages():
                            room.receive(conn, message)
                    finally:
                        room.close_peer(conn)
                    return

            await self._send_http(writer, 404, "Not Found", {"error": "not_found"})
        except Exception as exc:
            LOG.debug("Connection error: %s", exc)
        finally:
            if not upgraded:
                try:
                    writer.close()
                    await writer.wait_closed()
                except Exception:
                    pass


async def run_forever() -> None:
    logging.basicConfig(
        level=os.environ.get("L2G_LOG_LEVEL", "INFO"),
        format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
    )
    host = os.environ.get("L2G_HOST", "127.0.0.1")
    port = int(os.environ.get("L2G_PORT", "4534"))
    name = os.environ.get("L2G_NAME", "Navidrome Listen Together")
    max_size = int(os.environ.get("L2G_MAX_ROOM_SIZE", "12"))

    server = ListenTogetherServer(host=host, port=port, server_name=name, max_room_size=max_size)
    await server.start()

    stop_event = asyncio.Event()
    loop = asyncio.get_running_loop()
    for sig in (signal.SIGINT, signal.SIGTERM):
        loop.add_signal_handler(sig, stop_event.set)
    await stop_event.wait()
    await server.stop()


if __name__ == "__main__":
    asyncio.run(run_forever())
