#!/usr/bin/env python3
"""End-to-end HTTP + WebSocket protocol tests for l2g_server.py."""

import asyncio
import base64
import hashlib
import json
import os
import struct
import unittest

from l2g_server import ListenTogetherServer, WS_GUID


async def http_json(port: int, method: str, path: str, body: dict | None = None, headers: dict[str, str] | None = None):
    reader, writer = await asyncio.open_connection("127.0.0.1", port)
    raw_body = json.dumps(body).encode("utf-8") if body is not None else b""
    hdrs = {
        "Host": f"127.0.0.1:{port}",
        "X-Forwarded-Proto": "https",
        "Content-Length": str(len(raw_body)),
    }
    if body is not None:
        hdrs["Content-Type"] = "application/json"
    if headers:
        hdrs.update(headers)
    req = f"{method} {path} HTTP/1.1\r\n" + "".join(f"{k}: {v}\r\n" for k, v in hdrs.items()) + "\r\n"
    writer.write(req.encode("ascii") + raw_body)
    await writer.drain()
    raw = await reader.read()
    writer.close()
    await writer.wait_closed()
    head, _, payload = raw.partition(b"\r\n\r\n")
    status = int(head.split(b" ", 2)[1])
    return status, json.loads(payload.decode("utf-8"))


class MiniWsClient:
    def __init__(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
        self.reader = reader
        self.writer = writer

    @classmethod
    async def connect(cls, port: int, path: str) -> "MiniWsClient":
        reader, writer = await asyncio.open_connection("127.0.0.1", port)
        key = base64.b64encode(os.urandom(16)).decode("ascii")
        req = (
            f"GET {path} HTTP/1.1\r\n"
            f"Host: 127.0.0.1:{port}\r\n"
            "Upgrade: websocket\r\n"
            "Connection: Upgrade\r\n"
            f"Sec-WebSocket-Key: {key}\r\n"
            "Sec-WebSocket-Version: 13\r\n\r\n"
        )
        writer.write(req.encode("ascii"))
        await writer.drain()
        resp = await reader.readuntil(b"\r\n\r\n")
        assert b"101 Switching Protocols" in resp
        expected = base64.b64encode(hashlib.sha1((key + WS_GUID).encode("ascii")).digest()).decode("ascii")
        assert expected.encode("ascii") in resp
        return cls(reader, writer)

    async def send_json(self, obj: dict) -> None:
        payload = json.dumps(obj).encode("utf-8")
        mask = os.urandom(4)
        header = bytearray([0x81])
        length = len(payload)
        if length < 126:
            header.append(0x80 | length)
        else:
            header.append(0x80 | 126)
            header.extend(struct.pack("!H", length))
        header.extend(mask)
        masked = bytes(b ^ mask[i & 3] for i, b in enumerate(payload))
        self.writer.write(bytes(header) + masked)
        await self.writer.drain()

    async def recv_json(self) -> dict:
        head = await asyncio.wait_for(self.reader.readexactly(2), timeout=3.0)
        length = head[1] & 0x7F
        if length == 126:
            length = struct.unpack("!H", await self.reader.readexactly(2))[0]
        elif length == 127:
            length = struct.unpack("!Q", await self.reader.readexactly(8))[0]
        payload = await self.reader.readexactly(length)
        return json.loads(payload.decode("utf-8"))

    async def close(self) -> None:
        self.writer.close()
        await self.writer.wait_closed()


class TestL2GServer(unittest.IsolatedAsyncioTestCase):
    async def test_full_navidrome_room_flow(self):
        srv = ListenTogetherServer(host="127.0.0.1", port=0)
        port = await srv.start()
        try:
            st, health = await http_json(port, "GET", "/l2g/health")
            self.assertEqual(st, 200)
            self.assertEqual(health["protocol"], 1)
            self.assertFalse(health["officialOnly"])

            st, created = await http_json(port, "POST", "/l2g/rooms", {"size": 4, "roomBased": True})
            self.assertEqual(st, 200)
            code = created["code"]
            host_key = created["hostKey"]
            self.assertTrue(created["socket"].startswith("wss://"))

            st, info = await http_json(port, "GET", f"/l2g/rooms/{code}")
            self.assertEqual(st, 200)
            self.assertEqual(info["code"], code)

            host_ws = await MiniWsClient.connect(port, f"/l2g/rooms/{code}/ws")
            await host_ws.send_json({"t": "hello", "v": 1, "name": "hostUser", "hostKey": host_key})
            welcome_host = await host_ws.recv_json()
            self.assertEqual(welcome_host["t"], "welcome")
            self.assertTrue(welcome_host["you"]["host"])

            guest_ws = await MiniWsClient.connect(port, f"/l2g/rooms/{code}/ws")
            await guest_ws.send_json({"t": "hello", "v": 1, "name": "friendUser"})
            welcome_guest = await guest_ws.recv_json()
            self.assertEqual(welcome_guest["t"], "welcome")
            self.assertFalse(welcome_guest["you"]["host"])
            # host receives updated members list
            members_msg = await host_ws.recv_json()
            self.assertEqual(members_msg["t"], "members")
            self.assertEqual(len(members_msg["members"]), 2)

            # host plays a Navidrome track -> both receive load -> both send ready -> both receive start
            nav_track = {
                "yt": "svc:navidrome:tr-42",
                "title": "FEEL",
                "artists": ["Delta Heavy", "Koven"],
                "durationMs": 220000,
                "thumb": "https://music.example.com/rest/getCoverArt.view?id=al-1",
            }
            await host_ws.send_json({"t": "play", "positionMs": 0, "track": nav_track})
            load_h = await host_ws.recv_json()
            load_g = await guest_ws.recv_json()
            self.assertEqual(load_h["t"], "load")
            self.assertEqual(load_g["track"]["yt"], "svc:navidrome:tr-42")

            await host_ws.send_json({"t": "ready", "rev": load_h["rev"]})
            await guest_ws.send_json({"t": "ready", "rev": load_g["rev"]})
            start_h = await host_ws.recv_json()
            start_g = await guest_ws.recv_json()
            self.assertEqual(start_h["t"], "start")
            self.assertEqual(start_g["t"], "start")

            # guest suggests a Navidrome track
            await guest_ws.send_json({"t": "suggest", "track": {"yt": "svc:navidrome:tr-99", "title": "Lost", "artists": ["Delta Heavy"]}})
            sug_h = await host_ws.recv_json()
            sug_g = await guest_ws.recv_json()
            self.assertEqual(sug_h["t"], "suggestions")
            self.assertEqual(sug_g["items"][0]["track"]["yt"], "svc:navidrome:tr-99")

            await host_ws.close()
            await guest_ws.close()
        finally:
            await srv.stop()


if __name__ == "__main__":
    unittest.main()
