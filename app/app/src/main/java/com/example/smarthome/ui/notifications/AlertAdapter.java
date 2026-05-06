package com.example.smarthome.ui.notifications;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.smarthome.FirebaseService;
import com.example.smarthome.R;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Adapter cho RecyclerView hiển thị danh sách cảnh báo
 * - Quản lý danh sách cảnh báo từ Firebase
 * - Hỗ trợ chọn và xóa cảnh báo
 * - Tự động sắp xếp theo thời gian (mới nhất lên đầu)
 */
public class AlertAdapter extends RecyclerView.Adapter<AlertAdapter.AlertViewHolder> {

    // ======================== DATA =======================
    private List<FirebaseService.Alert> alerts;        // Danh sách cảnh báo
    private List<Boolean> selectedItems;               // Trạng thái chọn của từng item
    private OnItemClickListener listener;              // Listener cho sự kiện click
    private FirebaseService firebaseService;           // Service để xóa cảnh báo

    /**
     * Interface cho các sự kiện click trên item
     */
    public interface OnItemClickListener {
        void onItemClick(int position);
        void onItemLongClick(int position);
        void onSelectionChanged();
    }

    /**
     * Constructor - Khởi tạo adapter
     */
    public AlertAdapter() {
        this.alerts = new ArrayList<>();
        this.selectedItems = new ArrayList<>();
        this.firebaseService = FirebaseService.getInstance();
    }

    /**
     * Thiết lập listener cho các sự kiện click
     */
    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    // ======================== ALERT MANAGEMENT =======================
    
    /**
     * Thêm cảnh báo mới vào danh sách (tránh trùng lặp)
     */
    public void addAlert(FirebaseService.Alert alert) {
        // Kiểm tra xem alert đã tồn tại chưa (dựa vào key hoặc timestamp + message)
        boolean exists = false;
        for (FirebaseService.Alert existingAlert : alerts) {
            if (alert.key != null && alert.key.equals(existingAlert.key)) {
                exists = true;
                break;
            }
            // Hoặc kiểm tra theo timestamp + message nếu không có key
            if (alert.key == null && existingAlert.key == null && 
                alert.timestamp == existingAlert.timestamp && 
                alert.message.equals(existingAlert.message)) {
                exists = true;
                break;
            }
        }
        
        if (!exists) {
            alerts.add(0, alert); // Thêm vào đầu danh sách
            selectedItems.add(0, false);
            notifyItemInserted(0);
        }
    }

    public void removeAlert(int position) {
        if (position >= 0 && position < alerts.size()) {
            alerts.remove(position);
            selectedItems.remove(position);
            notifyItemRemoved(position);
        }
    }

    public void removeSelectedAlerts() {
        for (int i = selectedItems.size() - 1; i >= 0; i--) {
            if (selectedItems.get(i)) {
                FirebaseService.Alert alert = alerts.get(i);
                // Xóa từ Firebase nếu có key
                if (alert.key != null && !alert.key.isEmpty()) {
                    firebaseService.deleteAlert(alert.key);
                }
                removeAlert(i);
            }
        }
        clearSelection();
    }

    public void selectAll() {
        for (int i = 0; i < selectedItems.size(); i++) {
            selectedItems.set(i, true);
        }
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    public void clearSelection() {
        for (int i = 0; i < selectedItems.size(); i++) {
            selectedItems.set(i, false);
        }
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    public void clearAll() {
        alerts.clear();
        selectedItems.clear();
        notifyDataSetChanged();
        if (listener != null) {
            listener.onSelectionChanged();
        }
    }

    public boolean hasSelectedItems() {
        for (Boolean selected : selectedItems) {
            if (selected) return true;
        }
        return false;
    }

    public int getSelectedCount() {
        int count = 0;
        for (Boolean selected : selectedItems) {
            if (selected) count++;
        }
        return count;
    }

    @NonNull
    @Override
    public AlertViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_alert, parent, false);
        return new AlertViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull AlertViewHolder holder, int position) {
        FirebaseService.Alert alert = alerts.get(position);
        boolean isSelected = selectedItems.get(position);

        holder.bind(alert, isSelected, position);
    }

    @Override
    public int getItemCount() {
        return alerts.size();
    }

    class AlertViewHolder extends RecyclerView.ViewHolder {
        private CheckBox cbSelect;
        private TextView tvAlertIcon;
        private TextView tvAlertType;
        private TextView tvAlertMessage;
        private TextView tvAlertTime;
        private View vStatusIndicator;

        public AlertViewHolder(@NonNull View itemView) {
            super(itemView);
            cbSelect = itemView.findViewById(R.id.cb_select);
            tvAlertIcon = itemView.findViewById(R.id.tv_alert_icon);
            tvAlertType = itemView.findViewById(R.id.tv_alert_type);
            tvAlertMessage = itemView.findViewById(R.id.tv_alert_message);
            tvAlertTime = itemView.findViewById(R.id.tv_alert_time);
            vStatusIndicator = itemView.findViewById(R.id.v_status_indicator);
        }

        public void bind(FirebaseService.Alert alert, boolean isSelected, int position) {
            // Set checkbox state
            cbSelect.setChecked(isSelected);

            // Set alert icon
            tvAlertIcon.setText(getAlertIcon(alert.type));

            // Set alert type
            tvAlertType.setText(alert.type.toUpperCase());

            // Set alert message
            tvAlertMessage.setText(alert.message);

            // Set alert time
            tvAlertTime.setText(formatTimestamp(alert.timestamp));

            // Set status indicator color
            vStatusIndicator.setBackgroundColor(getStatusColor(alert.type));

            // Set click listeners
            cbSelect.setOnCheckedChangeListener((buttonView, checked) -> {
                selectedItems.set(position, checked);
                if (listener != null) {
                    listener.onSelectionChanged();
                }
            });

            itemView.setOnClickListener(v -> {
                if (listener != null) {
                    listener.onItemClick(position);
                }
            });

            itemView.setOnLongClickListener(v -> {
                if (listener != null) {
                    listener.onItemLongClick(position);
                }
                return true;
            });
        }

        private String getAlertIcon(String alertType) {
            switch (alertType) {
                case "gas_alarm":
                    return "⚠️";
                case "high_temp":
                    return "🌡️";
                case "rfid_access":
                    return "🔓";
                case "rfid_denied":
                    return "🔒";
                case "rain_detected":
                    return "🌧️";
                default:
                    return "📢";
            }
        }

        private String formatTimestamp(long timestamp) {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
            return sdf.format(new Date(timestamp));
        }

        private int getStatusColor(String alertType) {
            switch (alertType) {
                case "gas_alarm":
                    return 0xFFF44336; // Red
                case "high_temp":
                    return 0xFFFF9800; // Orange
                case "rfid_access":
                    return 0xFF4CAF50; // Green
                case "rfid_denied":
                    return 0xFF9C27B0; // Purple
                case "rain_detected":
                    return 0xFF2196F3; // Blue
                default:
                    return 0xFF2196F3; // Blue
            }
        }
    }
}
