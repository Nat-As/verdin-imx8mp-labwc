#!/usr/bin/env python3
"""Boot the labwc demo image's rootfs in qemu-system-aarch64 and check that the
touch screen kiosk (Cage) comes up from systemd at boot, and the remote
desktop servers (the admin's labwc desktop starts only on demand).

Test tooling only (not part of the image). Uses the generic qemuarm64 kernel
from build-qemu-test, the image's .wic (rootfs = partition 2), virtio-gpu as
the DRM/KMS device and virtio keyboard/tablet as input. The i.MX-specific
hardware (Vivante GPU, LCDIF/HDMI) cannot be emulated, so wlroots falls back
to the pixman renderer here.

Usage: qemu-boot-test.py <Image> <disk.wic> <workdir>
Produces <workdir>/serial.log, <workdir>/diag.txt and <workdir>/screen-*.png.

EXTRA_CMDS=<file>: more commands (one per line, run as root after the standard
checks, output in diag.txt). PULL_FILES="<guest path> ...": copy these files
from the guest into <workdir> afterwards (base64 over the serial console).
"""
import base64
import os
import re
import socket
import subprocess
import sys
import threading
import time

kernel, disk, work = sys.argv[1:4]
os.makedirs(work, exist_ok=True)
# AF_UNIX paths are limited to 108 bytes: keep the sockets in a short dir
sock_dir = os.environ.get("XDG_RUNTIME_DIR") or "/tmp"
ser_path = os.path.join(sock_dir, f"lwq-{os.getpid()}-serial.sock")
mon_path = os.path.join(sock_dir, f"lwq-{os.getpid()}-monitor.sock")
for p in (ser_path, mon_path):
    if os.path.exists(p):
        os.unlink(p)

qemu = subprocess.Popen([
    "qemu-system-aarch64", "-M", "virt", "-cpu", "cortex-a57", "-smp", "4", "-m", "2048",
    "-kernel", kernel,
    # Like the board's boot script: kernel console on serial only, quiet
    "-append", "root=/dev/vda2 rw rootwait console=ttyAMA0 quiet loglevel=3 logo.nologo",
    "-drive", f"file={disk},if=virtio,format={'qcow2' if disk.endswith('.qcow2') else 'raw'}",
    "-device", "virtio-gpu-pci,xres=1280,yres=800",
    "-device", "virtio-keyboard-pci", "-device", "virtio-tablet-pci",
    "-netdev", "user,id=n0", "-device", "virtio-net-pci,netdev=n0",
    "-display", "none",
    "-serial", f"unix:{ser_path},server=on,wait=off",
    "-monitor", f"unix:{mon_path},server=on,wait=off",
], stdout=open(os.path.join(work, "qemu.out"), "w"), stderr=subprocess.STDOUT)

for _ in range(100):
    if os.path.exists(ser_path) and os.path.exists(mon_path):
        break
    time.sleep(0.1)

ser = socket.socket(socket.AF_UNIX)
ser.connect(ser_path)
ser.settimeout(1)
log = open(os.path.join(work, "serial.log"), "wb")
buf = b""


def read_until(token, timeout):
    global buf
    end = time.time() + timeout
    while time.time() < end:
        if token.encode() in buf:
            i = buf.index(token.encode()) + len(token)
            out, buf = buf[:i], buf[i:]
            return out.decode(errors="replace")
        try:
            data = ser.recv(4096)
        except socket.timeout:
            continue
        if not data:
            break
        log.write(data)
        log.flush()
        buf += data
    raise TimeoutError(f"timeout waiting for {token!r}")


def send(line):
    ser.sendall(line.encode() + b"\n")


def screendump(name):
    mon = socket.socket(socket.AF_UNIX)
    mon.connect(mon_path)
    ppm = os.path.join(work, name + ".ppm")
    mon.sendall(f"screendump {ppm}\n".encode())
    time.sleep(3)
    mon.close()
    subprocess.run(["convert", ppm, os.path.join(work, name + ".png")], check=False)


# BOOT_FRAMES=1: screenshot every ~1.5 s from power-on (boot splash, handoff
# to the desktop) as boot-NNN.png, with the time since power-on in boot-times.txt
stop_frames = threading.Event()


def capture_frames():
    n = 0
    start = time.time()
    times = open(os.path.join(work, "boot-times.txt"), "w")
    while not stop_frames.is_set() and time.time() - start < 240:
        ppm = os.path.join(work, "boot-%03d.ppm" % n)
        try:
            mon = socket.socket(socket.AF_UNIX)
            mon.connect(mon_path)
            mon.sendall(f"screendump {ppm}\n".encode())
            time.sleep(0.4)
            mon.close()
            times.write("boot-%03d %.1f\n" % (n, time.time() - start))
            times.flush()
        except OSError:
            pass
        n += 1
        stop_frames.wait(1.1)
    for i in range(n):
        ppm = os.path.join(work, "boot-%03d.ppm" % i)
        if os.path.exists(ppm):
            subprocess.run(["convert", ppm, ppm[:-4] + ".png"], check=False)
            os.unlink(ppm)


frames_thread = None
if os.environ.get("BOOT_FRAMES"):
    frames_thread = threading.Thread(target=capture_frames, daemon=True)
    frames_thread.start()

MARK = "__CMD_DONE__"

# Accounts of the image (conf/layer.conf of meta-labwc-demo)
DESKTOP = os.environ.get("DESKTOP_USER", "argos_user")
ADMIN = os.environ.get("ADMIN_USER", "alakai_admin")
ADMIN_PW = os.environ.get("ADMIN_PASSWORD", "alakai_admin")


def run(cmd, timeout=120):
    # The marker is split in the command line so that the terminal's echo of
    # the command never matches it; only the command's own output does.
    send(f"{cmd}; echo __CMD\"\"_DONE__")
    return read_until(MARK, timeout)


try:
    # Root login is disabled: log in as the admin user and elevate with sudo
    read_until("login:", 900)
    send(ADMIN)
    read_until("assword:", 60)
    send(ADMIN_PW)
    time.sleep(5)
    send("exec sudo -i bash")
    read_until("assword:", 60)
    send(ADMIN_PW)
    time.sleep(3)
    send("export PS1='# '")
    run("export SYSTEMD_PAGER= SYSTEMD_COLORS=0 TERM=dumb; stty cols 200")
    # Give the kiosk (Cage) and its clients time to come up under TCG
    time.sleep(int(os.environ.get("SETTLE", "150")))
    if frames_thread:
        stop_frames.set()
        frames_thread.join()
    screendump("screen-boot")
    diag = []
    for cmd in [
        "systemctl is-system-running; systemctl get-default",
        "systemctl --no-pager status seatd kiosk | head -40",
        "loginctl list-sessions --no-legend; loginctl list-users --no-legend; cat /sys/class/tty/tty0/active",
        "ps -eo user,pid,args | grep -E 'seatd|cage|labwc|waybar|swaybg|rustdesk|dbus-daemon' | grep -v grep",
        "journalctl -b -t kiosk --no-pager -o cat | grep -E 'kiosk-session|kiosk-app|Creating .* renderer|Bound the Wayland|Not showing|Seat opened|ERROR' | head -30",
        "journalctl -b -u seatd --no-pager | tail -15",
        "cat /tmp/kiosk-session-*/renderer; echo failed:; cat /tmp/kiosk-session-*/failed",
        "labwc-hwaccel-check -q 2>&1 | head -45",
        "pgrep -a plymouthd || echo 'plymouthd not running'; systemctl is-active plymouth-start plymouth-quit plymouth-quit-wait getty@tty1 kiosk; cat /proc/cmdline",
        "journalctl -b --no-pager -o short-monotonic -u plymouth-start -u kiosk | grep -iE 'plymouth|splash|Started|Starting' | head -20",
        "ls -la /dev/dri; id dev",
        f"env | grep DISPLAY; sudo -u {DESKTOP} -i sh -c 'env | grep -E DISPLAY'",
        "grep -E '^root:' /etc/shadow | cut -d: -f1-2; cat /etc/default/dropbear",
        "systemd-cgls --no-pager -u user.slice | head -30",
        # Admin desktop: RustDesk from boot, labwc not started before a connection
        f"systemctl --user -M {ADMIN}@ is-active argos-remote-admin.service labwc-admin.service xdg-desktop-portal-wlr.service",
        "journalctl -b -t argos-remote -t labwc-admin --no-pager -o cat | tail -20",
        "argos-remote info",
        "journalctl -b --no-pager _UID=1000 -o cat | grep -E 'kiosk|Creating .* renderer|GLES2|EGL|Failed|ERROR' | head -30",
    ]:
        diag.append(f"$ {cmd}\n{run(cmd)}\n")
    extra = os.environ.get("EXTRA_CMDS")
    if extra:
        for cmd in open(extra).read().splitlines():
            if cmd.strip() and not cmd.lstrip().startswith("#"):
                diag.append(f"$ {cmd}\n{run(cmd, timeout=300)}\n")
    for path in os.environ.get("PULL_FILES", "").split():
        out = run(f"base64 -w0 {path}; echo")
        blobs = re.findall(r"[A-Za-z0-9+/=]{64,}", out)
        if blobs:
            with open(os.path.join(work, os.path.basename(path)), "wb") as f:
                f.write(base64.b64decode(max(blobs, key=len)))
            diag.append(f"$ pull {path}: ok\n")
        else:
            diag.append(f"$ pull {path}: not found\n")
    # Launch a terminal into the running session as the desktop user
    # (LAUNCH: another command line, e.g. a .desktop Exec line; no ' quotes)
    launch = os.environ.get("LAUNCH", "foot -T htop htop")
    run(f"cd /tmp && runuser -u {DESKTOP} -- env XDG_RUNTIME_DIR=/run/user/1000 WAYLAND_DISPLAY=wayland-0 LANG=en_US.UTF-8 sh -c '{launch} >/tmp/foot.log 2>&1 &'")
    time.sleep(60)
    screendump("screen-foot")
    diag.append(f"$ cat /tmp/foot.log\n{run('cat /tmp/foot.log')}\n")
    diag.append("$ journalctl -b -t gpu-test -t glmark2\n"
                f"{run('journalctl -b -t gpu-test -t glmark2 --no-pager -o cat | tail -n 20')}\n")
    # Restart the session to make sure the unit is restartable
    diag.append(f"$ systemctl restart kiosk\n{run('systemctl restart kiosk; sleep 5; systemctl is-active kiosk')}\n")
    with open(os.path.join(work, "diag.txt"), "w") as f:
        f.write("".join(diag))
    send("poweroff")
    time.sleep(20)
finally:
    qemu.kill()
    log.close()
