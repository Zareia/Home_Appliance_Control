package com.example.home_appliance_control;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Saves the door log and the temperature limit on the phone so they survive app restarts. */
public class AppStorage {

    private static final String TAG = "AppStorage";
    private static final String PREFS = "home_appliance_control";
    private static final String KEY_DOOR_LOG = "door_log";
    private static final String KEY_LIMIT = "temp_limit";

    /** Same default as the firmware (DEFAULT_LIMIT_C in app.h). */
    public static final int DEFAULT_LIMIT_C = 30;

    private final SharedPreferences prefs;

    public AppStorage(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Door events, newest first. */
    public List<DoorEvent> loadDoorLog() {
        List<DoorEvent> events = new ArrayList<>();
        String json = prefs.getString(KEY_DOOR_LOG, "[]");
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                events.add(new DoorEvent(o.getLong("t"), o.getBoolean("open")));
            }
        } catch (JSONException e) {
            Log.e(TAG, "Door log is corrupted, starting empty", e);
        }
        return events;
    }

    /** Door events, newest first. */
    public void saveDoorLog(List<DoorEvent> events) {
        JSONArray array = new JSONArray();
        try {
            for (DoorEvent e : events) {
                JSONObject o = new JSONObject();
                o.put("t", e.getTimeMillis());
                o.put("open", e.isOpen());
                array.put(o);
            }
        } catch (JSONException e) {
            Log.e(TAG, "Could not save door log", e);
            return;
        }
        prefs.edit().putString(KEY_DOOR_LOG, array.toString()).apply();
    }

    public int loadLimit() {
        return prefs.getInt(KEY_LIMIT, DEFAULT_LIMIT_C);
    }

    public void saveLimit(int limit) {
        prefs.edit().putInt(KEY_LIMIT, limit).apply();
    }
}
