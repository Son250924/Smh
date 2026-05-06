package com.example.smarthome.ui.dashboard;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;

import com.example.smarthome.FirebaseService;
import com.example.smarthome.R;

public class DashboardFragment extends Fragment implements 
        FirebaseService.SensorDataListener, 
        FirebaseService.ControlStateListener {

    private FirebaseService firebaseService;
    
    // UI Components
    private TextView tvTemperature, tvHumidity, tvGas, tvLight, tvMotion, tvRain;
    private Switch swFan, swServo, swDoor, swRainDoor, swAutoMode, swCeilingFan, swLight;
    
    // Data
    private FirebaseService.SensorData currentSensorData;
    private FirebaseService.ControlState currentControlState;

    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_dashboard, container, false);
        
        firebaseService = FirebaseService.getInstance();
        
        initViews(root);
        setupListeners();
        
        // Bắt đầu lắng nghe dữ liệu từ Firebase
        firebaseService.listenToSensorData(this);
        firebaseService.listenToControlState(this);
        
        return root;
    }

    private void initViews(View root) {
        // Sensor data views
        tvTemperature = root.findViewById(R.id.tv_temperature);
        tvHumidity = root.findViewById(R.id.tv_humidity);
        tvGas = root.findViewById(R.id.tv_gas);
        tvLight = root.findViewById(R.id.tv_light);
        tvMotion = root.findViewById(R.id.tv_motion);
        tvRain = root.findViewById(R.id.tv_rain);
        
        // Control switches
        swFan = root.findViewById(R.id.sw_fan);
        swServo = root.findViewById(R.id.sw_servo);
        swDoor = root.findViewById(R.id.sw_door);
        swRainDoor = root.findViewById(R.id.sw_rain_door);
        swAutoMode = root.findViewById(R.id.sw_auto_mode);
        swCeilingFan = root.findViewById(R.id.sw_ceiling_fan);
        swLight = root.findViewById(R.id.sw_light);
    }

    private void setupListeners() {
        swFan.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.controlFan(isChecked);
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_fan_on) : getString(R.string.toast_fan_off), Toast.LENGTH_SHORT).show();
        });

        swServo.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.controlServo(isChecked);
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_window_open) : getString(R.string.toast_window_close), Toast.LENGTH_SHORT).show();
        });

        swDoor.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.controlDoor(isChecked);
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_door_open) : getString(R.string.toast_door_close), Toast.LENGTH_SHORT).show();
        });

        swRainDoor.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.controlRainDoor(isChecked ? 1 : 0);
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_rain_door_open) : getString(R.string.toast_rain_door_close), Toast.LENGTH_SHORT).show();
        });

        swAutoMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.setAutoMode(isChecked); // Logic đúng: isChecked = BẬT bảo mật
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_security_on) : getString(R.string.toast_security_off), Toast.LENGTH_SHORT).show();
        });

        swCeilingFan.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.controlCeilingFan(isChecked);
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_ceiling_fan_on) : getString(R.string.toast_ceiling_fan_off), Toast.LENGTH_SHORT).show();
        });

        swLight.setOnCheckedChangeListener((buttonView, isChecked) -> {
            firebaseService.controlLight(isChecked);
            Toast.makeText(getContext(), isChecked ? getString(R.string.toast_light_on) : getString(R.string.toast_light_off), Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onSensorDataChanged(FirebaseService.SensorData sensorData) {
        currentSensorData = sensorData;
        updateSensorDisplay();
    }

    @Override
    public void onControlStateChanged(FirebaseService.ControlState controlState) {
        currentControlState = controlState;
        updateControlDisplay();
    }

    private void updateSensorDisplay() {
        if (currentSensorData == null || currentSensorData.sensors == null) return;

        FirebaseService.SensorData.Sensors sensors = currentSensorData.sensors;
        
        tvTemperature.setText(String.format("%.1f°C", sensors.temperature));
        tvHumidity.setText(String.format("%.1f%%", sensors.humidity));
        tvGas.setText(String.valueOf(sensors.gas));
        tvLight.setText(String.valueOf(sensors.light));
        tvMotion.setText(sensors.motion ? getString(R.string.dashboard_motion_yes) : getString(R.string.dashboard_motion_no));
        tvRain.setText(sensors.rain ? getString(R.string.dashboard_rain_yes) : getString(R.string.dashboard_rain_no));
    }

    private void updateControlDisplay() {
        if (currentControlState == null) return;

        // Tạm thời tắt listener để tránh vòng lặp
        swFan.setOnCheckedChangeListener(null);
        swServo.setOnCheckedChangeListener(null);
        swDoor.setOnCheckedChangeListener(null);
        swRainDoor.setOnCheckedChangeListener(null);
        swAutoMode.setOnCheckedChangeListener(null);
        swCeilingFan.setOnCheckedChangeListener(null);
        swLight.setOnCheckedChangeListener(null);

        swFan.setChecked(currentControlState.fan);
        swServo.setChecked(currentControlState.servo);
        swDoor.setChecked(currentControlState.door);
        swRainDoor.setChecked(currentControlState.rain == 1);
        swAutoMode.setChecked(currentControlState.autoMode == 1);
        swCeilingFan.setChecked(currentControlState.ceilingFan);
        swLight.setChecked(currentControlState.light);

        // Bật lại listener
        setupListeners();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Cleanup listeners nếu cần
    }
}