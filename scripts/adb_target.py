"""Serial-specific ADB tunnels shared by the interactive client and device smoke test."""
import argparse
import subprocess
from contextlib import contextmanager


def adb(*args):
    try:
        result = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=12)
    except subprocess.TimeoutExpired as exc:
        raise OSError("ADB timed out") from exc
    if result.returncode:
        raise OSError(result.stderr.strip() or "ADB failed")
    return result.stdout.strip()


def devices():
    return {parts[0]: parts[1] for line in adb("devices").splitlines()[1:]
            if len(parts := line.split()) >= 2}


class SingleTarget(argparse.Action):
    def __call__(self, parser, namespace, values, option_string=None):
        if getattr(namespace, self.dest) is not None:
            parser.error(f"Select just one {option_string} target")
        setattr(namespace, self.dest, values)


class AdbDevice:
    def __init__(self, serial):
        self.serial = serial

    def adb(self, *args):
        return adb("-s", self.serial, *args)

    @contextmanager
    def tunnel(self, direction, local, remote):
        assigned = self.adb(direction, "--no-rebind", local, remote)
        port = int(assigned) if local == "tcp:0" else None
        binding = f"tcp:{port}" if port else local
        try:
            yield port
        finally:
            # A disconnected device's host port may have been reassigned to a peer.
            if direction == "reverse":
                rows = self.adb("reverse", "--list").splitlines()
                owned = any(row.split()[1:] == [binding, remote] for row in rows)
            else:
                rows = adb("forward", "--list").splitlines()
                owned = any(row.split() == [self.serial, binding, remote] for row in rows)
            if owned:
                self.adb(direction, "--remove", binding)
