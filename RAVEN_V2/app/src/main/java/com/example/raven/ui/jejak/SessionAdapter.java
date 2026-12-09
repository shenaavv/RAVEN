package com.example.raven.ui.jejak;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.raven.R;
import com.example.raven.data.db.ActivityRecord;
import com.example.raven.tracking.TrackingState;
import com.example.raven.util.Fmt;

import java.util.Collections;
import java.util.List;

/** Daftar sesi yang sudah tersimpan, terbaru di atas. */
public class SessionAdapter extends RecyclerView.Adapter<SessionAdapter.VH> {

    /** Dipanggil saat satu sesi di riwayat diketuk. */
    public interface OnSessionClick {
        void onClick(ActivityRecord record);
    }

    private final OnSessionClick clickListener;
    private List<ActivityRecord> items = Collections.emptyList();

    public SessionAdapter(OnSessionClick clickListener) {
        this.clickListener = clickListener;
    }

    public void submit(List<ActivityRecord> sessions) {
        items = sessions == null ? Collections.emptyList() : sessions;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_session, parent, false);
        return new VH(view);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        ActivityRecord record = items.get(position);
        holder.bind(record);
        holder.itemView.setOnClickListener(v -> clickListener.onClick(record));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {

        private final TextView type;
        private final TextView date;
        private final TextView distance;
        private final TextView meta;

        VH(@NonNull View itemView) {
            super(itemView);
            type = itemView.findViewById(R.id.tvSessionType);
            date = itemView.findViewById(R.id.tvSessionDate);
            distance = itemView.findViewById(R.id.tvSessionDistance);
            meta = itemView.findViewById(R.id.tvSessionMeta);
        }

        void bind(ActivityRecord record) {
            Context context = itemView.getContext();
            type.setText(TrackingState.labelFor(context, record.type));
            date.setText(Fmt.timeAgo(record.startTime));
            distance.setText(Fmt.distance(record.distanceM));
            double pace = record.distanceM > 0 ? record.durationSec / (record.distanceM / 1000.0) : 0;
            meta.setText(Fmt.duration(record.durationSec)
                    + " • pace " + Fmt.pace(pace)
                    + " • " + record.calories + " kkal • " + record.steps + " langkah");
        }
    }
}
