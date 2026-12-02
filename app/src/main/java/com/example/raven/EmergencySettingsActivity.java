package com.example.raven;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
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
import java.util.ArrayList;
import java.util.List;

/** Pengaturan nama pengguna + 1–3 kontak darurat. Memilih kontak lewat ACTION_PICK tanpa izin READ_CONTACTS. */
public class EmergencySettingsActivity extends AppCompatActivity {
    private EditText etName;
    private final EditText[] names = new EditText[EmergencyPrefs.MAX_CONTACTS];
    private final EditText[] phones = new EditText[EmergencyPrefs.MAX_CONTACTS];
    private int pickingSlot = -1;
    private EmergencyPrefs prefs;

    private final ActivityResultLauncher<Intent> pickLauncher = registerForActivityResult(
        new ActivityResultContracts.StartActivityForResult(), r -> {
            if (r.getResultCode() == Activity.RESULT_OK && r.getData() != null && r.getData().getData() != null)
                fillFromContact(r.getData().getData());
            pickingSlot = -1;
        });

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_emergency_settings);
        prefs = new EmergencyPrefs(this);
        if (b != null) pickingSlot = b.getInt("pickingSlot", -1);

        etName = findViewById(R.id.etName);
        etName.setText(prefs.userName());

        LinearLayout box = findViewById(R.id.slotsBox);
        for (int i = 0; i < EmergencyPrefs.MAX_CONTACTS; i++) {
            View slot = LayoutInflater.from(this).inflate(R.layout.item_emergency_contact, box, false);
            ((TextView) slot.findViewById(R.id.tvSlot)).setText(getString(R.string.emg_slot, i + 1));
            names[i] = slot.findViewById(R.id.etContactName);
            phones[i] = slot.findViewById(R.id.etContactPhone);
            EmergencyPrefs.Contact c = prefs.contactAt(i);
            names[i].setText(c.name);
            phones[i].setText(c.phone);
            final int idx = i;
            slot.findViewById(R.id.btnPick).setOnClickListener(v -> pick(idx));
            slot.findViewById(R.id.btnClearSlot).setOnClickListener(v -> { names[idx].setText(""); phones[idx].setText(""); });
            box.addView(slot);
        }

        findViewById(R.id.btnSave).setOnClickListener(v -> save());
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("pickingSlot", pickingSlot);
    }

    private void pick(int slot) {
        pickingSlot = slot;
        Intent i = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
        try { pickLauncher.launch(i); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "Aplikasi kontak tidak tersedia, isi manual ya.", Toast.LENGTH_SHORT).show(); }
    }

    private void fillFromContact(Uri uri) {
        if (pickingSlot < 0 || pickingSlot >= EmergencyPrefs.MAX_CONTACTS) return;
        String[] cols = {ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER};
        try (Cursor c = getContentResolver().query(uri, cols, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                names[pickingSlot].setText(c.getString(0));
                phones[pickingSlot].setText(c.getString(1));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membaca kontak, isi manual ya.", Toast.LENGTH_SHORT).show();
        }
    }

    private void save() {
        List<EmergencyPrefs.Contact> slots = new ArrayList<>();
        int filled = 0;
        for (int i = 0; i < EmergencyPrefs.MAX_CONTACTS; i++) {
            String phone = phones[i].getText().toString().trim();
            if (!phone.isEmpty() && phone.replaceAll("[^0-9]", "").length() < 8) {
                phones[i].setError("Nomor terlalu pendek");
                return;
            }
            if (!phone.isEmpty()) filled++;
            slots.add(new EmergencyPrefs.Contact(names[i].getText().toString(), phone));
        }
        prefs.save(etName.getText().toString(), slots);
        Toast.makeText(this, filled == 0 ? "Tersimpan. Tambahkan minimal 1 kontak ya." : "Kontak darurat tersimpan ✅", Toast.LENGTH_SHORT).show();
        if (filled > 0) finish();
    }
}
