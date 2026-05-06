package com.example.smarthome;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.database.FirebaseDatabase;

public class SmartHomeApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        FirebaseApp.initializeApp(this);
        
        // Thiết lập persistence trước khi sử dụng Firebase Database
        FirebaseDatabase.getInstance().setPersistenceEnabled(true);
    }
}
