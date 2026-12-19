package com.warungka.app.model;

public class LoginDevice {
    public final String id;
    public final String deviceName;
    public final String osVersion;
    public final long lastActiveAt;
    public final boolean current;

    public LoginDevice(String id, String deviceName, String osVersion, long lastActiveAt, boolean current) {
        this.id = id;
        this.deviceName = deviceName;
        this.osVersion = osVersion;
        this.lastActiveAt = lastActiveAt;
        this.current = current;
    }
}
