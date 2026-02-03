package com.hema.nearbyworker;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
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

import java.util.Calendar;
import java.util.HashMap;

public class WorkerDetailsActivity extends AppCompatActivity {

    private TextView tvCategory, tvRate, tvDesc, tvName, tvRatingCount;
    private RatingBar ratingBarDisplay;
    private Button btnCall, btnSelectDate, btnBook, btnRateWorker;

    private String phoneNumber, workerName, selectedDate, workerId;
    private DatabaseReference mWorkerDb;
    private FirebaseAuth mAuth;

    private float currentAverage = 0;
    private int currentCount = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_worker_details);

        mAuth = FirebaseAuth.getInstance();

        tvCategory = findViewById(R.id.tvCategory);
        tvRate = findViewById(R.id.tvRate);
        tvDesc = findViewById(R.id.tvDesc);
        tvName = findViewById(R.id.tvName);
        tvRatingCount = findViewById(R.id.tvRatingCount);
        ratingBarDisplay = findViewById(R.id.ratingBarDisplay);

        btnCall = findViewById(R.id.btnCall);
        btnSelectDate = findViewById(R.id.btnSelectDate);
        btnBook = findViewById(R.id.btnBook);
        btnRateWorker = findViewById(R.id.btnRateWorker);

        String category = getIntent().getStringExtra("category");
        String rate = getIntent().getStringExtra("rate");
        String desc = getIntent().getStringExtra("desc");
        workerName = getIntent().getStringExtra("name");
        phoneNumber = getIntent().getStringExtra("phone");
        workerId = getIntent().getStringExtra("workerId");

        tvCategory.setText(category);
        tvRate.setText("₹" + rate + "/hr");
        tvDesc.setText(desc);
        if(workerName != null) tvName.setText(workerName);

        if (workerId != null) {
            mWorkerDb = FirebaseDatabase.getInstance().getReference().child("Workers").child(workerId);
            loadRating();
        } else {
            btnRateWorker.setVisibility(View.GONE);
        }

        final Calendar c = Calendar.getInstance();
        int year = c.get(Calendar.YEAR);
        int month = c.get(Calendar.MONTH);
        int day = c.get(Calendar.DAY_OF_MONTH);
        selectedDate = day + "/" + (month + 1) + "/" + year;
        btnSelectDate.setText("Date: " + selectedDate);

        // --- BUTTON LISTENERS ---

        btnCall.setOnClickListener(v -> {
            if (phoneNumber != null && !phoneNumber.isEmpty()) {
                Intent intent = new Intent(Intent.ACTION_DIAL);
                intent.setData(Uri.parse("tel:" + phoneNumber));
                startActivity(intent);
            } else {
                Toast.makeText(this, "No phone number available", Toast.LENGTH_SHORT).show();
            }
        });

        btnSelectDate.setOnClickListener(v -> {
            DatePickerDialog datePickerDialog = new DatePickerDialog(this,
                    (view, year1, monthOfYear, dayOfMonth) -> {
                        selectedDate = dayOfMonth + "/" + (monthOfYear + 1) + "/" + year1;
                        btnSelectDate.setText("Date: " + selectedDate);
                    }, year, month, day);
            datePickerDialog.show();
        });

        btnBook.setOnClickListener(v -> {
            if (phoneNumber == null || phoneNumber.isEmpty()) return;
            String message = "Hello " + workerName + ", I would like to book your service for " + selectedDate + ".";
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(Uri.parse("sms:" + phoneNumber));
            intent.putExtra("sms_body", message);
            startActivity(intent);
            // Notification logic removed
        });

        btnRateWorker.setOnClickListener(v -> showRatingDialog());
    }

    private void loadRating() {
        mWorkerDb.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    if (snapshot.hasChild("averageRating")) {
                        currentAverage = snapshot.child("averageRating").getValue(Float.class);
                    }
                    if (snapshot.hasChild("ratingCount")) {
                        currentCount = snapshot.child("ratingCount").getValue(Integer.class);
                    }
                    ratingBarDisplay.setRating(currentAverage);
                    tvRatingCount.setText("(" + currentCount + " Reviews)");
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void showRatingDialog() {
        if (mAuth.getCurrentUser() == null) {
            Toast.makeText(this, "Please login to rate", Toast.LENGTH_SHORT).show();
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Rate " + workerName);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 20, 50, 20);

        final RatingBar ratingBar = new RatingBar(this);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1.0f);
        ratingBar.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        layout.addView(ratingBar);

        final EditText input = new EditText(this);
        input.setHint("Write a review (optional)");
        layout.addView(input);

        builder.setView(layout);

        builder.setPositiveButton("Submit", (dialog, which) -> {
            float userRating = ratingBar.getRating();
            String comment = input.getText().toString();
            if (userRating > 0) {
                saveRating(userRating, comment);
            } else {
                Toast.makeText(this, "Please select stars", Toast.LENGTH_SHORT).show();
            }
        });

        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    private void saveRating(float newRating, String comment) {
        float totalScore = (currentAverage * currentCount) + newRating;
        int newCount = currentCount + 1;
        float newAverage = totalScore / newCount;

        HashMap<String, Object> updateMap = new HashMap<>();
        updateMap.put("averageRating", newAverage);
        updateMap.put("ratingCount", newCount);
        mWorkerDb.updateChildren(updateMap);

        DatabaseReference reviewRef = FirebaseDatabase.getInstance().getReference().child("Reviews").child(workerId).push();
        HashMap<String, Object> reviewMap = new HashMap<>();
        reviewMap.put("userId", mAuth.getCurrentUser().getUid());
        reviewMap.put("rating", newRating);
        reviewMap.put("comment", comment);
        reviewRef.setValue(reviewMap);

        Toast.makeText(this, "Thank you for your review!", Toast.LENGTH_SHORT).show();
        ratingBarDisplay.setRating(newAverage);
        tvRatingCount.setText("(" + newCount + " Reviews)");
        currentAverage = newAverage;
        currentCount = newCount;
    }
}