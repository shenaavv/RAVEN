package com.example.raven.ui.saya;

import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import com.example.raven.R;
import com.example.raven.data.EmergencyContactRepository;
import com.example.raven.ui.emergency.EmergencySettingsActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Locale;

/** Tab Saya: profil singkat, kontak darurat, pengaturan, tentang. */
public class SayaFragment extends Fragment {
    private TextView tvAvatar, tvName, tvStatus;
    private SayaViewModel vm;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.fragment_saya, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        tvAvatar = v.findViewById(R.id.tvAvatar);
        tvName = v.findViewById(R.id.tvName);
        tvStatus = v.findViewById(R.id.tvStatus);
        vm = new ViewModelProvider(this).get(SayaViewModel.class);
        v.findViewById(R.id.rowContacts).setOnClickListener(x ->
            startActivity(new Intent(requireContext(), EmergencySettingsActivity.class)));
        v.findViewById(R.id.rowSettings).setEnabled(false);
        v.findViewById(R.id.rowAbout).setOnClickListener(x ->
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.saya_about)
                .setMessage(R.string.about_body)
                .setPositiveButton(android.R.string.ok, null)
                .show());
        v.findViewById(R.id.rowClearHistory).setOnClickListener(x ->
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.saya_clear_title)
                .setMessage(R.string.saya_clear_body)
                .setNegativeButton(R.string.saya_clear_cancel, null)
                .setPositiveButton(R.string.saya_clear_confirm, (d, w) -> vm.clearHistory())
                .show());
        vm.message().observe(getViewLifecycleOwner(), event -> {
            String text = event == null ? null : event.getIfNotHandled();
            if (text != null) Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show();
        });
    }

    @Override public void onResume() {
        super.onResume();
        bindProfile();
        bindStatus();
    }

    @Override public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && getView() != null) {
            bindProfile();
            bindStatus();
        }
    }

    private void bindStatus() {
        if (tvStatus == null || vm == null) return;
        tvStatus.setText(TextUtils.join("\n", vm.statusLines()));
    }

    /** Nama diambil dari pengaturan kontak darurat (satu-satunya tempat nama disimpan saat ini). */
    private void bindProfile() {
        String name = EmergencyContactRepository.get(requireContext()).userName().trim();
        boolean has = !name.isEmpty();
        tvName.setText(has ? name : getString(R.string.saya_default_name));
        tvAvatar.setText(has ? name.substring(0, 1).toUpperCase(Locale.ROOT) : "R");
    }
}
