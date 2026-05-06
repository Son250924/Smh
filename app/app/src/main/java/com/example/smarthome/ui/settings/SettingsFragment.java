package com.example.smarthome.ui.settings;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.example.smarthome.FirebaseService;
import com.example.smarthome.LoginActivity;
import com.google.firebase.auth.FirebaseAuth;
import com.example.smarthome.R;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.Locale;

/**
 * Fragment để cài đặt ứng dụng
 * - Điều chỉnh ngưỡng cảnh báo (gas, temperature, light)
 * - Dark Mode toggle
 * - Language selection
 */
public class SettingsFragment extends Fragment {

    // ======================== UI COMPONENTS =======================
    private SeekBar seekBarGas, seekBarTemperature, seekBarLight;
    private TextView tvGasValue, tvTemperatureValue, tvLightValue;
    private Switch switchDarkMode;
    private TextView tvLanguage;
    private View btnLanguageVi, btnLanguageEn;
    private View btnLogout;
    
    // ======================== FIREBASE =======================
    private DatabaseReference settingsRef;
    private FirebaseService firebaseService;
    
    // ======================== SHARED PREFERENCES =======================
    private SharedPreferences sharedPreferences;
    private static final String PREFS_NAME = "app_settings";
    private static final String KEY_DARK_MODE = "dark_mode";
    private static final String KEY_LANGUAGE = "language";
    
    // ======================== DEFAULT THRESHOLDS =======================
    private static final int DEFAULT_GAS_THRESHOLD = 750;
    private static final double DEFAULT_TEMP_THRESHOLD = 31.0;
    private static final int DEFAULT_LIGHT_THRESHOLD = 3000;
    
    // ======================== CURRENT VALUES =======================
    private int currentGasThreshold = DEFAULT_GAS_THRESHOLD;
    private double currentTempThreshold = DEFAULT_TEMP_THRESHOLD;
    private int currentLightThreshold = DEFAULT_LIGHT_THRESHOLD;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_settings, container, false);
        
        // Khởi tạo
        sharedPreferences = requireContext().getSharedPreferences(PREFS_NAME, 
            android.content.Context.MODE_PRIVATE);
        firebaseService = FirebaseService.getInstance();
        settingsRef = FirebaseDatabase.getInstance().getReference("settings");
        
        // Khởi tạo UI
        initViews(root);
        setupListeners();
        
        // Load settings từ Firebase và SharedPreferences
        loadSettings();
        
        return root;
    }

    private void initViews(View root) {
        // Threshold controls
        seekBarGas = root.findViewById(R.id.seekBarGas);
        seekBarTemperature = root.findViewById(R.id.seekBarTemperature);
        seekBarLight = root.findViewById(R.id.seekBarLight);
        
        tvGasValue = root.findViewById(R.id.tvGasValue);
        tvTemperatureValue = root.findViewById(R.id.tvTemperatureValue);
        tvLightValue = root.findViewById(R.id.tvLightValue);
        
        // Dark Mode
        switchDarkMode = root.findViewById(R.id.switchDarkMode);
        
        // Language
        tvLanguage = root.findViewById(R.id.tvLanguage);
        btnLanguageVi = root.findViewById(R.id.btnLanguageVi);
        btnLanguageEn = root.findViewById(R.id.btnLanguageEn);

        // Logout
        btnLogout = root.findViewById(R.id.btnLogout);
    }

    private void setupListeners() {
        // Gas threshold
        seekBarGas.setMax(4095); // 0-4095
        seekBarGas.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    currentGasThreshold = progress;
                    tvGasValue.setText(String.valueOf(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveThreshold("gas", currentGasThreshold);
            }
        });

        // Temperature threshold
        seekBarTemperature.setMax(500); // 0-50.0°C (0-500 = 0.0-50.0)
        seekBarTemperature.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    currentTempThreshold = progress / 10.0;
                    tvTemperatureValue.setText(String.format(Locale.getDefault(), "%.1f°C", currentTempThreshold));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveThreshold("temperature", currentTempThreshold);
            }
        });

        // Light threshold
        seekBarLight.setMax(4095); // 0-4095
        seekBarLight.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) {
                    currentLightThreshold = progress;
                    tvLightValue.setText(String.valueOf(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                saveThreshold("light", currentLightThreshold);
            }
        });

        // Dark Mode
        switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            saveDarkMode(isChecked);
            applyDarkMode(isChecked);
        });

        // Language buttons
        btnLanguageVi.setOnClickListener(v -> changeLanguage("vi"));
        btnLanguageEn.setOnClickListener(v -> changeLanguage("en"));

        // Logout button
        btnLogout.setOnClickListener(v -> showLogoutConfirmDialog());
    }

    private void showLogoutConfirmDialog() {
        new AlertDialog.Builder(requireContext())
                .setTitle(getString(R.string.logout))
                .setMessage(getString(R.string.logout_confirm))
                .setPositiveButton(getString(R.string.logout_yes), (dialog, which) -> {
                    FirebaseAuth.getInstance().signOut();
                    Intent intent = new Intent(requireContext(), LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    requireActivity().finish();
                })
                .setNegativeButton(getString(R.string.logout_no), null)
                .show();
    }

    private void loadSettings() {
        // Load thresholds from Firebase
        settingsRef.child("thresholds").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    // Gas threshold
                    if (snapshot.hasChild("gas")) {
                        Object gasValue = snapshot.child("gas").getValue();
                        if (gasValue != null) {
                            currentGasThreshold = ((Number) gasValue).intValue();
                            seekBarGas.setProgress(currentGasThreshold);
                            tvGasValue.setText(String.valueOf(currentGasThreshold));
                        }
                    }
                    
                    // Temperature threshold
                    if (snapshot.hasChild("temperature")) {
                        Object tempValue = snapshot.child("temperature").getValue();
                        if (tempValue != null) {
                            currentTempThreshold = ((Number) tempValue).doubleValue();
                            seekBarTemperature.setProgress((int)(currentTempThreshold * 10));
                            tvTemperatureValue.setText(String.format(Locale.getDefault(), "%.1f°C", currentTempThreshold));
                        }
                    }
                    
                    // Light threshold
                    if (snapshot.hasChild("light")) {
                        Object lightValue = snapshot.child("light").getValue();
                        if (lightValue != null) {
                            currentLightThreshold = ((Number) lightValue).intValue();
                            seekBarLight.setProgress(currentLightThreshold);
                            tvLightValue.setText(String.valueOf(currentLightThreshold));
                        }
                    }
                } else {
                    // Nếu chưa có settings, tạo mặc định
                    initializeDefaultThresholds();
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                android.util.Log.e("SettingsFragment", "Error loading thresholds: " + error.getMessage());
            }
        });

        // Load Dark Mode from SharedPreferences
        boolean isDarkMode = sharedPreferences.getBoolean(KEY_DARK_MODE, false);
        switchDarkMode.setChecked(isDarkMode);
        applyDarkMode(isDarkMode);

        // Load Language from SharedPreferences
        String language = sharedPreferences.getString(KEY_LANGUAGE, "vi");
        updateLanguageUI(language);
        updateLanguageText(language);
    }

    private void initializeDefaultThresholds() {
        // Tạo ngưỡng mặc định trên Firebase
        settingsRef.child("thresholds").child("gas").setValue(DEFAULT_GAS_THRESHOLD);
        settingsRef.child("thresholds").child("temperature").setValue(DEFAULT_TEMP_THRESHOLD);
        settingsRef.child("thresholds").child("light").setValue(DEFAULT_LIGHT_THRESHOLD);
    }

    private void saveThreshold(String type, Number value) {
        settingsRef.child("thresholds").child(type).setValue(value)
            .addOnSuccessListener(aVoid -> {
                Toast.makeText(requireContext(), 
                    getString(R.string.message_threshold_saved), 
                    Toast.LENGTH_SHORT).show();
            })
            .addOnFailureListener(e -> {
                Toast.makeText(requireContext(), 
                    getString(R.string.message_threshold_save_failed), 
                    Toast.LENGTH_SHORT).show();
            });
    }

    private void saveDarkMode(boolean isDarkMode) {
        sharedPreferences.edit()
            .putBoolean(KEY_DARK_MODE, isDarkMode)
            .apply();
    }

    private void applyDarkMode(boolean isDarkMode) {
        if (isDarkMode) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        }
    }

    private void changeLanguage(String language) {
        // Lưu language preference
        sharedPreferences.edit()
            .putString(KEY_LANGUAGE, language)
            .apply();

        // Áp dụng language
        Locale locale = new Locale(language);
        Locale.setDefault(locale);
        android.content.res.Configuration config = new android.content.res.Configuration();
        config.setLocale(locale);
        requireContext().getResources().updateConfiguration(config,
            requireContext().getResources().getDisplayMetrics());

        // Cập nhật UI
        updateLanguageUI(language);
        updateLanguageText(language);

        // Restart activity để áp dụng language cho toàn bộ app
        requireActivity().recreate();
    }

    private void updateLanguageUI(String language) {
        if ("vi".equals(language)) {
            btnLanguageVi.setAlpha(1.0f);
            btnLanguageEn.setAlpha(0.5f);
        } else {
            btnLanguageVi.setAlpha(0.5f);
            btnLanguageEn.setAlpha(1.0f);
        }
    }

    private void updateLanguageText(String language) {
        if ("vi".equals(language)) {
            tvLanguage.setText(getString(R.string.settings_language_current) + ": Tiếng Việt");
        } else {
            tvLanguage.setText(getString(R.string.settings_language_current) + ": English");
        }
    }
}

