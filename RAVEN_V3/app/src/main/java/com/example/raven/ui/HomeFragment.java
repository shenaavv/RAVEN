package com.example.raven.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.raven.RavenApp;
import com.example.raven.ui.main.MainActivity;
import com.example.raven.R;
import com.example.raven.data.CaptureZone;
import com.example.raven.data.GameRepository;
import com.example.raven.data.Mission;
import com.google.android.material.button.MaterialButton;

import java.util.List;
import java.util.Locale;

/** Beranda: level, XP, koin, streak, statistik, dan rekomendasi AI. */
public class HomeFragment extends Fragment {

    private GameViewModel viewModel;
    private LinearLayout missionsContainer;

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(requireActivity()).get(GameViewModel.class);

        final TextView greeting = view.findViewById(R.id.tv_greeting);
        final TextView levelText = view.findViewById(R.id.tv_level);
        final TextView xpValue = view.findViewById(R.id.tv_xp_value);
        final TextView coins = view.findViewById(R.id.tv_coins);
        final TextView streak = view.findViewById(R.id.tv_streak);
        final ProgressBar levelBar = view.findViewById(R.id.pb_level);
        final TextView totalDistance = view.findViewById(R.id.tv_total_distance);
        final TextView totalSteps = view.findViewById(R.id.tv_total_steps);
        final TextView totalZones = view.findViewById(R.id.tv_total_zones);
        final TextView aiStatus = view.findViewById(R.id.tv_ai_status);
        final TextView recommendation = view.findViewById(R.id.tv_recommendation);
        final MaterialButton askAi = view.findViewById(R.id.btn_ask_ai);
        final MaterialButton startButton = view.findViewById(R.id.btn_start);
        final MaterialButton historyButton = view.findViewById(R.id.btn_history);
        missionsContainer = view.findViewById(R.id.ll_missions);

        RavenApp app = (RavenApp) requireActivity().getApplication();
        aiStatus.setText(app.getGemini().isConfigured()
                ? "Gemini siap membantu"
                : "Mode offline (tanpa API key)");

        viewModel.profile().observe(getViewLifecycleOwner(), p -> {
            if (p == null) {
                return;
            }
            greeting.setText("Hai, " + p.name);
            levelText.setText("LEVEL " + p.level);
            int into = GameRepository.xpIntoLevel(p.xp);
            xpValue.setText(into + " / " + GameRepository.XP_PER_LEVEL + " XP");
            levelBar.setMax(GameRepository.XP_PER_LEVEL);
            levelBar.setProgress(into);
            coins.setText("Koin " + p.coins);
            streak.setText("Streak " + p.streakDays + " hari • " + p.totalActivities + " sesi selesai");
            totalDistance.setText(String.format(Locale.US, "%.1f km", p.totalDistanceM / 1000.0));
            totalSteps.setText(String.valueOf(p.totalSteps));
        });

        viewModel.missions().observe(getViewLifecycleOwner(), this::renderMissions);

        viewModel.zones().observe(getViewLifecycleOwner(), zones -> {
            int captured = 0;
            if (zones != null) {
                for (CaptureZone zone : zones) {
                    if (zone.captured) {
                        captured++;
                    }
                }
            }
            totalZones.setText(captured + "/" + (zones == null ? 0 : zones.size()));
        });

        viewModel.recommendation().observe(getViewLifecycleOwner(), text -> {
            if (text != null && !text.isEmpty()) {
                recommendation.setText(text);
            }
        });

        viewModel.thinking().observe(getViewLifecycleOwner(), busy -> {
            boolean isBusy = Boolean.TRUE.equals(busy);
            askAi.setEnabled(!isBusy);
            askAi.setText(isBusy ? "Menyusun…" : "Minta saran");
        });

        askAi.setOnClickListener(v -> viewModel.askRecommendation());
        startButton.setOnClickListener(v -> ((MainActivity) requireActivity()).openMapTab());
        historyButton.setOnClickListener(v -> ((MainActivity) requireActivity()).openHistoryTab());
        view.findViewById(R.id.btn_open_sensors).setOnClickListener(v ->
                ((MainActivity) requireActivity()).openSensors());
    }

    private void renderMissions(List<Mission> missions) {
        if (missionsContainer == null || !isAdded()) {
            return;
        }
        missionsContainer.removeAllViews();
        int shown = 0;

        if (missions != null) {
            for (Mission mission : missions) {
                if (mission.completed || shown >= 3) {
                    continue;
                }
                missionsContainer.addView(buildRow(mission.title
                        + "  (" + (int) mission.progress + "/" + (int) mission.target + ")"));
                shown++;
            }
        }

        if (shown == 0) {
            missionsContainer.addView(buildRow("Semua misi selesai. Kerja bagus!"));
        }
    }

    private TextView buildRow(String text) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.on_surface));
        tv.setTextSize(13f);
        tv.setPadding(0, 10, 0, 0);
        return tv;
    }
}
