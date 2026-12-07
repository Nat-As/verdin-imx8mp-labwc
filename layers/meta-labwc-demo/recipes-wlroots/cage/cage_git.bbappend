# Cage runs the touch screen kiosk (kiosk.service, kiosk-session): the GPU
# Test app full screen, nothing else. It links against wlroots 0.17, so the
# Vivante patches of our wlroots bbappend apply to it as they did to labwc
# (EGL GBM platform, glFinish per frame, wl_viv for OpenGL ES clients).
#
# 0001: CAGE_APP_IDS shows only the windows of the kiosk app (the RustDesk
# server of the touch screen mirror starts a connection manager window, which
# would otherwise cover the app), and CAGE_LOG=info|debug for the journal.
# 0002: SIGTERM/SIGINT aborted Cage (wrong handler data) instead of ending it.
FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += " \
    file://0001-Add-CAGE_APP_IDS-show-only-matching-windows-and-CAGE.patch \
    file://0002-Pass-the-wl_display-not-its-address-to-the-signal-ha.patch \
"

# No X11/Xwayland in the image (wlroots and labwc are built without it)
PACKAGECONFIG:remove = "xwayland"
