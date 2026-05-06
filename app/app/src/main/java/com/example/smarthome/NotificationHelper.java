package com.example.smarthome;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

public class NotificationHelper {
    private static final String CHANNEL_ID = "smart_home_alerts";
    private static final String CHANNEL_NAME = "Smart Home Alerts";
    private static final String CHANNEL_DESCRIPTION = "Notifications from Smart Home System";
    
    private Context context;
    private NotificationManagerCompat notificationManager;
    
    public NotificationHelper(Context context) {
        this.context = context;
        this.notificationManager = NotificationManagerCompat.from(context);
        createNotificationChannel();
    }
    
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription(CHANNEL_DESCRIPTION);
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 1000, 500, 1000});
            
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(channel);
        }
    }
    
    public void showAlert(String title, String message, String alertType) {
        // Kiểm tra quyền notification trước khi hiển thị
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) 
                != PackageManager.PERMISSION_GRANTED) {
                // Không có quyền, không hiển thị notification
                return;
            }
        }
        
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        
        int icon = getIconForAlertType(alertType);
        int color = getColorForAlertType(alertType);
        
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .setColor(color)
            .setVibrate(new long[]{0, 1000, 500, 1000})
            .setLights(color, 1000, 1000);
        
        try {
            notificationManager.notify(getNotificationId(alertType), builder.build());
        } catch (SecurityException e) {
            // Xử lý trường hợp không có quyền
            android.util.Log.e("NotificationHelper", "Không có quyền hiển thị notification: " + e.getMessage());
        }
    }
    
    private int getIconForAlertType(String alertType) {
        // Sử dụng icon cơ bản có sẵn trong tất cả phiên bản Android
        switch (alertType) {
            case "gas_alarm": return android.R.drawable.ic_dialog_alert;
            case "high_temp": return android.R.drawable.ic_dialog_alert;
            case "rain_detected": return android.R.drawable.ic_dialog_info;
            case "rfid_access": return android.R.drawable.ic_dialog_info;
            case "rfid_denied": return android.R.drawable.ic_dialog_alert;
            default: return android.R.drawable.ic_dialog_info;
        }
    }
    
    private int getColorForAlertType(String alertType) {
        switch (alertType) {
            case "gas_alarm": return 0xFFF44336; // Red
            case "high_temp": return 0xFFFF9800; // Orange
            case "rain_detected": return 0xFF2196F3; // Blue
            case "rfid_access": return 0xFF4CAF50; // Green
            case "rfid_denied": return 0xFF9C27B0; // Purple
            default: return 0xFF2196F3; // Blue
        }
    }
    
    private int getNotificationId(String alertType) {
        return alertType.hashCode();
    }
}
