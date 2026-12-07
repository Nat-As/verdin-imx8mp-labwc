# meta-labwc-demo

Yocto layer that turns the Toradex reference multimedia image into a touch
screen kiosk (Cage with an Avalonia app) with a remote labwc desktop for the
Verdin iMX8M Plus on the Mallow carrier board.

See the README.md in the project root for build and usage instructions.

Contents:

- `recipes-images/images/labwc-demo-image.bb`: the image (based on
  `tdx-reference-multimedia-image`, with Weston replaced by labwc)
- `recipes-graphics/labwc-session`: touch screen kiosk (systemd unit, PAM
  service, Cage session wrapper with GLES2 renderer strategies and fallback to
  pixman, 7" panel output detection), the admin's on-demand labwc desktop
  (user unit), default labwc and waybar config, wallpaper, and the desktop
  user (`LABWC_DEMO_DESKTOP_USER`)
- `recipes-graphics/labwc-demo-gpu-tools`: `labwc-gpu-probe` and
  `labwc-hwaccel-check` diagnostics
- `recipes-core/labwc-demo-admin`: administrator account with sudo
  (`LABWC_DEMO_ADMIN_USER`); root login is disabled
- `recipes-bsp/u-boot-env-mallow`: Tezi U-Boot environment with
  `fdt_board=mallow`, so the Mallow device tree is selected on first boot
- `recipes-wlroots`, `recipes-gtk`, `recipes-support`: bbappends for wlroots
  (GLES2 renderer against Vivante, with patches for the Vivante EGL driver),
  Cage (only the kiosk app's windows are shown), labwc (no Xwayland), waybar (trimmed modules), foot and
  fuzzel (demo default config; fuzzel without librsvg), OpenCV (OpenCL)
