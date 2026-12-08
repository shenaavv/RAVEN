package com.example.raven.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.raven.R;
import com.example.raven.sensors.SpeechInput;
import com.example.raven.ui.adapter.ChatAdapter;
import com.google.android.material.button.MaterialButton;

/** Chat dengan AI Coach (Google Gemini), dengan input suara (SpeechInput) dan pencarian tempat terdekat. */
public class CoachFragment extends Fragment {

    private CoachViewModel viewModel;
    private ChatAdapter adapter;
    private RecyclerView recyclerView;
    private EditText input;
    private TextView status;
    private SpeechInput speech;

    private final ActivityResultLauncher<String> micPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    speech.start();
                } else {
                    showStatus(getString(R.string.speech_no_permission));
                }
            });

    public CoachFragment() {
        super(R.layout.fragment_coach);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(CoachViewModel.class);

        recyclerView = view.findViewById(R.id.rv_chat);
        input = view.findViewById(R.id.et_message);
        MaterialButton sendButton = view.findViewById(R.id.btn_send);
        status = view.findViewById(R.id.tv_coach_status);

        if (!viewModel.isAiReady()) {
            status.setVisibility(View.VISIBLE);
            status.setText("GEMINI_API_KEY belum diisi — jawaban memakai mode offline.");
        }

        adapter = new ChatAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(requireContext()));
        recyclerView.setAdapter(adapter);

        viewModel.messages().observe(getViewLifecycleOwner(), messages -> {
            adapter.submit(messages);
            if (messages != null && !messages.isEmpty()) {
                recyclerView.scrollToPosition(messages.size() - 1);
            }
        });

        viewModel.busy().observe(getViewLifecycleOwner(),
                busy -> sendButton.setEnabled(!Boolean.TRUE.equals(busy)));

        sendButton.setOnClickListener(v -> {
            String text = input.getText().toString();
            input.setText("");
            viewModel.send(text);
        });

        speech = new SpeechInput(requireContext(), new SpeechInput.Listener() {
            @Override
            public void onListening() {
                showStatus(getString(R.string.speech_listening));
            }

            @Override
            public void onPartial(String text) {
                input.setText(text);
                input.setSelection(input.getText().length());
            }

            @Override
            public void onResult(String text) {
                input.setText("");
                hideStatusIfAiReady();
                viewModel.send(text);
            }

            @Override
            public void onError(String userMessage) {
                showStatus(userMessage);
            }
        });
        getViewLifecycleOwner().getLifecycle().addObserver(speech);

        view.findViewById(R.id.btn_mic).setOnClickListener(v -> {
            if (speech.isActive()) {
                speech.stop();
                hideStatusIfAiReady();
            } else if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED) {
                speech.start();
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO);
            }
        });

        view.findViewById(R.id.chip_places).setOnClickListener(v ->
                viewModel.send("Cari apotek terdekat"));

        view.findViewById(R.id.chip_plan).setOnClickListener(v ->
                viewModel.send("Buat rencana latihan hari ini"));
        view.findViewById(R.id.chip_zone).setOnClickListener(v ->
                viewModel.send("Zona mana yang sebaiknya saya rebut dulu?"));
        view.findViewById(R.id.chip_pace).setOnClickListener(v ->
                viewModel.send("Tips memperbaiki pace lari saya"));
    }

    private void showStatus(String text) {
        status.setText(text);
        status.setVisibility(View.VISIBLE);
    }

    private void hideStatusIfAiReady() {
        if (viewModel.isAiReady()) {
            status.setVisibility(View.GONE);
        } else {
            status.setText("GEMINI_API_KEY belum diisi — jawaban memakai mode offline.");
        }
    }
}
