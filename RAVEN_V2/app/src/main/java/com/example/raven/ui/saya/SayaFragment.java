package com.example.raven.ui.saya;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.raven.R;
import com.example.raven.data.EmergencyContactRepository;
import com.example.raven.ui.emergency.EmergencySettingsActivity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Locale;

/** Tab Saya: profil singkat, kontak darurat, pengaturan, tentang. */
public class SayaFragment extends Fragment {
    private TextView tvAvatar, tvName;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.fragment_saya, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        tvAvatar = v.findViewById(R.id.tvAvatar);
        tvName = v.findViewById(R.id.tvName);
        v.findViewById(R.id.rowContacts).setOnClickListener(x ->
            startActivity(new Intent(requireContext(), EmergencySettingsActivity.class)));
        v.findViewById(R.id.rowSettings).setEnabled(false);
        v.findViewById(R.id.rowAbout).setOnClickListener(x ->
            new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.saya_about)
                .setMessage(R.string.about_body)
                .setPositiveButton(android.R.string.ok, null)
                .show());
    }

    @Override public void onResume() {
        super.onResume();
        bindProfile();
    }

    @Override public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && getView() != null) bindProfile();
    }

    /** Nama diambil dari pengaturan kontak darurat (satu-satunya tempat nama disimpan saat ini). */
    private void bindProfile() {
        String name = EmergencyContactRepository.get(requireContext()).userName().trim();
        boolean has = !name.isEmpty();
        tvName.setText(has ? name : getString(R.string.saya_default_name));
        tvAvatar.setText(has ? name.substring(0, 1).toUpperCase(Locale.ROOT) : "R");
    }
}
