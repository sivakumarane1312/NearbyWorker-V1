package com.hema.nearbyworker;

import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class WorkerRegisterActivity extends AppCompatActivity {

    private EditText etRate, etExperience, etDescription, etAddress;
    private CheckBox cbPlumber, cbElectrician, cbCarpenter, cbPainter, cbMechanic, cbCleaner, cbACRepair;
    private Button btnRegister;
    private TextView tvStatus;

    private DatabaseReference mDatabase, mUserDb;
    private FirebaseAuth mAuth;

    private String fetchedName = "";
    private String fetchedPhone = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_worker_register);

        mAuth = FirebaseAuth.getInstance();
        if (mAuth.getCurrentUser() == null) { finish(); return; }

        String userId = mAuth.getCurrentUser().getUid();
        mDatabase = FirebaseDatabase.getInstance().getReference().child("Workers");
        mUserDb = FirebaseDatabase.getInstance().getReference().child("Users").child(userId);

        etRate = findViewById(R.id.etRate);
        etExperience = findViewById(R.id.etExperience);
        etDescription = findViewById(R.id.etDescription);
        etAddress = findViewById(R.id.etAddress);
        btnRegister = findViewById(R.id.btnRegister);

        // Use the subtitle textview to show status
        // (Assuming you have a textview for status or just reuse one of the labels if needed)

        cbPlumber = findViewById(R.id.cbPlumber);
        cbElectrician = findViewById(R.id.cbElectrician);
        cbCarpenter = findViewById(R.id.cbCarpenter);
        cbPainter = findViewById(R.id.cbPainter);
        cbMechanic = findViewById(R.id.cbMechanic);
        cbCleaner = findViewById(R.id.cbCleaner);
        cbACRepair = findViewById(R.id.cbACRepair);

        fetchUserDetails();

        btnRegister.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                registerWorker();
            }
        });
    }

    private void fetchUserDetails() {
        mUserDb.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    fetchedName = snapshot.child("name").getValue(String.class);
                    fetchedPhone = snapshot.child("phone").getValue(String.class);
                } else {
                    Toast.makeText(WorkerRegisterActivity.this, "Update User Profile first!", Toast.LENGTH_SHORT).show();
                    finish();
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void registerWorker() {
        if (TextUtils.isEmpty(fetchedName)) {
            Toast.makeText(this, "Waiting for profile data...", Toast.LENGTH_SHORT).show();
            return;
        }

        String rate = etRate.getText().toString().trim();
        String experience = etExperience.getText().toString().trim();
        String description = etDescription.getText().toString().trim();
        String addressText = etAddress.getText().toString().trim();

        if (TextUtils.isEmpty(rate)) { etRate.setError("Required"); return; }
        if (TextUtils.isEmpty(addressText)) { etAddress.setError("Required"); return; }

        // --- 1. Gather Selected Skills ---
        List<String> selectedSkills = new ArrayList<>();
        if (cbPlumber.isChecked()) selectedSkills.add("Plumber");
        if (cbElectrician.isChecked()) selectedSkills.add("Electrician");
        if (cbCarpenter.isChecked()) selectedSkills.add("Carpenter");
        if (cbPainter.isChecked()) selectedSkills.add("Painter");
        if (cbMechanic.isChecked()) selectedSkills.add("Mechanic");
        if (cbCleaner.isChecked()) selectedSkills.add("Cleaner");
        if (cbACRepair.isChecked()) selectedSkills.add("AC Repair");

        if (selectedSkills.isEmpty()) {
            Toast.makeText(this, "Select at least one skill", Toast.LENGTH_SHORT).show();
            return;
        }

        // --- 2. Geocoding ---
        double latitude = 0.0;
        double longitude = 0.0;
        try {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());
            List<Address> addressList = geocoder.getFromLocationName(addressText, 1);
            if (addressList != null && !addressList.isEmpty()) {
                latitude = addressList.get(0).getLatitude();
                longitude = addressList.get(0).getLongitude();
            } else {
                Toast.makeText(this, "Invalid Address", Toast.LENGTH_SHORT).show();
                return;
            }
        } catch (IOException e) { e.printStackTrace(); }

        String userId = mAuth.getCurrentUser().getUid();

        // --- 3. SAVE SEPARATE ENTRY FOR EACH SKILL ---
        for (String skill : selectedSkills) {
            // Create a Unique Key: "UserID_SkillName"
            // Example: "sivak123_Plumber" and "sivak123_Carpenter"
            String uniqueWorkerKey = userId + "_" + skill;

            HashMap<String, Object> map = new HashMap<>();
            map.put("userId", userId); // Crucial for finding all your profiles later
            map.put("name", fetchedName);
            map.put("phone", fetchedPhone);

            map.put("category", skill); // Just ONE skill per entry
            map.put("rate", rate);
            map.put("experience", experience);
            map.put("description", description + " (" + skill + ")"); // Default desc
            map.put("address", addressText);
            map.put("latitude", latitude);
            map.put("longitude", longitude);

            map.put("averageRating", 0.0);
            map.put("ratingCount", 0);

            mDatabase.child(uniqueWorkerKey).setValue(map);
        }

        Toast.makeText(this, "Services Registered Separately!", Toast.LENGTH_LONG).show();
        finish();
    }
}