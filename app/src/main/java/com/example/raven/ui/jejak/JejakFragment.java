package com.example.raven.ui.jejak;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.example.raven.R;

/** Tab Jejak. Versi awal: keadaan kosong yang jujur. Riwayat kunjungan (Room) datang di P5/P6. */
public class JejakFragment extends Fragment {
    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        return inflater.inflate(R.layout.fragment_jejak, container, false);
    }
}
