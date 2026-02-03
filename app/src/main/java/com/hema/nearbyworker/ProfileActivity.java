package com.hema.nearbyworker;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.location.Address;
import android.location.Geocoder;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class ProfileActivity extends AppCompatActivity {

    private TextView tvTitle, tvRoleStatus;
    private EditText etName, etPhone, etRate, etDesc, etAddress;
    private Spinner spinnerMyServices;
    private Button btnUpdate, btnDeleteService;
    private LinearLayout layoutWorkerDetails;

    private FirebaseAuth mAuth;
    private DatabaseReference mUserDb, mWorkersDb;
    private String userId;

    private List<String> serviceNames = new ArrayList<>();
    private List<String> serviceKeys = new ArrayList<>();
    private HashMap<String, DataSnapshot> serviceDataMap = new HashMap<>();

    private String currentSelectedKey = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        mAuth = FirebaseAuth.getInstance();
        if (mAuth.getCurrentUser() == null) { finish(); return; }

        userId = mAuth.getCurrentUser().getUid();
        mUserDb = FirebaseDatabase.getInstance().getReference().child("Users").child(userId);
        mWorkersDb = FirebaseDatabase.getInstance().getReference().child("Workers");

        // Initialize Views
        tvTitle = findViewById(R.id.tvTitle);
        tvRoleStatus = findViewById(R.id.tvRoleStatus);
        etName = findViewById(R.id.etName);
        etPhone = findViewById(R.id.etPhone);
        etRate = findViewById(R.id.etRate);
        etDesc = findViewById(R.id.etDesc);
        etAddress = findViewById(R.id.etAddress);
        spinnerMyServices = findViewById(R.id.spinnerMyServices);
        btnUpdate = findViewById(R.id.btnUpdate);
        btnDeleteService = findViewById(R.id.btnDeleteService);
        layoutWorkerDetails = findViewById(R.id.layoutWorkerDetails);

        loadUserProfile();
        loadWorkerServices();

        spinnerMyServices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if(serviceKeys.size() > position) {
                    currentSelectedKey = serviceKeys.get(position);
                    loadServiceDetails(currentSelectedKey);
                    btnDeleteService.setVisibility(View.VISIBLE);
                }
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                btnDeleteService.setVisibility(View.GONE);
            }
        });

        btnUpdate.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                updateProfile();
            }
        });

        btnDeleteService.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDeleteService();
            }
        });
    }

    private void confirmDeleteService() {
        if (currentSelectedKey == null) return;
        new AlertDialog.Builder(this)
                .setTitle("Delete Service")
                .setMessage("Are you sure? Users will no longer see this service.")
                .setPositiveButton("Yes, Delete", (dialog, which) -> deleteService())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteService() {
        mWorkersDb.child(currentSelectedKey).removeValue().addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                Toast.makeText(ProfileActivity.this, "Service Deleted", Toast.LENGTH_SHORT).show();
                loadWorkerServices();
                etRate.setText(""); etDesc.setText(""); etAddress.setText("");
            }
        });
    }

    private void loadUserProfile() {
        mUserDb.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if(snapshot.exists()){
                    String name = snapshot.child("name").getValue(String.class);
                    String phone = snapshot.child("phone").getValue(String.class);
                    if(name != null) etName.setText(name);
                    if(phone != null) etPhone.setText(phone);
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void loadWorkerServices() {
        Query query = mWorkersDb.orderByChild("userId").equalTo(userId);
        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                serviceNames.clear();
                serviceKeys.clear();
                serviceDataMap.clear();

                if (snapshot.exists()) {
                    tvTitle.setText("Worker Profile");
                    tvRoleStatus.setText("Status: Verified Worker ✅");
                    layoutWorkerDetails.setVisibility(View.VISIBLE);

                    for (DataSnapshot service : snapshot.getChildren()) {
                        String key = service.getKey();
                        String category = service.child("category").getValue(String.class);
                        if(category != null) {
                            serviceNames.add(category);
                            serviceKeys.add(key);
                            serviceDataMap.put(key, service);
                        }
                    }
                    ArrayAdapter<String> adapter = new ArrayAdapter<>(ProfileActivity.this, android.R.layout.simple_spinner_item, serviceNames);
                    adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    spinnerMyServices.setAdapter(adapter);
                } else {
                    tvTitle.setText("User Profile");
                    tvRoleStatus.setText("Status: Customer");
                    layoutWorkerDetails.setVisibility(View.GONE);
                    btnDeleteService.setVisibility(View.GONE);
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void loadServiceDetails(String key) {
        DataSnapshot service = serviceDataMap.get(key);
        if(service != null) {
            String rate = service.child("rate").getValue(String.class);
            String desc = service.child("description").getValue(String.class);
            String address = service.child("address").getValue(String.class);
            if(rate != null) etRate.setText(rate);
            if(desc != null) etDesc.setText(desc);
            if(address != null) etAddress.setText(address);
        }
    }

    private void updateProfile() {
        String name = etName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();

        if(TextUtils.isEmpty(name) || TextUtils.isEmpty(phone)) {
            Toast.makeText(this, "Name and Phone are required", Toast.LENGTH_SHORT).show();
            return;
        }

        // 1. Update USER Profile
        HashMap<String, Object> userMap = new HashMap<>();
        userMap.put("name", name);
        userMap.put("phone", phone);
        mUserDb.updateChildren(userMap);

        // 2. CRITICAL: Force update Phone & Name across ALL worker services
        syncContactInfoAcrossAllServices(name, phone);

        // 3. Update SPECIFIC Service Details (Rate, Desc, Address)
        if (layoutWorkerDetails.getVisibility() == View.VISIBLE && currentSelectedKey != null) {
            String rate = etRate.getText().toString().trim();
            String desc = etDesc.getText().toString().trim();
            String addressText = etAddress.getText().toString().trim();

            if (TextUtils.isEmpty(addressText)) {
                Toast.makeText(this, "Address required", Toast.LENGTH_SHORT).show();
                return;
            }

            double latitude = 0.0;
            double longitude = 0.0;
            try {
                Geocoder geocoder = new Geocoder(this, Locale.getDefault());
                List<Address> addressList = geocoder.getFromLocationName(addressText, 1);
                if (addressList != null && !addressList.isEmpty()) {
                    latitude = addressList.get(0).getLatitude();
                    longitude = addressList.get(0).getLongitude();
                }
            } catch (IOException e) { e.printStackTrace(); }

            HashMap<String, Object> workerMap = new HashMap<>();
            workerMap.put("rate", rate);
            workerMap.put("description", desc);
            workerMap.put("address", addressText);

            if (latitude != 0.0) {
                workerMap.put("latitude", latitude);
                workerMap.put("longitude", longitude);
            }

            mWorkersDb.child(currentSelectedKey).updateChildren(workerMap);
            Toast.makeText(this, "Service Updated Successfully!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Profile Updated!", Toast.LENGTH_SHORT).show();
        }
    }

    // --- NEW HELPER METHOD ---
    private void syncContactInfoAcrossAllServices(String newName, String newPhone) {
        // Find ALL services belonging to this user
        Query query = mWorkersDb.orderByChild("userId").equalTo(userId);

        query.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    for (DataSnapshot service : snapshot.getChildren()) {
                        // For every service found (Plumber, Carpenter, etc.), update the contact info
                        service.getRef().child("name").setValue(newName);
                        service.getRef().child("phone").setValue(newPhone);
                    }
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }
}