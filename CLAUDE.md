# CLAUDE.md

Yocto image for the **Toradex Verdin iMX8M Plus** on the **Mallow** carrier board that boots into
a full-screen Avalonia app (GPU Test) in the **Cage** kiosk compositor, with RustDesk remote access
to it and to an on-demand **labwc** desktop of the admin user. Repository: https://github.com/Nat-As/verdin-imx8mp-labwc

## Rules (always follow)

1. **Versioning**: every release gets a new version `va.b.c`:
   - `c`: minor tweaks/fixes (e.g. package additions, config changes)
   - `b`: larger changes
   - `a`: major changes / large compatibility differences
   - **v1.0.0** (2026-10-26) is the first official release; v0.x.y were pre-releases. Releases are
     published as official GitHub releases (marked latest), not pre-releases.
   - Create an annotated git tag with exactly that name (`git tag -a v0.0.3 -m "..."`) for each release.
2. **README.md** must be updated for each release: correct information, and the download link,
   size and SHA-256 of the new release asset.
3. **Hardware verification before push**: after a release is committed, the user must test the
   image **on real hardware**. Do **not** `git push`, push tags, or create the GitHub release until
   the user confirms the hardware test passed.

## Release workflow

1. Set the new version in `config/release.conf` (`LABWC_DEMO_VERSION`; shown on the boot animation
   and in `/etc/argos-release`). Change the layer/config, run `./build.sh` (log:
   `build-logs/latest.log`), fix failures.
2. Verify locally: inspect the rootfs (`build/tmp/work/verdin_imx8mp-tdx-linux/labwc-demo-image/1.0/rootfs`)
   and run the QEMU boot test (see "Testing").
3. Stage the release assets in `release/vX.Y.Z/` (git-ignored):
   - `Verdin-iMX8MP_labwc-Demo-Image-Tezi_vX.Y.Z.tar` (copy of
     `build/deploy/images/verdin-imx8mp/Verdin-iMX8MP_labwc-Demo-Image-Tezi.tar`; GitHub drops `+`
     from asset names, hence the rename)
   - `...tar.sha256`, `labwc-Demo-Image-vX.Y.Z.manifest.txt` (image `.manifest`), `release-notes.md`
4. Update README.md (version, link, size, SHA-256), commit locally, hand the tarball to the user.
   The user installs it over the USB NCM link of Tezi (module 192.168.11.1, host 192.168.11.2):
   `./serve-tezi.sh vX.Y.Z` serves it over HTTP (port 8080) and announces it with Zeroconf
   (`_tezi._tcp`), so Tezi lists it by itself (verified with Tezi on hardware). Ctrl+C stops it.
5. **After the user confirms the hardware test**: `git push origin main`, wait for CI (`gh run watch`)
   to be green, `git tag -a vX.Y.Z` + `git push origin vX.Y.Z`,
   `gh release create vX.Y.Z --title vX.Y.Z --notes-file release/vX.Y.Z/release-notes.md <assets>`
   (no `--prerelease`: it becomes the latest release; this host's `gh` has no `--latest`),
   then verify the README download link (download + `sha256sum`) and the shields.io badges.

## Git

- Commit as the GitHub user **Nat-As** (repo-local identity, already configured):
  `user.name=Nat-As`, `user.email=42288915+Nat-As@users.noreply.github.com`. Do not change the
  global git config.
- `gh` is authenticated as Nat-As; pushes use SSH.
- The project root is both the git repo and a `repo`/Yocto workspace. `.gitignore` is a whitelist:
  only our files are tracked (`layers/meta-labwc-demo`, `build/conf/{local,bblayers}.conf`,
  `config/`, `manifests/`, scripts, docs). Never commit `layers/<third-party>`, `downloads/`,
  `sstate-cache/`, `build/tmp`, `release/`.

## Layout

| Path | Purpose |
|---|---|
| `setup.sh` | `repo init/sync`: Toradex BSP **7.7.0** (`tdxref/default.xml`) + `manifests/labwc-demo.xml` (meta-wayland, meta-qt6 6.11, NXP meta-imx `scarthgap-6.6.52-2.2.2`, all pinned; only `meta-imx/meta-imx-ml` is in `bblayers.conf`) |
| `build.sh` | Logged `bitbake -k labwc-demo-image` |
| `serve-tezi.sh` | Serve a release/build Tezi image to Toradex Easy Installer over the network (USB NCM) |
| `layers/meta-labwc-demo/scripts/nuget-inc.py` | Generate a recipe's pinned NuGet `SRC_URI` `.inc` from a host restore |
| `config/image-packages.conf`, `config/python-packages.conf` | Software lists (included from `build/conf/local.conf`) |
| `layers/meta-labwc-demo/recipes-remote/` | RustDesk binary recipe and `argos-remote` (per-session RustDesk servers, CLI, portal self-test) |
| `layers/meta-labwc-demo/recipes-graphics/labwc-session/` | Touch screen kiosk (`kiosk.service`, `kiosk-session`, `kiosk-app`, Cage) and the admin's labwc desktop (user unit `labwc-admin.service`) |
| `layers/meta-labwc-demo/recipes-wlroots/cage/` | Cage bbappend: 0001 `CAGE_APP_IDS` (only the kiosk app's windows are shown) + `CAGE_LOG`; 0002 signal handler fix (upstream registered `&server.wl_display`, so SIGTERM aborted in `wl_display_terminate`) |
| `config/release.conf` | Image version `LABWC_DEMO_VERSION` (boot animation title, `/etc/argos-release`) |
| `docs/logos/` | Logos of the stack for the README (white tiles, readable in light and dark themes) |
| `build/conf/local.conf` | MACHINE, EULA, threads, Fortran toolchain, display overlays (7" DSI + HDMI) |
| `layers/meta-labwc-demo` | Our layer: image, labwc session, users, bbappends, backported recipes |
| `layers/meta-labwc-demo/conf/layer.conf` | Account names (`LABWC_DEMO_DESKTOP_USER`, `LABWC_DEMO_ADMIN_USER`) |
| `build-qemu-test/` | Test only: qemuarm64 kernel build + `qemu-boot-test.py` |
| `.github/workflows/build.yml` | CI (badge): lint + BitBake parse/resolve with package assertions |

## Image facts

- Accounts: desktop user `argos_user` (autologin session, no general sudo, NOPASSWD power off/reboot),
  admin `alakai_admin` (full sudo). Root login is disabled (no `debug-tweaks`). Shell: fish.
- Touch screen (v1.0.3): `kiosk.service` runs **Cage** (meta-wayland `cage_git`, wlroots 0.17, so
  our wlroots patches apply) as the desktop user via `kiosk-session`; seat via **seatd** (logind's
  `Session.Activate` needs a polkit daemon, which the image does not have). No labwc on the touch
  screen (user decision, v1.0.3): labwc only runs as the admin's virtual desktop.
- NetworkManager (connman removed, systemd-networkd/dnsmasq masked), BlueZ + Blueman.
- SSH (v1.0.4): OpenSSH sshd (socket-activated) instead of Toradex's dropbear, via
  `TASK_BASIC_SSHDAEMON` in `conf/layer.conf` + `IMAGE_FEATURES ssh-server-openssh`; drop-in
  `/etc/ssh/sshd_config.d/10-argos.conf` (`PermitRootLogin no`, openssh bbappend). Why:
  `ssh-copy-id` treats dropbear as root-only and writes `/etc/dropbear/authorized_keys`
  (Permission denied for normal users).
- Python 3.12 + numpy/scipy/pandas/matplotlib/OpenCV/PyQt6, Qt 6.11, dev tools, all kernel
  modules, Realtek out-of-tree `r8152` (preferred via depmod override).
- GPU rendering (v0.2.0): wlroots is built with **only** the gles2 renderer (+ pixman) and three
  patches (`recipes-wlroots/wlroots/files/`, 0003 below): 0001 `WLR_EGL_SKIP_DEVICE` (EGL GBM platform instead
  of the EGL device lookup: stock wlroots segfaults in Vivante's `eglQueryDevicesEXT()`,
  gdb-confirmed) and 0002 `WLR_RENDERER_FINISH` (glFinish per frame, set by kiosk-session; fixes
  black flashes in redrawn areas: Vivante gives no implicit-sync fence). `kiosk-session` (was
  labwc-session until v1.0.2) tries the strategies in `KIOSK_RENDERERS` (default `gles2-render
  gles2 pixman`, `/etc/default/kiosk`) and falls back on a crash, renderer errors in the first
  20 s or no client response in 45 s; state in `/tmp/kiosk-session-<uid>/`. It also forces a
  UTF-8 `LANG` (systemd gives `C`).
- Vulkan was removed in v0.2.0 (v0.1.0-v0.1.4 history): the Vivante VSI Vulkan driver writes
  images in imported (GBM/DMA-BUF) memory in its own tiled layout, so every wlroots Vulkan mode
  showed a black or scrambled screen; only Vulkan-allocated exported buffers worked. Don't
  reintroduce it unless asked. The BSP's Vulkan driver/vulkan-tools still come in via Toradex's
  `packagegroup-vulkan-tools-tdx-graphical`.
- OpenGL ES clients: the Vivante client EGL (no linux-dmabuf support) presents only through its
  vendor protocol `wl_viv`, which its libEGL creates server-side in `eglBindWaylandDisplayWL()`
  (also its own `wl_drm`). wlroots dropped that call in 0.15, so every GL client (GPU Test,
  glmark2) segfaulted on its first EGL call (v0.2.0 rev 1 hardware test, exit 139), with both
  `gles2` and `gles2-render`. wlroots patch 0003 binds the display (`WLR_EGL_NO_BIND_DISPLAY=1`
  disables it; wlroots' own wl_drm is then skipped), adds a fallback `wlr_buffer` type for EGL
  wl_buffers (checked after shm/dmabuf/drm/single-pixel, Weston's order) and imports them as
  `EGL_WAYLAND_BUFFER_WL` images, cached per buffer and re-bound per commit (as NXP Weston does),
  with a Y flip for `EGL_WAYLAND_Y_INVERTED_WL` = false. `labwc-hwaccel-check` reports
  `egl-bind`. GL apps log to the journal (`-t gpu-test`, `-t glmark2`); `gpu-test --journal` is
  used by the launcher entry only, so pipes and files get the output (hwaccel, probe).
- Boot splash (v0.1.3): Plymouth (meta-oe, bbappend: `drm` on, `initrd` off) with the two-step theme
  `argos` (`recipes-graphics/argos-boot-splash`; images from `scripts/make-boot-splash.py`: logo cut
  from the wallpaper + 30 red starburst spinner frames). Kernel fragment `display-builtin.cfg`
  builds DSIM/sn65dsi83/panel-lvds/pwm-bl/pwm-imx27/HDMI PHY in (display ready before userspace
  instead of ~6.5 s) and sets fbcon deferred takeover. `u-boot-distro-boot` bbappend: no
  `console=tty1`, `quiet loglevel=3 logo.nologo`. Cage runs on **tty1** (Plymouth's VT; no
  TTYReset/VHangup/VTDisallocate, which would make fbcon take over), conflicts with
  plymouth-quit/getty@tty1; `kiosk-splash` deactivates Plymouth before Cage and quits it
  (`--retain-splash`) when kiosk-session writes `/tmp/kiosk-session-<uid>/ready`. U-Boot has no
  video support for this board (no LCDIFv3/DSIM/SN65DSI83 drivers): dark until the kernel.
- .NET (v0.1.4): own recipe `recipes-devtools/dotnet/dotnet_10.0.403.bb` (.NET 10 LTS binary SDK,
  runtime 10.0.14; based on meta-mono's, which only has 8.0.7; target: runtime + `dotnet-dev`
  SDK, plus `native` for building). `classes/labwc-demo-dotnet.bbclass` builds C# projects with
  dotnet-native (portable IL, `UseAppHost=false`, offline) into `${libdir}/<app>` + launcher.
  `opencvsharp` 4.6.0.20220608 (matches NXP OpenCV 4.6): native OpenCvSharpExtern built from git,
  managed dll + offline feed from nuget.org nupkgs (`/usr/share/nuget/opencvsharp-feed`).
  Apps: `gpu-test` and `opencv-cs-check` (OpenCL via mangled `cv::ocl` symbols).
- GPU Test (v0.2.1): Avalonia 12.1.4 with its native Wayland backend (`Avalonia.Wayland`,
  `UseWayland()`, opt-in since 12.1; EGL + OpenGL ES, `GlProfiles` forced to GLES 3.0/2.0 because
  on Mesa Avalonia picks desktop GL 4.x, where our GLSL ES shaders crash). Molecule in an
  `OpenGlControlBase` (`MoleculeRenderer`: own 4x MSAA FBO + depth, blit-resolved into Avalonia's
  FBO, opaque clear in the background colour), Avalonia text overlay, opaque window
  (`TransparencyLevel None`, v1.0.3). `glFinish()` after each molecule frame (v1.0.3): Avalonia's
  `OpenGlControlBase` only glFlushes its own context before the window's context samples the
  texture; on Vivante that showed black molecule frames now and then (user report on v1.0.2). Avalonia's
  Wayland render loop doesn't wait for the display (thousands of FPS on Mesa), so a pacer thread
  requests frames at `GPU_TEST_MAX_FPS` (default 60). `GPU_TEST_DMABUF=1` sets
  `UseDmabufSwapchain` (default off: wl_egl_window, the path proven on Vivante). `--headless`
  keeps the EGL GBM FBO path (Vivante has no default EGL display outside Wayland).
  NuGet: `dotnet restore -r linux-arm64`, then `scripts/nuget-inc.py` writes
  `gpu-test-nuget.inc` (21 pinned nupkgs into `${WORKDIR}/nuget-feed`); the dotnet class restores
  only from that feed and builds `-r linux-arm64 --self-contained false` (only arm64
  libSkiaSharp/libHarfBuzzSharp). Avalonia 12 needs `UseHarfBuzz()` (`Avalonia.HarfBuzz`).
  Avalonia.Wayland requires xdg_wm_base >= 3; labwc 0.7.1 offered v2, so the labwc bbappend
  backports upstream a98f2635 (xdg-shell v3 with popup repositioning, in labwc 0.7.3).
- Serial ports from C#: .NET 10's `System.IO.Ports` NuGet package (with
  `runtime.linux-arm64.runtime.native.System.IO.Ports`) covers it; the user decided against Mono
  and RJCP SerialPortStream (v0.2.1).
- Java (v1.0.1): `recipes-devtools/java/temurin-jre_25.0.5.bb`, Eclipse Temurin JRE 25 LTS binary
  (aarch64 tarball from GitHub, build number in `JAVA_BUILD`; versions:
  `https://api.adoptium.net/v3/info/available_releases`) in `/usr/lib/jvm/temurin-25-jre`, tools
  symlinked into `/usr/bin`, `JAVA_HOME` via `/etc/profile.d/java.sh` and
  `/etc/fish/conf.d/java.fish`. LTS chosen over the newest feature release (27). Bundles its own
  libfreetype (`EXCLUDE_FROM_SHLIBS`); AWT/Swing need X11, which the desktop doesn't have.
- Sessions (v1.0.3; v1.0.2 had a labwc kiosk config and a kiosk/desktop switch, removed):
  touch screen = `kiosk.service` -> `kiosk-session` -> `cage -d -s -- kiosk-app` (log `-t kiosk`).
  `kiosk-app` (Cage's only client; Cage exits when it ends) picks the output (`KIOSK_OUTPUT`, else
  LVDS-1 if the touch controller 1-0041 has a driver, else the first other output), turns all
  other outputs off (and again every 5 s: Cage stretches the view over hot-plugged outputs),
  starts the mirror (`argos-remote-session kiosk OUTPUT`) and loops `gpu-test --kiosk`
  (`-t gpu-test`). Cage on SIGTERM only `waitpid()`s its client (no kill), so kiosk-session's
  stop trap also kills Cage's children and exits 0 (a non-zero exit fails the unit, and
  `OnFailure=plymouth-quit` then cancels a restart job), and kiosk-app ends itself when
  `wlr-randr` fails twice. `CAGE_APP_IDS` (`KIOSK_APP_IDS`, default `gpu-test com.github.glmark2.glmark2`)
  hides other windows: RustDesk's runner `gtk_widget_show()`s its CM window before Dart hides it.
  Admin desktop = **user** unit `labwc-admin.service` (ConditionUser admin, Type=notify, the
  autostart imports WAYLAND_DISPLAY and runs `systemd-notify --ready`; headless, pixman,
  `/etc/xdg/labwc-admin`, 1280x800), started **on demand**: drop-in
  `xdg-desktop-portal-wlr.service.d/argos-admin-desktop.conf` Requires/After it (skipped for
  other users), so the first portal capture starts it (user request: labwc only when a remote
  session starts); `ARGOS_REMOTE_ADMIN_DESKTOP=boot` starts it at boot. Caveat: RustDesk calls the
  portal with 1 s D-Bus timeouts (`get_portal`), so the activation chain (portal, xdpw, labwc)
  must be up within about 2 s (the `version` call may time out harmlessly, `CreateSession` waits
  queued); a login error there fails the first connection.
- **Avalonia Application design rule** (user): the GPU Test app (`recipes-dotnet/gpu-test`) has a
  persistent bottom nav bar on every page, left to right Home (molecule), Hamburger (unused),
  Book (unused), Gear (Settings). Settings = Network/Display/Date & Time/Remote Desktop/System/
  About, touch-first with an in-app on-screen keyboard (Fluent theme). Code-only UI in `Pages/`,
  `Ui/`, `Services/`. Privileged settings via `recipes-core/argos-settings`
  (`/usr/libexec/argos/argos-settings-helper`, sudo NOPASSWD for desktop+admin users, strict
  argument checks: time-set, ntp, timezone, rtc-read/sync, hostname, reboot, poweroff); NetworkManager directly with nmcli (`auth-polkit=false`); backlight writable by
  group video (udev rule). UI checked on the host with an Avalonia.Headless screenshot harness
  (scratchpad only, not shipped).
- Remote desktop (v1.0.2, v1.0.3): `recipes-remote/rustdesk` (1.5.3 aarch64 .deb, binary, no root
  service) + `recipes-remote/argos-remote`. One RustDesk per session as systemd **user** unit:
  kiosk `argos-remote.service` (`argos-remote-session kiosk [OUTPUT]` from kiosk-app imports
  WAYLAND_DISPLAY etc. into the user manager), admin `argos-remote-admin.service` (from boot: the
  admin user lingers, `/var/lib/systemd/linger/<admin>`; enabled in the global user
  default.target.wants with ConditionUser; the server `set-environment`s WAYLAND_DISPLAY=wayland-0
  and XDG_CURRENT_DESKTOP for the portal before the desktop exists): `rustdesk --quick_support --server` with
  `RUSTDESK_FORCED_DISPLAY_SERVER=wayland`. Why: RustDesk's root `--service` follows logind seat0
  only and injects with uinput; with `argv[1]=="--server"` the server picks uinput input, and
  `is_server_running()` greps `ps` for "rustdesk --server"; `--quick_support` (Windows-only,
  dropped by the arg parser) avoids both, so capture+input go through the RemoteDesktop portal.
  Ports 21118 (kiosk mirror) / 21119 (admin), IDs random 9 digits (RustDesk's MAC-derived ID
  would collide), passwords random, in `~/.config/argos-remote/` (plaintext password written to
  RustDesk.toml, RustDesk hashes it); options in RustDesk2.toml `[options]` merged by awk
  (direct-server, approve-mode=password, allow-hide-cm ...). `argos-remote info|password|restart|
  test` (python3); `test` = `portal-test` (Gio + GStreamer: RemoteDesktop+ScreenCast session,
  PNG of a frame, optional click). Status in `/run/argos-remote/<session>.json` (tmpfiles, owned
  by the session user). WirePlumber video-only (`90-argos-video-only.conf`).
- Portal: own `xdg-desktop-portal-wlr_0.9.0.bb` + PR #325 (RemoteDesktop, rebased onto v0.9.0,
  squashed) + bundled ext-image-copy-capture XMLs (BSP wayland-protocols 1.32). meta-freescale
  sets `COMPATIBLE_HOST:pn-xdg-desktop-portal-wlr:imxgpu = "(null)"` (claims libgbm lacks
  `gbm_bo_create_with_modifiers2`; this BSP's has it): overridden in the recipe. labwc 0.7.1 has
  wlr-screencopy, virtual pointer/keyboard; so has Cage (plus xdg-output and output management for
  wlr-randr). `chooser_type=none` + `output_name` (written per
  session to `~/.config/xdg-desktop-portal-wlr/config`).
- PipeWire: meta-freescale `PACKAGECONFIG:remove:mx8-nxp-bsp = "gstreamer"` (a `:remove` can't be
  undone), so `recipes-multimedia/pipewire` bbappend neutralises the `gstreamer` flag and adds
  `gst-plugin` (`-Dgstreamer=enabled`, package `gstreamer1.0-pipewire` = RustDesk's pipewiresrc).
- Hostname: `argos-<serial>` via `recipes-core/set-hostname` bbappend
  (`LABWC_DEMO_HOSTNAME_PREFIX` in layer.conf).
- DRM on hardware: `card0`/`renderD128` = Vivante (galcore, no connectors), `card1` = imx-drm
  (HDMI-A-1, LVDS-1 via the DSI-to-LVDS bridge of the 7" display). The 7" panel output always
  reports connected; `kiosk-app` uses another output when the touch controller (I2C 1-0041)
  has no driver.
- Diagnostics on target: `labwc-hwaccel-check` (PASS/WARN/FAIL per item) and `labwc-gpu-probe`
  (`--kms` for the real display), from `recipes-graphics/labwc-demo-gpu-tools`.
- GPU/NPU compute: OpenCL, OpenVX + libnn-imx, RapidOpenVX, G2D, TIM-VX, TensorFlow Lite 2.16 +
  VX delegate (`/usr/lib/libvx_delegate.so`), OpenCV with OpenCL (opencv bbappend).

## Testing

- **Hardware logs** (the user's SSH sessions, dmesg, journal, probe output) go to
  `logs/hardware/vX.Y.Z/<YYYY-MM-DD>_<what>.log` (git-ignored, like `release/`), where `vX.Y.Z` is
  the image version that was running. The user can drop a log in the project root; read it, then
  move it there. Logs can contain board details (serial numbers, addresses): never commit or
  upload them.

- Logs on target: touch screen `journalctl -b -t kiosk -t gpu-test` (not `-u kiosk`), admin desktop
  `-t labwc-admin`, remote desktop `-t argos-remote`.
- QEMU test extras: `EXTRA_CMDS=<file>` (root commands, output in diag.txt), `PULL_FILES="<guest
  paths>"` (copied back over the serial console with base64). No RustDesk client is available on
  the host; `argos-remote test <session> [--click X Y]` exercises the same portal path.
- Full boot test (systemd, seatd, DRM/KMS on virtio-gpu):
  `build-qemu-test/run-kernel-build.sh` once, then
  `XDG_RUNTIME_DIR=/run/user/1000 python3 build-qemu-test/qemu-boot-test.py build-qemu-test/tmp/deploy/images/qemuarm64/Image <qcow2 overlay of the .wic> <outdir>`
  (keep socket paths short; it logs in as the admin user).
- Userspace checks without root: `unshare -r -m -p -f` + `chroot` into an extracted rootfs (binfmt
  qemu-aarch64). Pass `env -i` (the VS Code environment leaks `LOCPATH`). No system D-Bus there,
  so waybar exits in that environment only.

## Pitfalls

- Never start a second `bitbake` while a build is running in `build/`.
- Avoid editing recipes while a build runs (basehash/taskhash noise; rerun afterwards).
- sudo on the build host needs a password: no apt installs; host has no gfortran.
- Image manifests show Debian-renamed package names (`libg2d2`); `IMAGE_INSTALL` needs the
  original names (`imx-gpu-g2d`). Look them up in `build/tmp/pkgdata/<machine>/runtime-reverse/`.
- NXP's meta-imx is under the NXP Software License Agreement: pull it via the manifest, never copy
  its recipes into this MIT repository.
- Backports in our layer exist for Scarthgap gaps: sip 6.16.1 + python3-packaging 24.2 (PyQt6 6.11),
  setuptools-69 compatibility seds (pyqt6-sip, pyqt-builder, sip), scipy `f2py` isolation wrapper,
  matplotlib qhull location. OE's offline `systemctl` only supports `enable`/`mask`/`preset-all`.
