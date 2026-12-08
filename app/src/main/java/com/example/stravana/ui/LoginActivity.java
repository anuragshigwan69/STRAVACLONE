package com.example.stravana.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.stravana.R;
import com.example.stravana.data.UserManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Crazy, high-energy athlete onboarding and login screen.
 * Captures athlete name, age, height, and weight for realistic calorie, pace, and BMI tracking.
 */
public class LoginActivity extends AppCompatActivity {

    private TextInputEditText inputName, inputAge, inputHeight, inputWeight;
    private ChipGroup chipGroupSport;
    private MaterialButton btnEnterStravana;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        UserManager.init(this);

        inputName = findViewById(R.id.inputName);
        inputAge = findViewById(R.id.inputAge);
        inputHeight = findViewById(R.id.inputHeight);
        inputWeight = findViewById(R.id.inputWeight);
        chipGroupSport = findViewById(R.id.chipGroupSport);
        btnEnterStravana = findViewById(R.id.btnEnterStravana);

        // Pre-fill if editing
        if (UserManager.isProfileConfigured()) {
            com.example.stravana.model.User current = UserManager.getCurrentUser();
            inputName.setText(current.getName());
            if (current.getAge() > 0) inputAge.setText(String.valueOf(current.getAge()));
            if (current.getHeightCm() > 0) inputHeight.setText(String.valueOf((int) current.getHeightCm()));
            if (current.getWeightKg() > 0) inputWeight.setText(String.valueOf((int) current.getWeightKg()));
        }

        btnEnterStravana.setOnClickListener(v -> submitProfile());
    }

    private void submitProfile() {
        String name = inputName.getText() != null ? inputName.getText().toString().trim() : "";
        if (name.isEmpty()) {
            inputName.setError("Athlete name is required");
            inputName.requestFocus();
            return;
        }

        int age = 22;
        String ageStr = inputAge.getText() != null ? inputAge.getText().toString().trim() : "";
        if (!ageStr.isEmpty()) {
            try {
                age = Integer.parseInt(ageStr);
            } catch (Exception ignored) {}
        }

        double height = 175.0;
        String heightStr = inputHeight.getText() != null ? inputHeight.getText().toString().trim() : "";
        if (!heightStr.isEmpty()) {
            try {
                height = Double.parseDouble(heightStr);
            } catch (Exception ignored) {}
        }

        double weight = 70.0;
        String weightStr = inputWeight.getText() != null ? inputWeight.getText().toString().trim() : "";
        if (!weightStr.isEmpty()) {
            try {
                weight = Double.parseDouble(weightStr);
            } catch (Exception ignored) {}
        }

        String sport = "RUNNING";
        int checkedChipId = chipGroupSport.getCheckedChipId();
        if (checkedChipId == R.id.chipCycling) {
            sport = "CYCLING";
        } else if (checkedChipId == R.id.chipWalking) {
            sport = "WALKING";
        }

        // Save complete profile locally & to Firebase Firestore
        UserManager.saveUserProfile(name, "Stravana Athlete", age, height, weight, sport);

        Toast.makeText(this, "Welcome to Stravana, " + name + "! ⚡", Toast.LENGTH_SHORT).show();

        // Launch Main Feed
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }
}
