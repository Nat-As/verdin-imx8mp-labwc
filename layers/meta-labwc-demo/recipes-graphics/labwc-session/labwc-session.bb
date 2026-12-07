SUMMARY = "Touch screen kiosk and labwc admin desktop for the labwc demo image"
DESCRIPTION = "The touch screen session: a systemd unit that autostarts the Cage \
kiosk compositor as the unprivileged desktop user on tty1 (seat via seatd, user \
session via PAM/pam_systemd) with the GPU Test app full screen and nothing else, \
and a session wrapper that picks a working GPU renderer (OpenGL ES, pixman \
fallback). Plus the admin user's unattended labwc desktop on a virtual output \
(a systemd user unit started on demand by the remote desktop) and default \
labwc, waybar, foot and fuzzel configuration with a wallpaper."
LICENSE = "MIT"
LIC_FILES_CHKSUM = "file://${COMMON_LICENSE_DIR}/MIT;md5=0835ade698e0bcf8506ecda2f7b4f302"

SRC_URI = " \
    file://kiosk-session \
    file://kiosk-app \
    file://kiosk-splash \
    file://kiosk.service \
    file://kiosk-autologin \
    file://kiosk.default \
    file://gpu-benchmark \
    file://labwc-wayland.sh \
    file://90-labwc-demo-gpu.rules \
    file://desktop-user.sudoers \
    file://rc.xml \
    file://menu.xml \
    file://autostart \
    file://environment \
    file://waybar-config.jsonc \
    file://waybar-style.css \
    file://glmark2.desktop \
    file://alakai-wallpaper.png \
    file://labwc-demo.fish \
    file://autostart-admin \
    file://labwc-admin.service \
    file://labwc-admin.default \
"

S = "${WORKDIR}"

inherit systemd useradd features_check

REQUIRED_DISTRO_FEATURES = "wayland systemd pam"

# The desktop user (LABWC_DEMO_DESKTOP_USER, conf/layer.conf). Its password is
# set by the image recipe.
DESKTOP_USER = "${LABWC_DEMO_DESKTOP_USER}"
USERADD_PACKAGES = "${PN}"
GROUPADD_PARAM:${PN} = "-r render; -r input; -r wayland"
USERADD_PARAM:${PN} = "--uid 1000 --create-home --home-dir /home/${DESKTOP_USER} --shell ${bindir}/fish \
    --user-group -G video,input,render,audio,wayland ${DESKTOP_USER}"

SYSTEMD_SERVICE:${PN} = "kiosk.service"
SYSTEMD_AUTO_ENABLE:${PN} = "enable"

do_install() {
    install -Dm0755 ${WORKDIR}/kiosk-session ${D}${bindir}/kiosk-session
    install -Dm0755 ${WORKDIR}/kiosk-app ${D}${libexecdir}/kiosk/kiosk-app
    install -Dm0755 ${WORKDIR}/kiosk-splash ${D}${libexecdir}/kiosk/kiosk-splash
    install -Dm0644 ${WORKDIR}/kiosk.service ${D}${systemd_system_unitdir}/kiosk.service
    sed -i -e 's/@DESKTOP_USER@/${DESKTOP_USER}/g' ${D}${systemd_system_unitdir}/kiosk.service
    install -Dm0644 ${WORKDIR}/kiosk-autologin ${D}${sysconfdir}/pam.d/kiosk-autologin
    install -Dm0644 ${WORKDIR}/kiosk.default ${D}${sysconfdir}/default/kiosk
    install -Dm0644 ${WORKDIR}/labwc-wayland.sh ${D}${sysconfdir}/profile.d/labwc-wayland.sh
    install -Dm0644 ${WORKDIR}/90-labwc-demo-gpu.rules ${D}${sysconfdir}/udev/rules.d/90-labwc-demo-gpu.rules
    install -Dm0440 ${WORKDIR}/desktop-user.sudoers ${D}${sysconfdir}/sudoers.d/${DESKTOP_USER}
    sed -i -e 's/@DESKTOP_USER@/${DESKTOP_USER}/g' ${D}${sysconfdir}/sudoers.d/${DESKTOP_USER}

    # Admin desktop: user unit, started on demand (see argos-remote)
    install -Dm0644 ${WORKDIR}/labwc-admin.service ${D}${systemd_user_unitdir}/labwc-admin.service
    install -Dm0644 ${WORKDIR}/labwc-admin.default ${D}${sysconfdir}/default/labwc-admin
    sed -i -e 's/@ADMIN_USER@/${LABWC_DEMO_ADMIN_USER}/g' \
        ${D}${systemd_user_unitdir}/labwc-admin.service ${D}${sysconfdir}/default/labwc-admin

    # labwc reads $XDG_CONFIG_HOME/labwc first, then $XDG_CONFIG_DIRS/labwc;
    # the admin desktop uses its own directory (labwc -C) with its own
    # autostart, the rest is shared
    for f in rc.xml menu.xml autostart environment; do
        install -Dm0644 ${WORKDIR}/$f ${D}${sysconfdir}/xdg/labwc/$f
    done
    install -Dm0644 ${WORKDIR}/autostart-admin ${D}${sysconfdir}/xdg/labwc-admin/autostart
    for f in rc.xml menu.xml environment; do
        ln -s ../labwc/$f ${D}${sysconfdir}/xdg/labwc-admin/$f
    done

    install -Dm0644 ${WORKDIR}/waybar-config.jsonc ${D}${sysconfdir}/xdg/waybar/config.jsonc
    install -Dm0644 ${WORKDIR}/waybar-style.css ${D}${sysconfdir}/xdg/waybar/style.css

    install -Dm0644 ${WORKDIR}/glmark2.desktop ${D}${datadir}/applications/glmark2-es2-wayland.desktop
    install -Dm0755 ${WORKDIR}/gpu-benchmark ${D}${bindir}/gpu-benchmark

    install -Dm0644 ${WORKDIR}/alakai-wallpaper.png ${D}${datadir}/backgrounds/labwc-demo/wallpaper.png
    install -Dm0644 ${WORKDIR}/labwc-demo.fish ${D}${sysconfdir}/fish/conf.d/labwc-demo.fish
}

FILES:${PN} += " \
    ${systemd_system_unitdir}/kiosk.service \
    ${systemd_user_unitdir}/labwc-admin.service \
    ${libexecdir}/kiosk \
    ${sysconfdir}/xdg \
    ${datadir}/applications \
    ${datadir}/backgrounds \
"

CONFFILES:${PN} += " \
    ${sysconfdir}/default/kiosk \
    ${sysconfdir}/default/labwc-admin \
    ${sysconfdir}/xdg/labwc-admin/autostart \
    ${sysconfdir}/xdg/labwc/rc.xml \
    ${sysconfdir}/xdg/labwc/menu.xml \
    ${sysconfdir}/xdg/labwc/autostart \
    ${sysconfdir}/xdg/labwc/environment \
    ${sysconfdir}/xdg/waybar/config.jsonc \
    ${sysconfdir}/xdg/waybar/style.css \
"
# foot.ini and fuzzel.ini are installed by the foot/fuzzel bbappends

RDEPENDS:${PN} = " \
    cage \
    labwc \
    seatd \
    wlr-randr \
    gawk \
    waybar \
    foot \
    fuzzel \
    swaybg \
    font-awesome-otf \
    ttf-dejavu-sans \
    ttf-dejavu-sans-mono \
    ttf-dejavu-serif \
    fontconfig-utils \
    xkeyboard-config \
    ncurses-terminfo-base \
    bash \
    fish \
    systemd \
    labwc-demo-admin \
    sudo \
    htop \
    procps \
    kbd \
    libpam-runtime \
    pam-plugin-env \
    pam-plugin-loginuid \
    pam-plugin-nologin \
    pam-plugin-unix \
"

# glmark2 desktop entry only makes sense with the GPU stack present
RRECOMMENDS:${PN} = "glmark2 adwaita-icon-theme-cursors gdk-pixbuf-loader-png networkmanager-nmtui blueman"
