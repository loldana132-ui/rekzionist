package me.moonworld.moonbans;

public enum PunishmentType {
    BAN,
    BAN_IP,
    MUTE,
    MUTE_IP;

    public boolean isBan() {
        return this == BAN || this == BAN_IP;
    }

    public boolean isMute() {
        return this == MUTE || this == MUTE_IP;
    }

    public boolean isIp() {
        return this == BAN_IP || this == MUTE_IP;
    }
}
