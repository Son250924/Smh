package com.example.smarthome.ui.notifications;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.smarthome.FirebaseService;
import com.example.smarthome.R;

/**
 * Fragment hiển thị lịch sử cảnh báo
 * - Hiển thị danh sách cảnh báo từ Firebase
 * - Cho phép chọn và xóa cảnh báo
 * - Tự động cập nhật khi có cảnh báo mới
 */
public class NotificationsFragment extends Fragment implements FirebaseService.AlertListener, AlertAdapter.OnItemClickListener {

    private static final String TAG = "NotificationsFragment";
    
    // ======================== UI COMPONENTS =======================
    private FirebaseService firebaseService;
    private RecyclerView rvAlerts;           // Danh sách cảnh báo
    private TextView tvEmptyState;           // Thông báo khi không có cảnh báo
    private CheckBox cbSelectAll;            // Checkbox chọn tất cả
    private Button btnDeleteSelected;        // Nút xóa đã chọn
    private AlertAdapter alertAdapter;       // Adapter cho RecyclerView

    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_notifications, container, false);
        
        // Khởi tạo Firebase service
        firebaseService = FirebaseService.getInstance();
        
        // Khởi tạo giao diện
        initViews(root);
        setupRecyclerView();
        setupClickListeners();
        
        // Hiển thị empty state ban đầu
        updateEmptyState();
        
        // Bắt đầu lắng nghe cảnh báo mới từ Firebase
        firebaseService.listenToAlerts(this);
        
        // Load alerts hiện có (chỉ 1 lần khi khởi tạo)
        loadExistingAlerts();
        
        
        return root;
    }

    /**
     * Khởi tạo các view components
     */
    private void initViews(View root) {
        rvAlerts = root.findViewById(R.id.rv_alerts);
        tvEmptyState = root.findViewById(R.id.tv_empty_state);
        cbSelectAll = root.findViewById(R.id.cb_select_all);
        btnDeleteSelected = root.findViewById(R.id.btn_delete_selected);
    }

    /**
     * Thiết lập RecyclerView cho danh sách cảnh báo
     */
    private void setupRecyclerView() {
        alertAdapter = new AlertAdapter();
        alertAdapter.setOnItemClickListener(this);
        
        rvAlerts.setLayoutManager(new LinearLayoutManager(getContext()));
        rvAlerts.setAdapter(alertAdapter);
        
        // Đảm bảo RecyclerView có thể scroll
        rvAlerts.setNestedScrollingEnabled(true);
        rvAlerts.setHasFixedSize(false);
        rvAlerts.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
    }

    /**
     * Thiết lập các sự kiện click cho buttons và checkboxes
     */
    private void setupClickListeners() {
        // Checkbox chọn tất cả
        cbSelectAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                alertAdapter.selectAll();
            } else {
                alertAdapter.clearSelection();
            }
        });

        // Nút xóa đã chọn
        btnDeleteSelected.setOnClickListener(v -> {
            int selectedCount = alertAdapter.getSelectedCount();
            if (selectedCount > 0) {
                alertAdapter.removeSelectedAlerts();
                Toast.makeText(getContext(), "Đã xóa " + selectedCount + " thông báo", Toast.LENGTH_SHORT).show();
                updateEmptyState();
            }
        });
    }

    /**
     * Xử lý khi nhận được cảnh báo mới từ Firebase
     */
    @Override
    public void onAlertReceived(FirebaseService.Alert alert) {
        
        if (getActivity() != null) {
            getActivity().runOnUiThread(() -> {
                alertAdapter.addAlert(alert);
                updateEmptyState();
                Log.d(TAG, "onAlertReceived: Added alert to adapter");
            });
        } else {
            Log.w(TAG, "onAlertReceived: Activity is null, cannot update UI");
        }
    }

    /**
     * Cập nhật trạng thái hiển thị khi không có cảnh báo
     */
    private void updateEmptyState() {
        View cardViewEmptyState = getView() != null ? getView().findViewById(R.id.cardViewEmptyState) : null;
        
        if (alertAdapter.getItemCount() == 0) {
            // Hiển thị empty state, ẩn RecyclerView
            if (cardViewEmptyState != null) {
                cardViewEmptyState.setVisibility(View.VISIBLE);
            }
            if (rvAlerts != null) {
                rvAlerts.setVisibility(View.GONE);
            }
        } else {
            // Hiển thị RecyclerView, ẩn empty state
            if (cardViewEmptyState != null) {
                cardViewEmptyState.setVisibility(View.GONE);
            }
            if (rvAlerts != null) {
                rvAlerts.setVisibility(View.VISIBLE);
            }
        }
    }

    /**
     * Load tất cả cảnh báo hiện có từ Firebase
     */
    private void loadExistingAlerts() {
        firebaseService.loadAllAlerts(this);
    }

    // ======================== ALERT ADAPTER LISTENERS =======================
    
    /**
     * Xử lý khi click vào một cảnh báo
     */
    @Override
    public void onItemClick(int position) {
        // Có thể thêm logic xem chi tiết alert
    }

    /**
     * Xử lý khi long click vào một cảnh báo
     */
    @Override
    public void onItemLongClick(int position) {
        // Có thể thêm logic chọn alert
    }

    /**
     * Cập nhật UI khi trạng thái chọn thay đổi
     */
    @Override
    public void onSelectionChanged() {
        // Cập nhật trạng thái nút xóa
        boolean hasSelected = alertAdapter.hasSelectedItems();
        btnDeleteSelected.setEnabled(hasSelected);
        
        // Cập nhật checkbox "Chọn tất cả"
        int selectedCount = alertAdapter.getSelectedCount();
        int totalCount = alertAdapter.getItemCount();
        
        if (selectedCount == 0) {
            cbSelectAll.setChecked(false);
        } else if (selectedCount == totalCount) {
            cbSelectAll.setChecked(true);
        } else {
            cbSelectAll.setChecked(false);
        }
    }
}