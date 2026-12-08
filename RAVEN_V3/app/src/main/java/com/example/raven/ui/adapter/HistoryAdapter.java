package com.example.raven.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.raven.R;
import com.example.raven.data.ActivityRecord;
import com.example.raven.util.Fmt;

import java.util.ArrayList;
import java.util.List;

/** Daftar sesi olahraga yang sudah tersimpan. */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryHolder> {

    private List<ActivityRecord> items = new ArrayList<>();

    public void submit(List<ActivityRecord> activities) {
        items = activities == null ? new ArrayList<>() : activities;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public HistoryHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_activity, parent, false);
        return new HistoryHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull HistoryHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class HistoryHolder extends RecyclerView.ViewHolder {

        private final TextView type;
        private final TextView date;
        private final TextView distance;
        private final TextView meta;
        private final TextView reward;

        HistoryHolder(@NonNull View itemView) {
            super(itemView);
            type = itemView.findViewById(R.id.tv_activity_type);
            date = itemView.findViewById(R.id.tv_activity_date);
            distance = itemView.findViewById(R.id.tv_activity_distance);
            meta = itemView.findViewById(R.id.tv_activity_meta);
            reward = itemView.findViewById(R.id.tv_activity_reward);
        }

        void bind(ActivityRecord record) {
            type.setText(label(record.type));
            date.setText(Fmt.timeAgo(record.startTime));
            distance.setText(Fmt.distance(record.distanceM));

            double pace = record.distanceM > 0
                    ? record.durationSec / (record.distanceM / 1000.0)
                    : 0;
            meta.setText(Fmt.duration(record.durationSec)
                    + " • pace " + Fmt.pace(pace)
                    + " • " + record.calories + " kkal");
            reward.setText(record.steps + " langkah • +" + record.xpEarned + " XP • +"
                    + record.coinsEarned + " koin");
        }

        private String label(String type) {
            if ("RUN".equals(type)) return "Lari";
            if ("CYCLE".equals(type)) return "Sepeda";
            return "Jalan";
        }
    }
}
