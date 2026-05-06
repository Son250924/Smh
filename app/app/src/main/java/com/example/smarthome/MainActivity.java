package com.example.smarthome;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.FirebaseDatabase;

public class MainActivity extends AppCompatActivity {
    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 1001;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Kiểm tra đăng nhập - nếu chưa đăng nhập thì chuyển về LoginActivity
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);

        try {
            // Xin quyền notification cho Android 13+ (API 33+)
            try {
                requestNotificationPermission();
            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Lỗi xin quyền notification: " + e.getMessage());
            }
            
            // Khởi tạo FirebaseService với context để hiển thị notification
            try {
                FirebaseService firebaseService = FirebaseService.getInstance();
                firebaseService.setContext(this);
            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Lỗi khởi tạo FirebaseService: " + e.getMessage());
            }
            
            // Khởi động background service để lắng nghe thông báo khi app tắt
            try {
                startBackgroundService();
            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Lỗi khởi động Background Service: " + e.getMessage());
            }
            
            // Load language và dark mode từ SharedPreferences
            loadAppSettings();
            
            // Setup Navigation
            try {
                NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
                AppBarConfiguration appBarConfiguration = new AppBarConfiguration.Builder(
                        R.id.navigation_home, R.id.navigation_dashboard, R.id.navigation_notifications,
                        R.id.navigation_settings)
                        .build();
                // NavigationUI.setupActionBarWithNavController(this, navController, appBarConfiguration);
                NavigationUI.setupWithNavController((BottomNavigationView) findViewById(R.id.nav_view), navController);
            } catch (Exception e) {
                android.util.Log.e("MainActivity", "Lỗi setup Navigation: " + e.getMessage());
            }
        } catch (Exception e) {
            e.printStackTrace();
            // Fallback: hiển thị thông báo lỗi
            android.widget.Toast.makeText(this, "Lỗi khởi tạo ứng dụng: " + e.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }
    
    /**
     * Xin quyền hiển thị notification cho Android 13+ (API 33+)
     */
    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, 
                    new String[]{Manifest.permission.POST_NOTIFICATIONS}, 
                    NOTIFICATION_PERMISSION_REQUEST_CODE);
            }
        }
    }
    
    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                android.util.Log.d("MainActivity", "Quyền notification đã được cấp");
            } else {
                android.util.Log.w("MainActivity", "Quyền notification bị từ chối");
            }
        }
    }
    
    /**
     * Khởi động background service để lắng nghe thông báo
     */
    private void startBackgroundService() {
        Intent serviceIntent = new Intent(this, SmartHomeBackgroundService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
        android.util.Log.d("MainActivity", "Background service started");
    }
    
    /**
     * Load cài đặt app (language và dark mode) từ SharedPreferences
     */
    private void loadAppSettings() {
        android.content.SharedPreferences prefs = getSharedPreferences("app_settings", MODE_PRIVATE);
        
        // Load Dark Mode
        boolean isDarkMode = prefs.getBoolean("dark_mode", false);
        if (isDarkMode) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
        } else {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        }
        
        // Load Language
        String language = prefs.getString("language", "vi");
        java.util.Locale locale = new java.util.Locale(language);
        java.util.Locale.setDefault(locale);
        android.content.res.Configuration config = new android.content.res.Configuration();
        config.setLocale(locale);
        getResources().updateConfiguration(config, getResources().getDisplayMetrics());
    }
}
