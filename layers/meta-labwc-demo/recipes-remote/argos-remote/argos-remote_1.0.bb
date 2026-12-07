SUMMARY = "Remote desktop (RustDesk) for the labwc demo image"
DESCRIPTION = "Runs two RustDesk servers: one for the touch screen (mirror of \
the kiosk app, desktop user) and one for the unattended labwc desktop of the \
admin user, whose user manager runs from boot (lingering); that desktop starts \
with the first connection. Screen capture and input go through \
xdg-desktop-portal (ScreenCast and RemoteDesktop of xdg-desktop-portal-wlr) and \
PipeWire. argos-remote shows the IDs, ports and passwords and changes \
passwords."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = " \
    file://argos-remote \
    file://argos-remote-server \
    file://argos-remote-session \
    file://argos-remote.service \
    file://argos-remote-admin.service \
    file://argos-admin-desktop.conf \
    file://argos-remote.default \
    file://argos-remote.tmpfiles \
    file://90-argos-video-only.conf \
    file://portal-test \
"

S = "${WORKDIR}"

inherit features_check allarch
REQUIRED_DISTRO_FEATURES = "systemd wayland"

do_install() {
    install -Dm0755 ${WORKDIR}/argos-remote ${D}${bindir}/argos-remote
    sed -i -e 's/@DESKTOP_USER@/${LABWC_DEMO_DESKTOP_USER}/g' \
        -e 's/@ADMIN_USER@/${LABWC_DEMO_ADMIN_USER}/g' ${D}${bindir}/argos-remote
    install -Dm0755 ${WORKDIR}/argos-remote-server ${D}${libexecdir}/argos-remote/argos-remote-server
    install -Dm0755 ${WORKDIR}/argos-remote-session ${D}${bindir}/argos-remote-session
    install -Dm0755 ${WORKDIR}/portal-test ${D}${libexecdir}/argos-remote/portal-test
    install -Dm0644 ${WORKDIR}/argos-remote.service ${D}${systemd_user_unitdir}/argos-remote.service
    # Admin desktop: its server runs from boot in the admin user's user
    # manager (lingering), and the desktop starts with the portal
    install -Dm0644 ${WORKDIR}/argos-remote-admin.service ${D}${systemd_user_unitdir}/argos-remote-admin.service
    sed -i -e 's/@ADMIN_USER@/${LABWC_DEMO_ADMIN_USER}/g' ${D}${systemd_user_unitdir}/argos-remote-admin.service
    install -d ${D}${systemd_user_unitdir}/default.target.wants
    ln -s ../argos-remote-admin.service ${D}${systemd_user_unitdir}/default.target.wants/argos-remote-admin.service
    install -Dm0644 ${WORKDIR}/argos-admin-desktop.conf \
        ${D}${systemd_user_unitdir}/xdg-desktop-portal-wlr.service.d/argos-admin-desktop.conf
    install -d ${D}${localstatedir}/lib/systemd/linger
    touch ${D}${localstatedir}/lib/systemd/linger/${LABWC_DEMO_ADMIN_USER}
    install -Dm0644 ${WORKDIR}/argos-remote.default ${D}${sysconfdir}/default/argos-remote
    install -Dm0644 ${WORKDIR}/argos-remote.tmpfiles ${D}${nonarch_libdir}/tmpfiles.d/argos-remote.conf
    sed -i -e 's/@DESKTOP_USER@/${LABWC_DEMO_DESKTOP_USER}/g' \
        -e 's/@ADMIN_USER@/${LABWC_DEMO_ADMIN_USER}/g' ${D}${nonarch_libdir}/tmpfiles.d/argos-remote.conf
    install -Dm0644 ${WORKDIR}/90-argos-video-only.conf \
        ${D}${datadir}/wireplumber/wireplumber.conf.d/90-argos-video-only.conf
}

FILES:${PN} += " \
    ${systemd_user_unitdir} \
    ${localstatedir}/lib/systemd/linger \
    ${nonarch_libdir}/tmpfiles.d \
    ${datadir}/wireplumber \
"
CONFFILES:${PN} = "${sysconfdir}/default/argos-remote"

RDEPENDS:${PN} = " \
    rustdesk \
    xdg-desktop-portal \
    xdg-desktop-portal-wlr \
    pipewire \
    wireplumber \
    gstreamer1.0-pipewire \
    bash \
    gawk \
    coreutils \
    iproute2 \
    python3-core \
    python3-json \
    python3-netclient \
    python3-pygobject \
    gstreamer1.0-plugins-good-png \
    util-linux-runuser \
    labwc-session \
    labwc-demo-admin \
"
