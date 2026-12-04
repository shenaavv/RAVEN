package com.example.raven.ui.chat;

import android.Manifest;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentManager;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.raven.R;
import com.example.raven.data.model.Place;
import com.example.raven.data.model.PlaceQuery;
import com.example.raven.data.model.Recommendation;
import com.example.raven.ui.map.MapsViewModel;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import java.util.ArrayList;
import java.util.List;

/**
 * Chatbot AI (View). State ada di ChatViewModel; tempat yang diketuk diteruskan ke MapsViewModel (keduanya di-scope ke Activity).
 * Fragment (bukan Dialog biasa) agar sheet & isinya bertahan saat layar diputar.
 */
public class ChatSheet extends BottomSheetDialogFragment {
    public static final String TAG = "chat";

    private ChatViewModel vm;
    private MapsViewModel mapsVm;
    private final List<ChatItem> shown = new ArrayList<>();
    private ChatAdapter adapter;
    private RecyclerView rv;
    private EditText et;

    private final ActivityResultLauncher<Void> camLauncher = registerForActivityResult(
        new ActivityResultContracts.TakePicturePreview(), bmp -> { if (bmp != null) sendImage(bmp); });

    private final ActivityResultLauncher<String> camPerm = registerForActivityResult(
        new ActivityResultContracts.RequestPermission(), granted -> {});

    /** Buka sheet; tidak membuat duplikat jika sudah terbuka. */
    public static void show(FragmentManager fm) {
        if (fm.findFragmentByTag(TAG) == null) new ChatSheet().show(fm, TAG);
    }

    @NonNull @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog d = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        d.setOnShowListener(x -> {
            View sheet = d.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (sheet != null) sheet.setBackgroundColor(Color.TRANSPARENT);
            d.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
            d.getBehavior().setSkipCollapsed(true);
        });
        return d;
    }

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle state) {
        View v = inflater.inflate(R.layout.sheet_chat, container, false);
        v.setMinimumHeight((int) (getResources().getDisplayMetrics().heightPixels * 0.82));
        return v;
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle state) {
        ViewModelProvider provider = new ViewModelProvider(requireActivity());
        vm = provider.get(ChatViewModel.class);
        mapsVm = provider.get(MapsViewModel.class);

        rv = v.findViewById(R.id.rvChat);
        et = v.findViewById(R.id.etChat);
        ImageButton btnSend = v.findViewById(R.id.btnChatSend);
        ImageButton btnCam = v.findViewById(R.id.btnChatCamera);

        adapter = new ChatAdapter(shown, new ChatAdapter.Listener() {
            @Override public void onRoute(Place p, Recommendation.Result r) {
                mapsVm.pickFromChat(p, r.all, r.query.routeMode());
                dismiss();
            }
            @Override public void onShowAll(Recommendation.Result r) {
                mapsVm.showAllFromChat(r.all);
                dismiss();
            }
            @Override public void onRetry(PlaceQuery q) { vm.recommend(q); }
        });
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        LinearLayout row = v.findViewById(R.id.quickRow);
        for (String q : new String[]{"Aku lagi sakit", "Motor mogok", "Laper nih", "Butuh apotek"}) {
            TextView t = new TextView(requireContext());
            t.setText(q);
            t.setTextSize(13);
            t.setTextColor(requireContext().getColor(R.color.primary));
            t.setBackgroundResource(R.drawable.bg_chip);
            t.setPadding(dp(14), dp(8), dp(14), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(8));
            t.setLayoutParams(lp);
            t.setOnClickListener(x -> vm.send(q, null));
            row.addView(t);
        }

        btnSend.setOnClickListener(x -> kirim());
        btnCam.setOnClickListener(x -> requestCamera());
        et.setOnEditorActionListener((tv, id, e) -> {
            if (id == EditorInfo.IME_ACTION_SEND) { kirim(); return true; }
            return false;
        });

        vm.items().observe(getViewLifecycleOwner(), list -> {
            shown.clear();
            shown.addAll(list);
            adapter.notifyDataSetChanged();
            rv.scrollToPosition(shown.size() - 1);
        });
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void kirim() {
        String t = et.getText().toString().trim();
        et.setText("");
        vm.send(t, null);
    }

    private void sendImage(Bitmap b) {
        String t = et.getText().toString().trim();
        et.setText("");
        vm.send(t, b);
    }

    private void requestCamera() {
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
            camLauncher.launch(null);
        else camPerm.launch(Manifest.permission.CAMERA);
    }
}
