package com.example.raven.ui.jejak;

import android.Manifest;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.R;
import com.example.raven.data.db.ActivityRecord;
import com.example.raven.tracking.TrackingState;
import com.example.raven.util.Fmt;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;

/**
 * Tab Jejak: panel rekam sesi (gelap, seperti panel navigasi) di atas, riwayat dari Room di bawah.
 * Sesi direkam oleh TrackingService; fragment ini hanya menampilkan state-nya.
 */
public class JejakFragment extends Fragment {

    private JejakViewModel vm;
    private SessionAdapter adapter;
    private MaterialButton btnRun, btnWalk, btnCycle, btnStart, btnStop;
    private TextView tvLabel, tvDistance, tvTime, tvPace, tvSteps;
    private RecyclerView rvSessions;
    private View emptySessions;

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (hasLocation()) {
                    vm.start();
                } else {
                    Toast.makeText(requireContext(), R.string.track_need_permission, Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.fragment_jejak, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        super.onViewCreated(v, state);
        vm = new ViewModelProvider(this).get(JejakViewModel.class);

        btnRun = v.findViewById(R.id.btnSportRun);
        btnWalk = v.findViewById(R.id.btnSportWalk);
        btnCycle = v.findViewById(R.id.btnSportCycle);
        btnStart = v.findViewById(R.id.btnTrackStart);
        btnStop = v.findViewById(R.id.btnTrackStop);
        tvLabel = v.findViewById(R.id.tvTrackLabel);
        tvDistance = v.findViewById(R.id.tvTrackDistance);
        tvTime = v.findViewById(R.id.tvTrackTime);
        tvPace = v.findViewById(R.id.tvTrackPace);
        tvSteps = v.findViewById(R.id.tvTrackSteps);
        rvSessions = v.findViewById(R.id.rvSessions);
        emptySessions = v.findViewById(R.id.layoutSessionsEmpty);

        btnRun.setOnClickListener(x -> vm.selectSport("RUN"));
        btnWalk.setOnClickListener(x -> vm.selectSport("WALK"));
        btnCycle.setOnClickListener(x -> vm.selectSport("CYCLE"));
        btnStart.setOnClickListener(x -> {
            if (hasLocation()) {
                vm.start();
            } else {
                permissionLauncher.launch(requiredPermissions());
            }
        });
        btnStop.setOnClickListener(x -> vm.stop());

        adapter = new SessionAdapter(record ->
                SessionDetailSheet.newInstance(record).show(getParentFragmentManager(), "session_detail"));
        rvSessions.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvSessions.setAdapter(adapter);

        vm.tracking().observe(getViewLifecycleOwner(), this::render);
        vm.sport().observe(getViewLifecycleOwner(), this::styleSport);
        vm.sessions().observe(getViewLifecycleOwner(), this::renderSessions);
    }

    private void render(TrackingState s) {
        if (s == null) {
            return;
        }
        boolean active = s.active;
        btnStart.setVisibility(active ? View.GONE : View.VISIBLE);
        btnStop.setVisibility(active ? View.VISIBLE : View.GONE);
        btnRun.setEnabled(!active);
        btnWalk.setEnabled(!active);
        btnCycle.setEnabled(!active);
        tvLabel.setText(active ? TrackingState.labelFor(requireContext(), s.type) : getString(R.string.track_idle));
        tvDistance.setText(Fmt.distance(s.distanceM));
        tvTime.setText(Fmt.duration(s.durationSec));
        tvPace.setText(Fmt.pace(s.paceSecPerKm()));
        tvSteps.setText(String.valueOf(s.steps));

        if (s.message != null) {
            Toast.makeText(requireContext(), s.message, Toast.LENGTH_SHORT).show();
            vm.clearMessage();
        }
    }

    private void renderSessions(List<ActivityRecord> sessions) {
        adapter.submit(sessions);
        boolean empty = sessions == null || sessions.isEmpty();
        emptySessions.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvSessions.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void styleSport(String type) {
        styleChip(btnRun, "RUN".equals(type));
        styleChip(btnWalk, "WALK".equals(type));
        styleChip(btnCycle, "CYCLE".equals(type));
    }

    private void styleChip(MaterialButton button, boolean selected) {
        int background = ContextCompat.getColor(requireContext(),
                selected ? R.color.primary : R.color.nav_chip);
        button.setBackgroundTintList(ColorStateList.valueOf(background));
    }

    private boolean hasLocation() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private String[] requiredPermissions() {
        List<String> permissions = new ArrayList<>();
        permissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        permissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        return permissions.toArray(new String[0]);
    }
}
