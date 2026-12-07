# OpenSSH is the image's SSH server (TASK_BASIC_SSHDAEMON in conf/layer.conf).
# Drop-in for sshd_config (it includes /etc/ssh/sshd_config.d/*.conf): no
# root login.
FILESEXTRAPATHS:prepend := "${THISDIR}/files:"

SRC_URI += "file://10-argos.conf"

do_install:append() {
    install -d ${D}${sysconfdir}/ssh/sshd_config.d
    install -m 0644 ${WORKDIR}/10-argos.conf ${D}${sysconfdir}/ssh/sshd_config.d/
}

FILES:${PN}-sshd += "${sysconfdir}/ssh/sshd_config.d"
CONFFILES:${PN}-sshd += "${sysconfdir}/ssh/sshd_config.d/10-argos.conf"
