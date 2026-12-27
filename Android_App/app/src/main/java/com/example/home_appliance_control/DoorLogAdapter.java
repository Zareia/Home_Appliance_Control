package com.example.home_appliance_control;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class DoorLogAdapter extends RecyclerView.Adapter<DoorLogAdapter.ViewHolder> {

    private final List<DoorEvent> events = new ArrayList<>();   // newest first

    @SuppressLint("NotifyDataSetChanged")
    public void setEvents(List<DoorEvent> newEvents) {
        events.clear();
        events.addAll(newEvents);
        notifyDataSetChanged();
    }

    public void addEvent(DoorEvent event) {
        events.add(0, event); // Latest events first
        notifyItemInserted(0);
    }

    @SuppressLint("NotifyDataSetChanged")
    public void clearEvents() {
        events.clear();
        notifyDataSetChanged();
    }

    public List<DoorEvent> getEvents() {
        return events;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_door_log, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        DoorEvent event = events.get(position);
        holder.tvStatus.setText(event.getStatusText());
        holder.tvTime.setText(event.getTimestamp());

        int color = event.isOpen() ? Color.parseColor("#D32F2F")   // Red for OPEN
                                   : Color.parseColor("#388E3C");  // Green for CLOSED
        holder.tvStatus.setTextColor(color);
        holder.ivIcon.setColorFilter(color);
    }

    @Override
    public int getItemCount() {
        return events.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvStatus;
        final TextView tvTime;
        final ImageView ivIcon;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvStatus = itemView.findViewById(R.id.tvDoorLogStatus);
            tvTime = itemView.findViewById(R.id.tvDoorLogTime);
            ivIcon = itemView.findViewById(R.id.ivDoorLogIcon);
        }
    }
}
