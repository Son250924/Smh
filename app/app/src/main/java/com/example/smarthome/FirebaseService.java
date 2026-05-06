package com.example.smarthome;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.HashMap;
import java.util.Map;

/**
 * Service quản lý kết nối và tương tác với Firebase Realtime Database
 * - Lắng nghe dữ liệu cảm biến từ ESP32
 * - Gửi lệnh điều khiển đến ESP32
 * - Quản lý cảnh báo và thông báo
 */
public class FirebaseService {
    private static final String TAG = "FirebaseService";
    private static FirebaseService instance;
    
    // ======================== FIREBASE REFERENCES =======================
    private DatabaseReference databaseReference;  // Root reference
    private DatabaseReference dataRef;            // Dữ liệu cảm biến
    private DatabaseReference controlRef;         // Lệnh điều khiển
    private DatabaseReference alertsRef;          // Cảnh báo
    private DatabaseReference settingsRef;        // Cài đặt
    
    // ======================== NOTIFICATION =======================
    private Context context;
    private NotificationHelper notificationHelper;

    /**
     * Constructor - Khởi tạo Firebase references
     */
    private FirebaseService() {
        databaseReference = FirebaseDatabase.getInstance().getReference();
        dataRef = databaseReference.child("data");
        controlRef = databaseReference.child("control");
        alertsRef = databaseReference.child("alerts");
        settingsRef = databaseReference.child("settings");
    }

    /**
     * Lấy instance singleton của FirebaseService
     */
    public static synchronized FirebaseService getInstance() {
        if (instance == null) {
            instance = new FirebaseService();
        }
        return instance;
    }
    
    /**
     * Thiết lập context để hiển thị notification
     */
    public void setContext(Context context) {
        this.context = context;
        this.notificationHelper = new NotificationHelper(context);
    }

    // ======================== INTERFACES =======================
    
    /**
     * Interface để lắng nghe thay đổi dữ liệu cảm biến
     */
    public interface SensorDataListener {
        void onSensorDataChanged(SensorData sensorData);
    }

    /**
     * Interface để lắng nghe thay đổi trạng thái điều khiển
     */
    public interface ControlStateListener {
        void onControlStateChanged(ControlState controlState);
    }

    /**
     * Interface để lắng nghe cảnh báo
     */
    public interface AlertListener {
        void onAlertReceived(Alert alert);
    }

    /**
     * Interface để lắng nghe thay đổi ngưỡng cảnh báo
     */
    public interface ThresholdListener {
        void onThresholdChanged(Thresholds thresholds);
    }

    // ======================== SENSOR DATA METHODS =======================
    
    /**
     * Lắng nghe dữ liệu cảm biến từ ESP32
     */
    public void listenToSensorData(SensorDataListener listener) {
        dataRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    SensorData sensorData = snapshot.getValue(SensorData.class);
                    if (sensorData != null) {
                        listener.onSensorDataChanged(sensorData);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing sensor data", e);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to read sensor data", error.toException());
            }
        });
    }

    // ======================== CONTROL METHODS =======================
    
    /**
     * Lắng nghe trạng thái điều khiển từ ESP32
     */
    public void listenToControlState(ControlStateListener listener) {
        controlRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    ControlState controlState = snapshot.getValue(ControlState.class);
                    if (controlState != null) {
                        listener.onControlStateChanged(controlState);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing control state", e);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to read control state", error.toException());
            }
        });
    }

    // ======================== ALERT METHODS =======================
    
    /**
     * Lắng nghe cảnh báo mới từ ESP32
     */
    public void listenToAlerts(AlertListener listener) {
        
        alertsRef.addChildEventListener(new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                try {
                    Log.d(TAG, "onChildAdded: New alert added - " + snapshot.getKey());
                    Alert alert = snapshot.getValue(Alert.class);
                    if (alert != null) {
                        // Thêm key để có thể xóa sau này
                        alert.key = snapshot.getKey();
                        Log.d(TAG, "onChildAdded: Alert parsed successfully - Type: " + alert.type + ", Message: " + alert.message);
                        
                        // Hiển thị notification trên notification bar
                        if (notificationHelper != null) {
                            String title = getAlertTitle(alert.type);
                            notificationHelper.showAlert(title, alert.message, alert.type);
                        }
                        
                        listener.onAlertReceived(alert);
                    } else {
                        Log.w(TAG, "onChildAdded: Alert is null for key: " + snapshot.getKey());
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing new alert for key: " + snapshot.getKey(), e);
                }
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                // Không cần xử lý
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {
                // Không cần xử lý
            }

            @Override
            public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {
                // Không cần xử lý
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to read new alerts", error.toException());
            }
        });
    }

    /**
     * Load tất cả cảnh báo hiện có từ Firebase
     */
    public void loadAllAlerts(AlertListener listener) {
        
        alertsRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                
                if (!snapshot.exists()) {
                    return;
                }
                
                for (DataSnapshot alertSnapshot : snapshot.getChildren()) {
                    try {
                        Alert alert = alertSnapshot.getValue(Alert.class);
                        if (alert != null) {
                            // Thêm key để có thể xóa sau này
                            alert.key = alertSnapshot.getKey();
                            listener.onAlertReceived(alert);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error loading alert for key: " + alertSnapshot.getKey(), e);
                    }
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to load alerts", error.toException());
            }
        });
    }

    /**
     * Xóa một cảnh báo cụ thể từ Firebase
     */
    public void deleteAlert(String alertKey) {
        alertsRef.child(alertKey).removeValue();
    }

    /**
     * Xóa tất cả cảnh báo từ Firebase
     */
    public void deleteAllAlerts() {
        alertsRef.removeValue();
    }

    // ======================== CONTROL COMMANDS =======================
    
    /**
     * Điều khiển quạt
     */
    public void controlFan(boolean isOn) {
        controlRef.child("fan").setValue(isOn);
    }

    /**
     * Điều khiển servo (cửa sổ)
     */
    public void controlServo(boolean isOpen) {
        controlRef.child("servo").setValue(isOpen);
    }

    /**
     * Điều khiển cửa
     */
    public void controlDoor(boolean isOpen) {
        controlRef.child("door").setValue(isOpen);
    }

    /**
     * Điều khiển cửa mưa
     */
    public void controlRainDoor(int state) {
        controlRef.child("rain").setValue(state);
    }

    /**
     * Điều khiển quạt trần
     */
    public void controlCeilingFan(boolean isOn) {
        controlRef.child("ceilingFan").setValue(isOn);
    }

    /**
     * Điều khiển đèn
     */
    public void controlLight(boolean isOn) {
        controlRef.child("light").setValue(isOn);
    }

    /**
     * Bật/tắt bảo mật cửa cổng
     * @param isSecurity true = BẬT bảo mật, false = TẮT bảo mật
     */
    public void setAutoMode(boolean isSecurity) {
        controlRef.child("autoMode").setValue(isSecurity ? 1 : 0);
    }
    
    /**
     * Lấy tiêu đề cho loại cảnh báo
     */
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

    // ======================== THRESHOLD METHODS =======================
    
    /**
     * Lắng nghe thay đổi ngưỡng cảnh báo từ Firebase
     */
    public void listenToThresholds(ThresholdListener listener) {
        settingsRef.child("thresholds").addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    Thresholds thresholds = snapshot.getValue(Thresholds.class);
                    if (thresholds != null) {
                        listener.onThresholdChanged(thresholds);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing thresholds", e);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to read thresholds", error.toException());
            }
        });
    }

    /**
     * Lấy ngưỡng hiện tại (một lần)
     */
    public void getThresholds(ThresholdListener listener) {
        settingsRef.child("thresholds").addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                try {
                    Thresholds thresholds = snapshot.getValue(Thresholds.class);
                    if (thresholds != null) {
                        listener.onThresholdChanged(thresholds);
                    } else {
                        // Nếu chưa có, trả về giá trị mặc định
                        Thresholds defaultThresholds = new Thresholds();
                        defaultThresholds.gas = 750;
                        defaultThresholds.temperature = 31.0;
                        defaultThresholds.light = 3000;
                        listener.onThresholdChanged(defaultThresholds);
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Error parsing thresholds", e);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                Log.e(TAG, "Failed to read thresholds", error.toException());
            }
        });
    }

    // ======================== DATA CLASSES =======================
    
    /**
     * Class để lưu trữ dữ liệu cảm biến từ ESP32
     */
    public static class SensorData {
        public Sensors sensors;  // Dữ liệu cảm biến
        public Control control;  // Trạng thái điều khiển

        public static class Sensors {
            public double temperature;
            public double humidity;
            public int gas;
            public int light;
            public boolean motion;
            public boolean rain;
            public String rfid;
            public boolean doorAlarm;
        }

        public static class Control {
            public boolean buzzer;
            public boolean door;
            public boolean fan;
            public boolean light;
            public boolean servo;
        }
    }

    // Class để lưu trữ trạng thái điều khiển
    public static class ControlState {
        public boolean fan;
        public boolean servo;
        public boolean door;
        public int rain;
        public int autoMode;
        public boolean ceilingFan;
        public boolean light;
    }

    // Class để lưu trữ cảnh báo
    public static class Alert {
        public String type;
        public String message;
        public long timestamp;
        public String key; // Key từ Firebase để có thể xóa
    }

    // Class để lưu trữ ngưỡng cảnh báo
    public static class Thresholds {
        public int gas = 750;
        public double temperature = 31.0;
        public int light = 3000;
    }
}
