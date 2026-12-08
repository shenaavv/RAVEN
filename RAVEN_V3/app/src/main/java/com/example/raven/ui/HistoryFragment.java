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
import com.example.raven.ui.adapter.HistoryAdapter;

/** Riwayat seluruh sesi olahraga yang tersimpan di Room. */
public class HistoryFragment extends Fragment {

    public HistoryFragment() {
        super(R.layout.fragment_history);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        GameViewModel viewModel = new ViewModelProvider(requireActivity()).get(GameViewModel.class);

        TextView title = view.findViewById(R.id.tv_history_title);
        TextView empty = view.findViewById(R.id.tv_empty);
        RecyclerView recyclerView = view.findViewById(R.id.rv_history);

        HistoryAdapter adapter = new HistoryAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        viewModel.activities().observe(getViewLifecycleOwner(), activities -> {
            adapter.submit(activities);
            int size = activities == null ? 0 : activities.size();
            title.setText(size + " aktivitas tersimpan");
            empty.setVisibility(size == 0 ? View.VISIBLE : View.GONE);
        });
    }
}
