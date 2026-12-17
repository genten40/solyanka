#!/usr/bin/env python3
"""Минимальный RCON-клиент для smoke-теста команд /solyanka на dev-сервере."""
import socket
import struct
import sys
import time


class Rcon:
    def __init__(self, host="127.0.0.1", port=25575, password="solyanka", timeout=5.0):
        self.sock = socket.create_connection((host, port), timeout=timeout)
        self.sock.settimeout(timeout)
        self.rid = 1
        self._send(3, password)
        rid, _type, _body = self._read()
        if rid == -1:
            raise RuntimeError("RCON: неверный пароль")

    def _send(self, ptype, body):
        payload = struct.pack("<ii", self.rid, ptype) + body.encode("utf-8") + b"\x00\x00"
        self.sock.sendall(struct.pack("<i", len(payload)) + payload)
        self.rid += 1

    def _recv_exact(self, n):
        data = b""
        while len(data) < n:
            chunk = self.sock.recv(n - len(data))
            if not chunk:
                raise RuntimeError("RCON: соединение закрыто")
            data += chunk
        return data

    def _read(self):
        length = struct.unpack("<i", self._recv_exact(4))[0]
        data = self._recv_exact(length)
        rid, ptype = struct.unpack("<ii", data[:8])
        return rid, ptype, data[8:-2].decode("utf-8", "replace")

    def cmd(self, command):
        self._send(2, command)
        _rid, _type, body = self._read()
        return body

    def close(self):
        self.sock.close()


def main():
    commands = sys.argv[1:]
    deadline = time.time() + 240
    rcon = None
    while rcon is None and time.time() < deadline:
        try:
            rcon = Rcon()
        except Exception:
            time.sleep(3)
    if rcon is None:
        print("НЕ УДАЛОСЬ ПОДКЛЮЧИТЬСЯ К RCON")
        return 1
    for command in commands:
        try:
            print(f"> {command}")
            print(f"  {rcon.cmd(command)}")
        except Exception as exc:  # noqa: BLE001
            print(f"  ОШИБКА: {exc}")
            return 1
    rcon.close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
