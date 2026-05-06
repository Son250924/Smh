package com.example.smarthome.ui.home;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.example.smarthome.FirebaseService;
import com.example.smarthome.R;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class HomeFragment extends Fragment implements 
        FirebaseService.SensorDataListener, 
        FirebaseService.ThresholdListener {

    // ======================== THRESHOLDS (được cập nhật từ Firebase) =======================
    private double tempThreshold = 31.0;  // Ngưỡng nhiệt độ (mặc định)
    private int gasThreshold = 750;        // Ngưỡng khí gas (mặc định)

    // ======================== UI COMPONENTS =======================
    private FirebaseService firebaseService;
    private TextView tvTemperature, tvHumidity;
    private TextView tvGasStatus, tvTemperatureStatus, tvDoorStatus, tvRainStatus;

    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_home, container, false);
        
        firebaseService = FirebaseService.getInstance();
        
        initViews(root);
        
        // Bắt đầu lắng nghe dữ liệu từ Firebase
        firebaseService.listenToSensorData(this);
        
        // Lắng nghe thay đổi ngưỡng cảnh báo từ Firebase
        firebaseService.listenToThresholds(this);
        
        return root;
    }

    private void initViews(View root) {
        tvTemperature = root.findViewById(R.id.tv_temperature);
        tvHumidity = root.findViewById(R.id.tv_humidity);
        
        // System Status Views
        tvGasStatus = root.findViewById(R.id.tv_gas_status);
        tvTemperatureStatus = root.findViewById(R.id.tv_temperature_status);
        tvDoorStatus = root.findViewById(R.id.tv_door_status);
        tvRainStatus = root.findViewById(R.id.tv_rain_status);
        
        // Hiển thị dữ liệu mặc định
        tvTemperature.setText("--°C");
        tvHumidity.setText("--%");
        
        // System Status defaults
        tvGasStatus.setText(getString(R.string.home_status_safe));
        tvTemperatureStatus.setText(getString(R.string.home_status_normal));
        tvDoorStatus.setText(getString(R.string.home_status_safe));
        tvRainStatus.setText(getString(R.string.home_rain_no));
    }


    @Override
    public void onSensorDataChanged(FirebaseService.SensorData sensorData) {
        if (sensorData == null || sensorData.sensors == null) return;

        FirebaseService.SensorData.Sensors sensors = sensorData.sensors;
        
        // Cập nhật UI trên main thread
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                // Cập nhật nhiệt độ và độ ẩm
                tvTemperature.setText(String.format("%.1f°C", sensors.temperature));
                tvHumidity.setText(String.format("%.1f%%", sensors.humidity));
                
                // Cập nhật trạng thái hệ thống
                updateSystemStatus(sensors);
            });
        }
    }

    @Override
    public void onThresholdChanged(FirebaseService.Thresholds thresholds) {
        // Cập nhật ngưỡng từ Firebase
        if (thresholds != null) {
            gasThreshold = thresholds.gas;
            tempThreshold = thresholds.temperature;
        }
    }
    
    /**
     * Cập nhật trạng thái hệ thống dựa trên dữ liệu cảm biến
     */
    private void updateSystemStatus(FirebaseService.SensorData.Sensors sensors) {
        // Gas Status
        if (sensors.gas > gasThreshold) {
            tvGasStatus.setText(getString(R.string.home_status_danger));
            tvGasStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_red_dark));
        } else {
            tvGasStatus.setText(getString(R.string.home_status_safe));
            tvGasStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_green_dark));
        }
        
        // Temperature Status - Nhiệt độ quá ngưỡng thì nguy hiểm
        if (sensors.temperature >= tempThreshold) {
            tvTemperatureStatus.setText(getString(R.string.home_status_danger));
            tvTemperatureStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_red_dark));
        } else {
            tvTemperatureStatus.setText(getString(R.string.home_status_normal));
            tvTemperatureStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_green_dark));
        }
        
        // Door Status - Kiểm tra cảnh báo RFID
        if (sensors.doorAlarm) {
            tvDoorStatus.setText(getString(R.string.home_status_alert));
            tvDoorStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_red_dark));
        } else {
            tvDoorStatus.setText(getString(R.string.home_status_safe));
            tvDoorStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_green_dark));
        }
        
        // Rain Status
        if (sensors.rain) {
            tvRainStatus.setText(getString(R.string.home_rain_yes));
            tvRainStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_blue_dark));
        } else {
            tvRainStatus.setText(getString(R.string.home_rain_no));
            tvRainStatus.setTextColor(ContextCompat.getColor(getContext(), android.R.color.holo_blue_light));
        }
    }
}