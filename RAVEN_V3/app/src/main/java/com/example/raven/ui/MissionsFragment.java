package com.example.raven.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.raven.R;
import com.example.raven.data.Mission;
import com.example.raven.ui.adapter.MissionAdapter;

import java.util.List;

/** Daftar misi harian dengan progres dan klaim hadiah. */
public class MissionsFragment extends Fragment {

    private GameViewModel viewModel;
    private MissionAdapter adapter;
    private TextView hint;

    public MissionsFragment() {
        super(R.layout.fragment_missions);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(GameViewModel.class);

        hint = view.findViewById(R.id.tv_mission_hint);
        RecyclerView recyclerView = view.findViewById(R.id.rv_missions);
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));

        adapter = new MissionAdapter(mission -> viewModel.claimMission(mission.id));
        recyclerView.setAdapter(adapter);

        viewModel.missions().observe(getViewLifecycleOwner(), missions -> {
            adapter.submit(missions);
            hint.setText(readyHint(missions));
        });
    }

    private String readyHint(List<Mission> missions) {
        int ready = 0;
        if (missions != null) {
            for (Mission mission : missions) {
                if (mission.completed && !mission.claimed) {
                    ready++;
                }
            }
        }
        if (ready > 0) {
            return ready + " misi siap diambil hadiahnya";
        }
        return "Progres otomatis terisi dari sensor dan GPS.";
    }
}
