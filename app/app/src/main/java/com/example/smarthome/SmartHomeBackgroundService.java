package com.example.smarthome;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import androidx.core.app.NotificationCompat;

public class SmartHomeBackgroundService extends Service {
    private static final String TAG = "SmartHomeService";
    private static final String CHANNEL_ID = "smart_home_background";
    private static final String CHANNEL_NAME = "Smart Home Background";
    private static final int NOTIFICATION_ID = 1001;
    
    private FirebaseService firebaseService;
    private NotificationHelper notificationHelper;
    
    @Override
    public void onCreate() {
        super.onCreate();
        Log.d(TAG, "SmartHomeBackgroundService created");
        
        try {
            // Khởi tạo FirebaseService và NotificationHelper
            firebaseService = FirebaseService.getInstance();
            firebaseService.setContext(this);
            notificationHelper = new NotificationHelper(this);
            
            // Tạo notification channel
            createNotificationChannel();
        } catch (Exception e) {
            Log.e(TAG, "Lỗi khởi tạo service: " + e.getMessage());
        }
    }
    
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "SmartHomeBackgroundService started");
        
        try {
            // Tạo foreground notification
            Notification notification = createForegroundNotification();
            startForeground(NOTIFICATION_ID, notification);
            
            // Bắt đầu lắng nghe Firebase alerts
            startListeningToAlerts();
        } catch (Exception e) {
            Log.e(TAG, "Lỗi khởi động service: " + e.getMessage());
        }
        
        // Service sẽ tự động restart nếu bị kill
        return START_STICKY;
    }
    
    @Override
    public void onDestroy() {
        super.onDestroy();
        Log.d(TAG, "SmartHomeBackgroundService destroyed");
    }
    
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
    
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Smart Home Background Service");
            channel.setShowBadge(false);
            
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }
    
    private Notification createForegroundNotification() {
        Intent notificationIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        return new NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🏠 Nhà của Xơn")
            .setContentText("Đang lắng nghe cảnh báo...")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build();
    }
    
    private void startListeningToAlerts() {
        if (firebaseService != null && notificationHelper != null) {
            firebaseService.listenToAlerts(new FirebaseService.AlertListener() {
                @Override
                public void onAlertReceived(FirebaseService.Alert alert) {
                    Log.d(TAG, "Background alert received: " + alert.type + " - " + alert.message);
                    
                    try {
                        // Hiển thị notification trên notification bar
                        String title = getAlertTitle(alert.type);
                        notificationHelper.showAlert(title, alert.message, alert.type);
                    } catch (Exception e) {
                        Log.e(TAG, "Lỗi hiển thị notification: " + e.getMessage());
                    }
                }
            });
        } else {
            Log.e(TAG, "FirebaseService hoặc NotificationHelper chưa được khởi tạo");
        }
    }
    
    private String getAlertTitle(String alertType) {
        switch (alertType) {
            case "gas_alarm": return "⚠️ Cảnh báo khí gas";
            case "high_temp": return "🌡️ Nhiệt độ cao";
            case "rain_detected": return "🌧️ Phát hiện mưa";
            case "rfid_access": return "🔓 RFID truy cập";
            case "rfid_denied": return "🔒 RFID từ chối";
            default: return "📢 Thông báo hệ thống";
        }
    }
}
