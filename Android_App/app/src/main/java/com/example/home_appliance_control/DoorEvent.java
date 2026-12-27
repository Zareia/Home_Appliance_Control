package com.example.home_appliance_control;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One door opening or closing, stamped with the phone's clock when the DOOR message arrived. */
public class DoorEvent {
    private final long timeMillis;
    private final boolean isOpen;

    public DoorEvent(long timeMillis, boolean isOpen) {
        this.timeMillis = timeMillis;
        this.isOpen = isOpen;
    }

    public long getTimeMillis() {
        return timeMillis;
    }

    public boolean isOpen() {
        return isOpen;
    }

    public String getTimestamp() {
        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm:ss - dd/MM/yyyy", Locale.getDefault());
        return sdf.format(new Date(timeMillis));
    }

    public String getStatusText() {
        return isOpen ? "DOOR OPENED" : "DOOR CLOSED";
    }
}
