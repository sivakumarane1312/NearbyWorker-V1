package com.hema.nearbyworker;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.preference.PreferenceManager;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

import java.util.HashMap;

public class MapActivity extends AppCompatActivity {

    private MapView map;
    private Button btnBack, btnViewProfile;
    private DatabaseReference mDatabase;
    private MyLocationNewOverlay mLocationOverlay;
    private static final int REQUEST_PERMISSIONS_REQUEST_CODE = 1;

    // Temporary storage for the clicked worker's data
    private HashMap<String, String> selectedWorkerData = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 1. Load OSM Config
        Context ctx = getApplicationContext();
        Configuration.getInstance().load(ctx, PreferenceManager.getDefaultSharedPreferences(ctx));

        setContentView(R.layout.activity_map);

        map = findViewById(R.id.map);
        btnBack = findViewById(R.id.btnBack);
        btnViewProfile = findViewById(R.id.btnViewProfile);
        mDatabase = FirebaseDatabase.getInstance().getReference().child("Workers");

        // 2. Setup Map
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.setMultiTouchControls(true);
        map.getController().setZoom(15.0);

        // 3. Permissions & Location
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, REQUEST_PERMISSIONS_REQUEST_CODE);
        } else {
            enableMyLocation();
        }

        // 4. Fetch Workers (NOW WITH FILTERING)
        fetchWorkers();

        // Back Button Logic
        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        // 5. "View Profile" Button Logic
        btnViewProfile.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selectedWorkerData != null) {
                    Intent intent = new Intent(MapActivity.this, WorkerDetailsActivity.class);
                    // Pass existing data
                    intent.putExtra("category", selectedWorkerData.get("category"));
                    intent.putExtra("rate", selectedWorkerData.get("rate"));
                    intent.putExtra("experience", selectedWorkerData.get("experience"));
                    intent.putExtra("desc", selectedWorkerData.get("desc"));

                    // Pass Name and Phone
                    intent.putExtra("name", selectedWorkerData.get("name"));
                    intent.putExtra("phone", selectedWorkerData.get("phone"));

                    // --- NEW: Pass Worker ID for Ratings ---
                    intent.putExtra("workerId", selectedWorkerData.get("workerId"));
                    // ---------------------------------------

                    startActivity(intent);
                }
            }
        });
    }

    private void enableMyLocation() {
        mLocationOverlay = new MyLocationNewOverlay(new GpsMyLocationProvider(this), map);
        mLocationOverlay.enableMyLocation();
        mLocationOverlay.enableFollowLocation();
        map.getOverlays().add(mLocationOverlay);
    }

    private void fetchWorkers() {
        // --- 1. GET THE SEARCH TEXT ---
        String searchQuery = getIntent().getStringExtra("SEARCH_QUERY");
        final String filter = (searchQuery != null) ? searchQuery.toLowerCase().trim() : "";

        if (!filter.isEmpty()) {
            Toast.makeText(this, "Searching for: " + filter, Toast.LENGTH_SHORT).show();
        }

        mDatabase.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                for (DataSnapshot data : snapshot.getChildren()) {

                    // Safe Data Retrieval
                    String category = data.child("category").getValue(String.class);
                    Double lat = data.child("latitude").getValue(Double.class);
                    Double lon = data.child("longitude").getValue(Double.class);
                    String rate = data.child("rate").getValue(String.class);
                    String exp = data.child("experience").getValue(String.class);
                    String desc = data.child("description").getValue(String.class);

                    // Get Name and Phone
                    String name = data.child("name").getValue(String.class);
                    String phone = data.child("phone").getValue(String.class);

                    // --- NEW: Get Worker ID (The Key) ---
                    String workerId = data.getKey();
                    // ------------------------------------

                    // --- 2. THE FILTERING LOGIC ---
                    if (!filter.isEmpty()) {
                        if (category == null || !category.toLowerCase().contains(filter)) {
                            continue; // SKIP this worker
                        }
                    }

                    // Add Marker only if location exists
                    if (lat != null && lon != null) {
                        GeoPoint workerLocation = new GeoPoint(lat, lon);

                        Marker marker = new Marker(map);
                        marker.setPosition(workerLocation);
                        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                        marker.setTitle(category + " (₹" + rate + "/hr)");
                        marker.setSnippet("Click for details");

                        // Store Full Worker Info
                        HashMap<String, String> workerInfo = new HashMap<>();
                        workerInfo.put("category", category);
                        workerInfo.put("rate", rate);
                        workerInfo.put("experience", exp);
                        workerInfo.put("desc", desc);
                        workerInfo.put("name", name);
                        workerInfo.put("phone", phone);

                        // Store the ID so we can pass it later
                        workerInfo.put("workerId", workerId);

                        marker.setRelatedObject(workerInfo);

                        // Handle Marker Clicks
                        marker.setOnMarkerClickListener(new Marker.OnMarkerClickListener() {
                            @Override
                            public boolean onMarkerClick(Marker marker, MapView mapView) {
                                marker.showInfoWindow();
                                btnViewProfile.setVisibility(View.VISIBLE);
                                selectedWorkerData = (HashMap<String, String>) marker.getRelatedObject();
                                return true;
                            }
                        });

                        map.getOverlays().add(marker);
                    }
                }
                map.invalidate(); // Refresh map
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Toast.makeText(MapActivity.this, "Failed to load workers", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_PERMISSIONS_REQUEST_CODE && grantResults.length > 0) {
            if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                enableMyLocation();
            }
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        map.onResume();
    }

    @Override
    public void onPause() {
        super.onPause();
        map.onPause();
    }
}