package com.example.raven.ui.emergency;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.example.raven.R;
import com.example.raven.data.model.EmergencyContact;
import java.util.ArrayList;
import java.util.List;

/**
 * Pengaturan nama pengguna + 1–3 kontak darurat (View). Logika di EmergencySettingsViewModel.
 * Memilih kontak lewat ACTION_PICK tanpa izin READ_CONTACTS.
 */
public class EmergencySettingsActivity extends AppCompatActivity {
    private static final int MAX = EmergencySettingsViewModel.MAX_CONTACTS;

    private EmergencySettingsViewModel vm;
    private EditText etName;
    private final EditText[] names = new EditText[MAX];
    private final EditText[] phones = new EditText[MAX];

    private final ActivityResultLauncher<Intent> pickLauncher = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), r -> vm.onContactPicked(
            r.getResultCode() == Activity.RESULT_OK && r.getData() != null ? r.getData().getData() : null));

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_emergency_settings);
        vm = new ViewModelProvider(this).get(EmergencySettingsViewModel.class);

        etName = findViewById(R.id.etName);
        etName.setText(vm.savedName());

        LinearLayout box = findViewById(R.id.slotsBox);
        for (int i = 0; i < MAX; i++) {
            View slot = LayoutInflater.from(this).inflate(R.layout.item_emergency_contact, box, false);
            ((TextView) slot.findViewById(R.id.tvSlot)).setText(getString(R.string.emg_slot, i + 1));
            names[i] = slot.findViewById(R.id.etContactName);
            phones[i] = slot.findViewById(R.id.etContactPhone);
            EmergencyContact c = vm.savedContact(i);
            names[i].setText(c.name);
            phones[i].setText(c.phone);
            final int idx = i;
            slot.findViewById(R.id.btnPick).setOnClickListener(v -> pick(idx));
            slot.findViewById(R.id.btnClearSlot).setOnClickListener(v -> { names[idx].setText(""); phones[idx].setText(""); });
            box.addView(slot);
        }

        findViewById(R.id.btnSave).setOnClickListener(v -> save());
        observe();
    }

    private void observe() {
        vm.message().observe(this, e -> {
            String m = e.getIfNotHandled();
            if (m != null) Toast.makeText(this, m, Toast.LENGTH_SHORT).show();
        });
        vm.phoneError().observe(this, e -> {
            Integer i = e.getIfNotHandled();
            if (i != null) phones[i].setError("Nomor terlalu pendek");
        });
        vm.slotFill().observe(this, e -> {
            EmergencySettingsViewModel.SlotFill f = e.getIfNotHandled();
            if (f == null) return;
            names[f.slot].setText(f.contact.name);
            phones[f.slot].setText(f.contact.phone);
        });
        vm.done().observe(this, e -> { if (e.getIfNotHandled() != null) finish(); });
    }

    private void pick(int slot) {
        vm.startPicking(slot);
        Intent i = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        try { pickLauncher.launch(i); }
        catch (ActivityNotFoundException e) { vm.pickFailed(); }
    }

    private void save() {
        List<String> n = new ArrayList<>(), p = new ArrayList<>();
        for (int i = 0; i < MAX; i++) {
            n.add(names[i].getText().toString());
            p.add(phones[i].getText().toString());
        }
        vm.save(etName.getText().toString(), n, p);
    }
}
