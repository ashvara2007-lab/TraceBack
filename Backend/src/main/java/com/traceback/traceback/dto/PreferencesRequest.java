package com.traceback.traceback.dto;

public class PreferencesRequest {

    private boolean matchNotificationsEnabled = true;
    private boolean requestNotificationsEnabled = true;

    public PreferencesRequest() {
    }

    public boolean isMatchNotificationsEnabled() {
        return matchNotificationsEnabled;
    }

    public boolean isRequestNotificationsEnabled() {
        return requestNotificationsEnabled;
    }

    public void setMatchNotificationsEnabled(boolean matchNotificationsEnabled) {
        this.matchNotificationsEnabled = matchNotificationsEnabled;
    }

    public void setRequestNotificationsEnabled(boolean requestNotificationsEnabled) {
        this.requestNotificationsEnabled = requestNotificationsEnabled;
    }
}
