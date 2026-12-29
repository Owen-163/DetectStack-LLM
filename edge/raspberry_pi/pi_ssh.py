"""Environment-variable-driven SSH helper for edge node management.

Set PI_HOST, PI_USER, and PI_PASS (or use SSH keys) in your environment.
No hostnames, usernames, or passwords are stored in source control.
"""

from __future__ import annotations

import os
import sys


def get_client():
    import paramiko

    host = os.environ.get("PI_HOST", "").strip()
    user = os.environ.get("PI_USER", "pi").strip()
    password = os.environ.get("PI_PASS", "")
    key_path = os.environ.get("PI_KEY_PATH", "").strip() or None

    if not host:
        raise ValueError("Set PI_HOST in environment before using pi_ssh.py")
    if not password and not key_path:
        raise ValueError("Set PI_PASS or PI_KEY_PATH in environment before using pi_ssh.py")

    client = paramiko.SSHClient()
    client.load_system_host_keys()
    client.set_missing_host_key_policy(paramiko.RejectPolicy())
    client.connect(host, username=user, password=password or None, key_filename=key_path, timeout=10)
    return client


def run(cmd: str) -> tuple[str, str, int]:
    client = get_client()
    try:
        _, stdout, stderr = client.exec_command(cmd, timeout=30)
        out = stdout.read().decode("utf-8", errors="replace")
        err = stderr.read().decode("utf-8", errors="replace")
        return out, err, stdout.channel.recv_exit_status()
    finally:
        client.close()


if __name__ == "__main__":
    command = " ".join(sys.argv[1:]) if len(sys.argv) > 1 else "uname -a"
    out, err, code = run(command)
    if out:
        print(out, end="")
    if err:
        print(err, end="", file=sys.stderr)
    sys.exit(code)
