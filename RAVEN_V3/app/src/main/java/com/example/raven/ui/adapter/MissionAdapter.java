package com.example.raven.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.raven.R;
import com.example.raven.data.Mission;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/** Daftar misi harian beserta progres dan tombol klaim hadiah. */
public class MissionAdapter extends RecyclerView.Adapter<MissionAdapter.MissionHolder> {

    public interface OnClaimListener {
        void onClaim(Mission mission);
    }

    private List<Mission> items = new ArrayList<>();
    private final OnClaimListener listener;

    public MissionAdapter(OnClaimListener listener) {
        this.listener = listener;
    }

    public void submit(List<Mission> missions) {
        items = missions == null ? new ArrayList<>() : missions;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public MissionHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_mission, parent, false);
        return new MissionHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MissionHolder holder, int position) {
        holder.bind(items.get(position), listener);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class MissionHolder extends RecyclerView.ViewHolder {

        private final TextView title;
        private final TextView description;
        private final TextView reward;
        private final TextView progressText;
        private final ProgressBar progressBar;
        private final MaterialButton claimButton;

        MissionHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.tv_mission_title);
            description = itemView.findViewById(R.id.tv_mission_desc);
            reward = itemView.findViewById(R.id.tv_mission_reward);
            progressText = itemView.findViewById(R.id.tv_mission_progress);
            progressBar = itemView.findViewById(R.id.pb_mission);
            claimButton = itemView.findViewById(R.id.btn_claim);
        }

        void bind(final Mission mission, final OnClaimListener listener) {
            title.setText(mission.title);
            description.setText(mission.description);
            reward.setText(mission.claimed ? "Selesai" : "+" + mission.rewardXp + " XP");

            int percent = mission.target > 0
                    ? (int) Math.min(100, (mission.progress / mission.target) * 100)
                    : 0;
            progressBar.setProgress(percent);
            progressText.setText((int) mission.progress + " / " + (int) mission.target);

            if (mission.completed && !mission.claimed) {
                claimButton.setVisibility(View.VISIBLE);
                claimButton.setOnClickListener(v -> {
                    if (listener != null) {
                        listener.onClaim(mission);
                    }
                });
            } else {
                claimButton.setVisibility(View.GONE);
                claimButton.setOnClickListener(null);
            }
        }
    }
}
