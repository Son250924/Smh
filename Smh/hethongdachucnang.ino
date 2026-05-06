#include <Wire.h>
#include <WiFi.h>
#include <WiFiManager.h>  
#include <ESP32Servo.h>
#include <SPI.h>
#include <MFRC522.h>
#include <LiquidCrystal_I2C.h>
#include <DHT.h>
#include <HTTPClient.h>
#include <ArduinoJson.h>
#include <time.h>
#include <WebSocketMCP.h>

// ======================== PHẦN CỨNG ===========================
// GAS
#define GAS_SENSOR_PIN 34
#define BUZZER_PIN     25
#define RELAY_PIN      2
#define SERVO_PIN      14
#define GAS_THRESHOLD  750

// QUẠT TRẦN
#define FAN_INA 26
#define BTN_FAN_PIN 12

// MƯA
#define RAIN_SENSOR_PIN 35
#define SERVO_RAIN_PIN  27

// RFID & CỬA
#define SS_PIN         15
#define RST_PIN        16 // SCK=18, MISO=19, MOSI=23
#define SERVO_DOOR_PIN 13

// ÁNH SÁNG & PIR
#define LIGHT_SENSOR_PIN 36
#define PIR_SENSOR_PIN   4
#define LED_PIN          5
#define LIGHT_THRESHOLD  3000
#define LED_ON_DURATION  5000

// DHT22
#define DHT_PIN 32
#define DHT_TYPE DHT22
#define TEMP_THRESHOLD 31  

// Firebase
#define FIREBASE_HOST "smarthome-2ebef-default-rtdb.firebaseio.com"

// ========== MCP Server Configuration ==========
const char* mcpEndpoint = "wss://api.xiaozhi.me/mcp/?token=eyJhbGciOiJFUzI1NiIsInR5cCI6IkpXVCJ9.eyJ1c2VySWQiOjY3OTQ1NywiYWdlbnRJZCI6MTExOTI1MSwiZW5kcG9pbnRJZCI6ImFnZW50XzExMTkyNTEiLCJwdXJwb3NlIjoibWNwLWVuZHBvaW50IiwiaWF0IjoxNzY4NTcxMzYyLCJleHAiOjE4MDAxMjg5NjJ9.RszlwRhT-MN_-F9NqS9d38f65epCidqedFXm3VvYg8xxNqVFRBGn3R-VgwDyr4iyw9isbsYAHG3ubvLFAQyHnw";

// ======================== BIẾN TOÀN CỤC =======================
Servo servoWindow, servoRain, servoDoor;
MFRC522 rfid(SS_PIN, RST_PIN);
LiquidCrystal_I2C lcd(0x27, 16, 2);
DHT dht(DHT_PIN, DHT_TYPE);

bool gasAlarm        = false;
bool manualFanOn     = false;
bool manualServoOpen = false;
bool ceilingFanOn    = false;
bool isRaining       = false;
bool lastLedState    = false;
bool manualRainControl = false;
int currentRainPosition = 0; 
bool tempAlarm = false;     // Trạng thái cảnh báo nhiệt độ
bool doorAlarm = false;     // Trạng thái cảnh báo cửa cổng

// ========== Biến chế độ thủ công/tự động ==========
bool manualLightControl = false;  // false = auto (PIR + ánh sáng), true = manual (giọng nói/app)
bool manualDoorControl = false;   // false = auto (RFID), true = manual (giọng nói/app)
bool manualLightState = false;    // Trạng thái đèn khi điều khiển thủ công
bool manualFanControl = false;    // false = auto, true = manual cho quạt hút
bool manualCeilingFanControl = false; // false = auto, true = manual cho quạt trần
// ======================================================
String authorizedUIDs[] = {"53 AC D3 13", "CC 69 B5 02"};
unsigned long ledStartTime = 0;
unsigned long lastButtonPress = 0;
unsigned long lastDHTUpdate = 0;
unsigned long lastGasUpdate = 0;
unsigned long lastLightUpdate = 0;
unsigned long lastTempCheck = 0;
unsigned long lastFirebaseUpdate = 0;
const unsigned long FIREBASE_UPDATE_INTERVAL = 1000;
float lastValidTemp = 0;
float lastValidHumid = 0;
bool dhtInitialized = false;

// Biến để theo dõi trạng thái cũ - tránh lặp lại lệnh
int lastRainControl = -1;
bool lastFanState = false;
bool lastServoState = false;
bool lastDoorState = false;
int lastAutoMode = 0; // Mặc định TẮT bảo mật cửa cổng
bool lastCeilingFanState = false;
bool lastLightState = false;

// Biến theo dõi vị trí cửa
int currentDoorPosition = 180; // 180 = đóng, 90 = mở
int currentWindowPosition = 0; // 0 = đóng, 90 = mở

// Ngưỡng đọc từ Firebase (đồng bộ với app), dùng giá trị mặc định nếu chưa có
float tempThresholdValue = (float)TEMP_THRESHOLD;
int gasThresholdValue = GAS_THRESHOLD;

bool timeSynced = false;

// ========== MCP Client Instance ==========
WebSocketMCP mcpClient;
// ======================================================

// ======================== NGUYÊN MẪU HÀM ======================
void moveServoSlow(Servo &servo, int fromAngle, int toAngle, int stepDelay = 15);
void checkFanButton();
void checkGasSensor(int gasValue);
void checkRainSensor();
void checkRFID();
void checkLightAndMotion();
void applyControlLogic();
void updateLCD();
void sendDataToFirebase();
void readControlFromFirebase();
void readThresholdsFromFirebase();
void sendAlertToFirebase(String alertType, String message);
bool syncSystemClock();

// ========== MCP Functions ==========
void onConnectionStatus(bool connected);  // Callback khi kết nối MCP
void registerMCPTools();  // Đăng ký các MCP tools

// ======================== SETUP ===============================
void setup() {
  Serial.begin(115200);
  delay(500); // Đợi nguồn ổn định cho LCD và các thiết bị I2C trước khi khởi tạo

  // LCD - Khởi tạo sớm, sau khi nguồn ổn định, trước servos (tránh sụt áp)
  Wire.begin();
  delay(100);
  for (int i = 0; i < 3; i++) {
    lcd.init();
    delay(150);
  }
  lcd.backlight();
  lcd.clear();
  lcd.setCursor(0, 0); lcd.print("Dang khoi dong...");
  lcd.setCursor(0, 1); lcd.print("Cho he thong...");

  // GAS
  pinMode(GAS_SENSOR_PIN, INPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  pinMode(RELAY_PIN, OUTPUT);
  digitalWrite(BUZZER_PIN, LOW);
  digitalWrite(RELAY_PIN, HIGH);

  // SERVO
  servoWindow.attach(SERVO_PIN);   
  servoRain.attach(SERVO_RAIN_PIN);
  servoDoor.attach(SERVO_DOOR_PIN);
  
  // Khởi tạo servo từ từ để tránh quay nhanh
  Serial.println("Initializing servos...");
  delay(1000);
  servoWindow.write(0);
  currentWindowPosition = 0; // Khởi tạo vị trí cửa sổ
  delay(500);
  servoRain.write(0);
  currentRainPosition = 0; // Khởi tạo vị trí servo mưa
  delay(500);
  servoDoor.write(180); // Cửa cổng đóng ở 180 độ
  delay(1000);
  Serial.println("Servos initialized");

  // QUẠT TRẦN
  pinMode(FAN_INA, OUTPUT);
  digitalWrite(FAN_INA, LOW);
  pinMode(BTN_FAN_PIN, INPUT_PULLUP);

  // MƯA
  pinMode(RAIN_SENSOR_PIN, INPUT);

  // RFID
  SPI.begin();
  rfid.PCD_Init();

  // Ánh sáng & PIR
  pinMode(LIGHT_SENSOR_PIN, INPUT);
  pinMode(PIR_SENSOR_PIN, INPUT);
  pinMode(LED_PIN, OUTPUT);
  digitalWrite(LED_PIN, LOW);

  // DHT
  dht.begin();
  
  // Test DHT và đợi ổn định
  Serial.println("Initializing DHT22 sensor...");
  delay(2000); // Đợi DHT ổn định
  
  // Test đọc DHT lần đầu
  for (int i = 0; i < 5; i++) {
    float testTemp = dht.readTemperature();
    float testHumid = dht.readHumidity();
    
    Serial.print("DHT Test ");
    Serial.print(i + 1);
    Serial.print(" - Temp: ");
    Serial.print(testTemp);
    Serial.print("°C, Humidity: ");
    Serial.print(testHumid);
    Serial.println("%");
    
    if (!isnan(testTemp) && !isnan(testHumid)) {
      lastValidTemp = testTemp;
      lastValidHumid = testHumid;
      dhtInitialized = true;
      Serial.println("DHT22 initialized successfully!");
      break;
    }
    delay(1000);
  }
  
  if (!dhtInitialized) {
    Serial.println("WARNING: DHT22 initialization failed!");
  }

  // Cập nhật LCD - đang chờ PIR
  lcd.setCursor(0, 0); lcd.print("Dang khoi dong...");
  lcd.setCursor(0, 1); lcd.print("Cho PIR on dinh  ");
  Serial.println("Dang cho PIR on dinh (30s)...");
  delay(30000);
  Serial.println("PIR da san sang!");
  lcd.clear();

  // WiFi
  analogReadResolution(12);
  pinMode(0, INPUT_PULLUP);
  WiFiManager wm;
  if (digitalRead(0) == LOW) wm.resetSettings();
  if (!wm.autoConnect("ESP32_Setup")) ESP.restart();

  Serial.println("=== KET NOI THANH CONG ===");
  Serial.println("Connected! IP: " + WiFi.localIP().toString());
  syncSystemClock();
  
  // Gửi dữ liệu đầu tiên lên Firebase
  if (dhtInitialized) {
    sendDataToFirebase();
    Serial.println("Initial data sent to Firebase");
  }
  Serial.println("=== HE THONG DA KHOI DONG ===");
  Serial.println("He thong khoi dong - Preheat MQ2...");
  
  // ========== THÊM MỚI: Khởi tạo MCP Connection ==========
  // Lưu ý: WiFi đã được kết nối bởi WiFiManager ở trên, không cần kết nối WiFi lại
  mcpClient.begin(mcpEndpoint, onConnectionStatus);
  Serial.println("[MCP] Đang kết nối đến MCP Server...");
  // ======================================================
}

// ======================== LOOP ================================
void loop() {
  mcpClient.loop();
  
  int gasValue = analogRead(GAS_SENSOR_PIN);
  checkGasSensor(gasValue);
  
  // LOG GAS 
  if (millis() - lastGasUpdate >= 1000) {
    Serial.println("Gas Value: " + String(gasValue));
    lastGasUpdate = millis();
  }

  checkRainSensor();
  checkRFID();
  checkLightAndMotion();
  checkFanButton();
  applyControlLogic();

  // Update LCD 
  if (millis() - lastDHTUpdate > 2000) {
    updateLCD();
    lastDHTUpdate = millis();
  }

  // Gửi dữ liệu lên Firebase (mỗi 1 giây)
  if (millis() - lastFirebaseUpdate >= FIREBASE_UPDATE_INTERVAL) {
    sendDataToFirebase();
    readControlFromFirebase();
    readThresholdsFromFirebase();
    lastFirebaseUpdate = millis();
  }

  // Kiểm tra cảnh báo nhiệt độ 
  if (millis() - lastTempCheck >= 5000) {
    checkTemperatureAlarm();
    lastTempCheck = millis();
  }
 ;;
  delay(100);
}

// ======================== HÀM CHỨC NĂNG ========================
void checkGasSensor(int gasValue) {
  if (gasValue > gasThresholdValue && !gasAlarm) {
    gasAlarm = true;
    digitalWrite(BUZZER_PIN, HIGH);
    digitalWrite(RELAY_PIN, LOW);
    // Bật quạt trần khi phát hiện gas (nếu không ở chế độ thủ công)
    if (!manualCeilingFanControl) {
      ceilingFanOn = true;
      lastCeilingFanState = true;
      digitalWrite(FAN_INA, HIGH);
    }
    // Mở cửa sổ khi phát hiện gas
    if (currentWindowPosition != 90) {
      moveServoSlow(servoWindow, currentWindowPosition, 90, 20);
      currentWindowPosition = 90;
    }
    Serial.println("*** CANH BAO: Phat hien ro ri khi gas! ***");
    sendAlertToFirebase("gas_alarm", "Phát hiện rò rỉ khí gas - ngưỡng: " + String(gasThresholdValue));
  } 
  else if (gasValue <= gasThresholdValue && gasAlarm) {
    gasAlarm = false;
    digitalWrite(BUZZER_PIN, LOW);
    if (!manualCeilingFanControl && !tempAlarm) {
      ceilingFanOn = false;
      lastCeilingFanState = false;
      digitalWrite(FAN_INA, LOW);
    }
    Serial.println("*** AN TOAN: Het ro ri khi gas  ! ***");
  }
}

bool syncSystemClock() {
  const long gmtOffset = 7 * 3600;
  configTime(gmtOffset, 0, "pool.ntp.org", "time.nist.gov", "time.google.com");
  Serial.println("[RTC] Dang dong bo thoi gian tu NTP...");
  for (int i = 0; i < 15; i++) {
    struct tm timeinfo;
    if (getLocalTime(&timeinfo)) {
      Serial.print("[RTC] Hoan tat: ");
      Serial.println(&timeinfo, "%Y-%m-%d %H:%M:%S");
      timeSynced = true;
      return true;
    }
    Serial.println("[RTC] Cho NTP...");
    delay(1000);
  }
  Serial.println("[RTC] Loi: khong dong bo duoc NTP");
  timeSynced = false;
  return false;
}
void checkTemperatureAlarm() {
  if (!dhtInitialized) return; // Nếu DHT chưa sẵn sàng thì bỏ qua

  float t = dht.readTemperature();
  if (isnan(t)) return;

  bool isHot = t >= tempThresholdValue;

  if (isHot && !tempAlarm) {
    tempAlarm = true;
    Serial.println("*** CANH BAO: Nhiet do qua cao! ***");
    sendAlertToFirebase("high_temp", "Cảnh báo: Nhiệt độ vượt ngưỡng " + String(tempThresholdValue, 1) + "°C");
  } else if (!isHot && tempAlarm) {
    tempAlarm = false;
    Serial.println("*** NHAC LAI: Nhiet do da an toan ***");
  }

  if (isHot && !manualCeilingFanControl && !ceilingFanOn) {
    ceilingFanOn = true;
    lastCeilingFanState = true;
    digitalWrite(FAN_INA, HIGH);
    Serial.println("*** CEILING FAN: Auto ON do nhiet do cao ***");
    sendDataToFirebase();
  } else if (!isHot && !manualCeilingFanControl && !gasAlarm && ceilingFanOn) {
    ceilingFanOn = false;
    lastCeilingFanState = false;
    digitalWrite(FAN_INA, LOW);
    Serial.println("*** CEILING FAN: Auto OFF do nhiet do binh thuong ***");
    sendDataToFirebase();
  }
}
void checkRainSensor() {
  int rainValue = digitalRead(RAIN_SENSOR_PIN);
  
  // Debug: In giá trị cảm biến mưa mỗi 5 giây
  static unsigned long lastRainDebug = 0;
  if (millis() - lastRainDebug > 5000) {
    Serial.println("*** RAIN DEBUG: rainValue=" + String(rainValue) + ", isRaining=" + String(isRaining) + ", manualRainControl=" + String(manualRainControl) + " ***");
    lastRainDebug = millis();
  }
  
  // Debounce: Chỉ thay đổi trạng thái sau 2 giây ổn định
  static unsigned long lastRainChange = 0;
  static int lastStableRainValue = HIGH;
  
  if (rainValue != lastStableRainValue) {
    lastRainChange = millis();
    lastStableRainValue = rainValue;
  }
  
  // Chỉ thay đổi trạng thái nếu giá trị ổn định ít nhất 2 giây
  if (millis() - lastRainChange > 2000) {
    // *** CHỈ IN KHI CÓ THAY ĐỔI TRẠNG THÁI MƯA ***
    if (rainValue == LOW && !isRaining) {
      isRaining = true;
      // Tự động chuyển về chế độ auto khi phát hiện mưa
      if (manualRainControl) {
        manualRainControl = false;
        Serial.println("*** RAIN SENSOR: Chuyen ve che do tu dong khi phat hien mua ***");
      }
      Serial.println("*** RAIN SENSOR: Phat hien mua - dong cua ***");
      // Gửi thông báo mưa lên Firebase
      sendAlertToFirebase("rain_detected", "Phát hiện mưa - Đóng cửa mưa tự động");
      if (currentRainPosition != 90) {
        moveServoSlow(servoRain, currentRainPosition, 90, 20);
        currentRainPosition = 90;
      }
    } 
    else if (rainValue == HIGH && isRaining) {
      isRaining = false;
      // Tự động chuyển về chế độ auto khi hết mưa
      if (manualRainControl) {
        manualRainControl = false;
        Serial.println("*** RAIN SENSOR: Chuyen ve che do tu dong khi het mua ***");
      }
      Serial.println("*** RAIN SENSOR: Het mua - mo cua ***");
      if (currentRainPosition != 0) {
        moveServoSlow(servoRain, currentRainPosition, 0, 20);
        currentRainPosition = 0;
      }
    }
  }
}

void checkRFID() {
  // Chỉ hoạt động khi bảo mật cửa cổng TẮT (autoMode = 0)
  if (lastAutoMode == 1) {
    // In thông báo debug mỗi 10 giây
    static unsigned long lastDebugTime = 0;
    if (millis() - lastDebugTime > 10000) {
      Serial.println("*** RFID: Tắt do bảo mật cửa cổng (autoMode = " + String(lastAutoMode) + ") ***");
      lastDebugTime = millis();
    }
    return; // Tắt RFID khi bảo mật cửa cổng BẬT
  }
  
  if (!rfid.PICC_IsNewCardPresent() || !rfid.PICC_ReadCardSerial()) return;
  
  String cardUID = "";
  for (byte i = 0; i < rfid.uid.size; i++) {
    cardUID += String(rfid.uid.uidByte[i] < 0x10 ? " 0" : " ");
    cardUID += String(rfid.uid.uidByte[i], HEX);
  }
  cardUID.toUpperCase();
  cardUID.trim();
  
  Serial.println("*** RFID: Phát hiện thẻ - UID: " + cardUID + " ***");

  bool isAuthorized = false;
  for (auto &id : authorizedUIDs) {
    if (cardUID == id) { isAuthorized = true; break; }
  }

  if (isAuthorized) {
    // Tự động chuyển về chế độ auto khi quẹt thẻ hợp lệ
    if (manualDoorControl) {
      manualDoorControl = false;
      Serial.println("*** RFID: Chuyen ve che do tu dong khi quet the hop le ***");
    }
    Serial.println("*** RFID: The hop le, mo cua - UID: " + cardUID + " ***");
    digitalWrite(BUZZER_PIN, HIGH); 
    delay(1000); 
    digitalWrite(BUZZER_PIN, LOW);
    
    // Mở cửa từ vị trí hiện tại
    moveServoSlow(servoDoor, currentDoorPosition, 90, 40);
    delay(5000);
    // Đóng cửa từ từ
    moveServoSlow(servoDoor, 90, 180, 40);
    doorAlarm = false; // Reset cảnh báo cửa cổng khi mở thành công
    sendAlertToFirebase("rfid_access", "Cua mo bang RFID: " + cardUID);
  } else {
    Serial.println("*** RFID: The khong hop le - UID: " + cardUID + " ***");
    // Buzzer kêu 2 lần khi thẻ sai
    for (int i = 0; i < 2; i++) {
      digitalWrite(BUZZER_PIN, HIGH);
      delay(150);
      digitalWrite(BUZZER_PIN, LOW);
      delay(150);
    }
    doorAlarm = true; // Đánh dấu có cảnh báo cửa cổng
    sendAlertToFirebase("rfid_denied", "The RFID khong hop le: " + cardUID);
  }
  rfid.PICC_HaltA();
}

void checkLightAndMotion() {
  int lightValue = analogRead(LIGHT_SENSOR_PIN);
  int pirValue   = digitalRead(PIR_SENSOR_PIN);

  // *** IN GIÁ TRỊ ÁNH SÁNG 1 GIÂY 1 LẦN ***
  if (millis() - lastLightUpdate >= 1000) {
    Serial.println("Light Value: " + String(lightValue));
    lastLightUpdate = millis();
  }

  // ========== kiểm tra chế độ thủ công ==========
  // Chỉ điều khiển tự động nếu KHÔNG ở chế độ thủ công
  if (!manualLightControl) {
    // CHẾ ĐỘ TỰ ĐỘNG: Bật/tắt theo cảm biến PIR + ánh sáng
    // *** IN THÔNG BÁO KHI ĐỦ ĐIỀU KIỆN BẬT ĐÈN ***
    if (pirValue == HIGH && lightValue > LIGHT_THRESHOLD) {
      digitalWrite(LED_PIN, HIGH);
      if (!lastLedState) { // Chỉ in khi mới bật đèn
        Serial.println("*** LIGHT CONTROL: Troi toi, co chuyen dong --> Bat den hien (TỰ ĐỘNG) ***");
      }
      lastLedState = true;
      ledStartTime = millis();
    }

    // *** IN THÔNG BÁO KHI TẮT ĐÈN ***
    if (lastLedState && millis() - ledStartTime > LED_ON_DURATION && pirValue == LOW) {
      digitalWrite(LED_PIN, LOW);
      Serial.println("*** LIGHT CONTROL: Khong con chuyen dong --> Tat den hien (TỰ ĐỘNG) ***");
      lastLedState = false;
    }
  } else {
    // CHẾ ĐỘ THỦ CÔNG: Giữ nguyên trạng thái đã set (không bị logic tự động can thiệp)
    digitalWrite(LED_PIN, manualLightState ? HIGH : LOW);
    lastLedState = manualLightState;
  }
  // ======================================================
}

void checkFanButton() {
  if (digitalRead(BTN_FAN_PIN) == LOW && millis() - lastButtonPress > 500) {
    ceilingFanOn = !ceilingFanOn;
    digitalWrite(FAN_INA, ceilingFanOn ? HIGH : LOW);
    lastButtonPress = millis();
    Serial.println("*** CEILING FAN: Button pressed - " + String(ceilingFanOn ? "ON" : "OFF") + " ***");
    
    // Cập nhật Firebase ngay lập tức khi có thay đổi
    sendDataToFirebase();
  }
}

void applyControlLogic() {
 if (gasAlarm) {
    // Ưu tiên cao nhất: khi có gas thì luôn bật quạt và mở cửa sổ
    digitalWrite(RELAY_PIN, LOW);
    // Chỉ di chuyển nếu chưa ở vị trí mở
    if (currentWindowPosition != 90) {
      moveServoSlow(servoWindow, currentWindowPosition, 90, 20);
      currentWindowPosition = 90;
    }
  } 
  else if (tempAlarm) {
    // Khi nhiệt độ quá ngưỡng thì bật quạt (chỉ bật, không cần mở cửa sổ)
    digitalWrite(RELAY_PIN, LOW);
    // Cửa sổ theo điều khiển thủ công
    int targetAngle = manualServoOpen ? 90 : 0;
    if (currentWindowPosition != targetAngle) {
      moveServoSlow(servoWindow, currentWindowPosition, targetAngle, 20);
      currentWindowPosition = targetAngle;
    }
  } 
  else {
    // Bình thường: quạt/cửa theo điều khiển thủ công
    digitalWrite(RELAY_PIN, manualFanOn ? LOW : HIGH);
    int targetAngle = manualServoOpen ? 90 : 0;
    if (currentWindowPosition != targetAngle) {
      moveServoSlow(servoWindow, currentWindowPosition, targetAngle, 20);
      currentWindowPosition = targetAngle;
    }
  }
}

void updateLCD() {
  float h = dht.readHumidity();
  float t = dht.readTemperature();

  lcd.clear();
  lcd.setCursor(0, 0);
  lcd.print("Nhiet: ");
  if (!isnan(t)) {
    lcd.print(t, 1);
    lastValidTemp = t; // *** Cập nhật giá trị hợp lệ ***
  } else {
    lcd.print("Err");
  }
  lcd.print("C");

  lcd.setCursor(0, 1);
  lcd.print("Do am: ");
  if (!isnan(h)) {
    lcd.print(h, 1);
    lastValidHumid = h; // *** Cập nhật giá trị hợp lệ ***
  } else {
    lcd.print("Err");
  }
  lcd.print("%");
}

// HÀM GỬI DỮ LIỆU LÊN FIREBASE
void sendDataToFirebase() {
  if (WiFi.status() != WL_CONNECTED) {
    Serial.println("WiFi not connected");
    return;
  }

  // Đọc dữ liệu mới từ DHT
  float currentTemp = dht.readTemperature();
  float currentHumid = dht.readHumidity();
  
  // Sử dụng dữ liệu mới nếu hợp lệ, nếu không dùng dữ liệu cũ
  if (!isnan(currentTemp)) {
    lastValidTemp = currentTemp;
  }
  if (!isnan(currentHumid)) {
    lastValidHumid = currentHumid;
  }

  // Đọc giá trị cảm biến
  int gasValue = analogRead(GAS_SENSOR_PIN);
  int lightValue = analogRead(LIGHT_SENSOR_PIN);
  int pirValue = digitalRead(PIR_SENSOR_PIN);
  int rainValue = digitalRead(RAIN_SENSOR_PIN);

  // Tạo JSON data
  StaticJsonDocument<512> doc;
  doc["sensors"]["temperature"] = lastValidTemp;
  doc["sensors"]["humidity"] = lastValidHumid;
  doc["sensors"]["gas"] = gasValue;
  doc["sensors"]["light"] = lightValue;
  doc["sensors"]["motion"] = pirValue == HIGH;
  doc["sensors"]["rain"] = rainValue == LOW;
  doc["sensors"]["rfid"] = "none";
  doc["sensors"]["doorAlarm"] = doorAlarm; //  trạng thái cảnh báo cửa cổng
  
  doc["control"]["buzzer"] = gasAlarm;
  doc["control"]["door"] = false; // Cập nhật khi có RFID
  doc["control"]["fan"] = manualFanOn || gasAlarm || tempAlarm;
  doc["control"]["ceilingFan"] = ceilingFanOn; //  trạng thái quạt trần
  doc["control"]["light"] = lastLedState;
  doc["control"]["servo"] = manualServoOpen || gasAlarm;
  
  // ==========Gửi trạng thái chế độ điều khiển ==========
  doc["control"]["lightMode"] = manualLightControl ? "manual" : "auto";
  doc["control"]["doorMode"] = manualDoorControl ? "manual" : "auto";
  doc["control"]["fanMode"] = manualFanControl ? "manual" : "auto";
  doc["control"]["ceilingFanMode"] = manualCeilingFanControl ? "manual" : "auto";
  doc["control"]["rainMode"] = manualRainControl ? "manual" : "auto";
  // ======================================================

  String jsonString;
  serializeJson(doc, jsonString);

  // Gửi lên Firebase
  HTTPClient http;
  String url = "https://" + String(FIREBASE_HOST) + "/data.json";
  http.begin(url);
  http.addHeader("Content-Type", "application/json");
  
  int httpResponseCode = http.PUT(jsonString);
  
  if (httpResponseCode > 0) {
    Serial.println("=== FIREBASE UPDATE ===");
    Serial.print("HTTP Response Code: ");
    Serial.println(httpResponseCode);
    Serial.print("Temperature: ");
    Serial.print(lastValidTemp);
    Serial.println("°C");
    Serial.print("Humidity: ");
    Serial.print(lastValidHumid);
    Serial.println("%");
    Serial.println("Data sent to Firebase successfully");
    Serial.println("========================");
  } else {
    Serial.print("Firebase update failed. Error code: ");
    Serial.println(httpResponseCode);
  }
  
  http.end();
}

// HÀM ĐỌC ĐIỀU KHIỂN TỪ FIREBASE
void readControlFromFirebase() {
  if (WiFi.status() != WL_CONNECTED) {
    return;
  }

  HTTPClient http;
  String url = "https://" + String(FIREBASE_HOST) + "/control.json";
  http.begin(url);
  
  int httpResponseCode = http.GET();
  
  if (httpResponseCode > 0) {
    String payload = http.getString();
    
    StaticJsonDocument<256> doc;
    DeserializationError error = deserializeJson(doc, payload);
    
    if (!error) {
      // Đọc trạng thái điều khiển từ Firebase
      if (doc.containsKey("fan")) {
        bool newFanState = doc["fan"];
        if (manualFanControl) {
          Serial.println("Fan control ignored (manual mode active)");
        } else if (newFanState != lastFanState && !gasAlarm) {
          manualFanOn = newFanState;
          lastFanState = newFanState;
          digitalWrite(RELAY_PIN, manualFanOn ? LOW : HIGH);
          Serial.println("Fan control updated from Firebase: " + String(manualFanOn ? "ON" : "OFF"));
          
          // Cập nhật Firebase ngay lập tức
          sendDataToFirebase();
        }
      }
      
      if (doc.containsKey("servo")) {
        bool newServoState = doc["servo"];
        if (newServoState != lastServoState && !gasAlarm) {
          manualServoOpen = newServoState;
          lastServoState = newServoState;
          // Dùng moveServoSlow để di chuyển mượt mà
          int targetAngle = manualServoOpen ? 90 : 0;
          if (currentWindowPosition != targetAngle) {
            moveServoSlow(servoWindow, currentWindowPosition, targetAngle, 20);
            currentWindowPosition = targetAngle;
          }
          Serial.println("Servo control updated from Firebase: " + String(manualServoOpen ? "OPEN" : "CLOSE"));
          
          // Cập nhật Firebase ngay lập tức
          sendDataToFirebase();
        }
      }
      
      if (doc.containsKey("door")) {
        bool doorControl = doc["door"];
        if (doorControl && !lastDoorState) {
          lastDoorState = true;
          digitalWrite(BUZZER_PIN, HIGH); 
          delay(1000); 
          digitalWrite(BUZZER_PIN, LOW);
          
          // Mở cửa từ vị trí hiện tại đến 90 độ
          moveServoSlow(servoDoor, currentDoorPosition, 90, 20);
          delay(5000);
          // Đóng cửa từ 90 độ về 180 độ
          moveServoSlow(servoDoor, 90, 180, 20);
          Serial.println("Door opened via Firebase");
        } else if (!doorControl) {
          lastDoorState = false;
        }
      }
      
      if (doc.containsKey("rain")) {
        int rainControl = doc["rain"];
        // Chỉ thực hiện nếu giá trị thay đổi và không ở chế độ thủ công
        if (manualRainControl) {
          Serial.println("Rain control ignored (manual mode active)");
        } else if (rainControl != lastRainControl) {
          lastRainControl = rainControl;
          
          if (rainControl == 1) {
            if (currentRainPosition != 90) {
              moveServoSlow(servoRain, currentRainPosition, 90, 20);
              currentRainPosition = 90;
            }
            Serial.println("Manual: Dong cua mua");
          } else {
            if (currentRainPosition != 0) {
              moveServoSlow(servoRain, currentRainPosition, 0, 20);
              currentRainPosition = 0;
            }
            Serial.println("Manual: Mo cua mua");
          }
        }
      }
      
      if (doc.containsKey("autoMode")) {
        int autoMode = doc["autoMode"];
        if (autoMode != lastAutoMode) {
          lastAutoMode = autoMode;
          if (autoMode == 0) {
            manualRainControl = false;
            Serial.println("Tat bao mat cua cong - RFID hoat dong binh thuong");
          } else {
            Serial.println("Bat bao mat cua cong - RFID bi vo hieu hoa");
          }
        }
      }
      
      if (doc.containsKey("ceilingFan")) {
        bool ceilingFanControl = doc["ceilingFan"];
        if (manualCeilingFanControl) {
          Serial.println("Ceiling fan control ignored (manual mode active)");
        } else if (ceilingFanControl != lastCeilingFanState) {
          lastCeilingFanState = ceilingFanControl;
          ceilingFanOn = ceilingFanControl; // Đồng bộ biến ceilingFanOn
          digitalWrite(FAN_INA, ceilingFanControl ? HIGH : LOW);
          Serial.println("Ceiling fan control: " + String(ceilingFanControl ? "ON" : "OFF"));
          
          // Cập nhật Firebase ngay lập tức để app nhận được trạng thái mới
          sendDataToFirebase();
        }
      }
      
      if (doc.containsKey("light")) {
        bool lightControl = doc["light"];
        if (lightControl != lastLightState) {
          lastLightState = lightControl;
          
          // ========== Bật chế độ thủ công khi điều khiển từ app ==========
          if (lightControl == true) {
            manualLightControl = true;  // Bật chế độ thủ công
            manualLightState = true;
          } else {
            manualLightControl = false; // Tắt đèn → chuyển về tự động
            manualLightState = false;
          }
          
          digitalWrite(LED_PIN, lightControl ? HIGH : LOW);
          ledStartTime = millis(); // Reset timer
          Serial.println("Light control: " + String(lightControl ? "ON" : "OFF") + " (Thủ công từ app)");
          // Cập nhật Firebase ngay lập tức
          sendDataToFirebase();
        }
      }
      
      // ==========Đọc chế độ từ Firebase (nếu app muốn chuyển về tự động) ==========
      if (doc.containsKey("lightMode")) {
        String mode = doc["lightMode"].as<String>();
        if (mode == "auto" && manualLightControl) {
          manualLightControl = false;
          Serial.println("Light mode: Chuyển về TỰ ĐỘNG từ app");
          sendDataToFirebase();
        } else if (mode == "manual" && !manualLightControl) {
          manualLightControl = true;
          Serial.println("Light mode: Chuyển sang THỦ CÔNG từ app");
          sendDataToFirebase();
        }
      }
      
      if (doc.containsKey("fanMode")) {
        String mode = doc["fanMode"].as<String>();
        bool manual = (mode == "manual");
        if (manual != manualFanControl) {
          manualFanControl = manual;
          Serial.println("Fan mode: " + String(manual ? "THỦ CÔNG" : "TỰ ĐỘNG"));
          sendDataToFirebase();
        }
      }
      
      if (doc.containsKey("ceilingFanMode")) {
        String mode = doc["ceilingFanMode"].as<String>();
        bool manual = (mode == "manual");
        if (manual != manualCeilingFanControl) {
          manualCeilingFanControl = manual;
          Serial.println("Ceiling fan mode: " + String(manual ? "THỦ CÔNG" : "TỰ ĐỘNG"));
          sendDataToFirebase();
        }
      }
      
      if (doc.containsKey("rainMode")) {
        String mode = doc["rainMode"].as<String>();
        bool manual = (mode == "manual");
        if (manual != manualRainControl) {
          manualRainControl = manual;
          if (!manual) {
            lastRainControl = -1;
          }
          Serial.println("Rain door mode: " + String(manual ? "THỦ CÔNG" : "TỰ ĐỘNG"));
          sendDataToFirebase();
        }
      }
    }
  }
  
  http.end();
}

// HÀM ĐỌC NGƯỠNG CẢNH BÁO TỪ FIREBASE (đồng bộ với app)
void readThresholdsFromFirebase() {
  if (WiFi.status() != WL_CONNECTED) {
    return;
  }

  HTTPClient http;
  String url = "https://" + String(FIREBASE_HOST) + "/settings/thresholds.json";
  http.begin(url);
  
  int httpResponseCode = http.GET();
  
  if (httpResponseCode > 0) {
    String payload = http.getString();
    
    StaticJsonDocument<384> doc;
    DeserializationError error = deserializeJson(doc, payload);
    
    if (!error) {
      if (doc.containsKey("temperature")) {
        double v = doc["temperature"];
        if (v >= 0 && v <= 60) {
          tempThresholdValue = (float)v;
        }
      }
      if (doc.containsKey("gas")) {
        int v = doc["gas"];
        if (v >= 0 && v <= 4095) {
          gasThresholdValue = v;
        }
      }
    }
  }
  
  http.end();
}

// HÀM GỬI CẢNH BÁO LÊN FIREBASE
void sendAlertToFirebase(String alertType, String message) {
  if (WiFi.status() != WL_CONNECTED) {
    return;
  }

  // Timestamp: dùng thời gian thực (NTP) nếu đã sync, không thì fallback
  long long ts;
  if (timeSynced) {
    time_t now;
    time(&now);
    ts = (long long)now * 1000LL;  // millisecond since epoch (Android cần)
  } else {
    ts = (long long)millis() + 1730000000000LL;  // fallback nếu chưa sync NTP
  }

  StaticJsonDocument<256> doc;
  doc["type"] = alertType;
  doc["message"] = message;
  doc["timestamp"] = ts;

  String jsonString;
  serializeJson(doc, jsonString);

  HTTPClient http;
  String url = "https://" + String(FIREBASE_HOST) + "/alerts.json";
  http.begin(url);
  http.addHeader("Content-Type", "application/json");
  
  int httpResponseCode = http.POST(jsonString);
  
  if (httpResponseCode > 0) {
    Serial.println("*** ALERT SENT: " + alertType + " - " + message + " ***");
    Serial.println("Response code: " + String(httpResponseCode));
    Serial.println("URL: " + url);
    Serial.println("JSON: " + jsonString);
  } else {
    Serial.println("*** ALERT FAILED: " + alertType + " ***");
    Serial.println("Error code: " + String(httpResponseCode));
    Serial.println("URL: " + url);
    Serial.println("JSON: " + jsonString);
  }
  
  http.end();
}

// ========== MCP Connection Callback ==========
void onConnectionStatus(bool connected) {
  if (connected) {
    Serial.println("[MCP] Đã kết nối đến MCP Server");
    // Kết nối thành công → Đăng ký các tools
    registerMCPTools();
  } else {
    Serial.println("[MCP] Mất kết nối với MCP Server");
  }
}
// ======================================================

// ========== Đăng ký MCP Tools ==========
void registerMCPTools() {
  // Tool 1: Điều khiển đèn hiên
  mcpClient.registerTool(
    "control_light",
    "Bật hoặc tắt đèn hiên",
    "{\"type\":\"object\",\"properties\":{\"state\":{\"type\":\"boolean\"}},\"required\":[\"state\"]}",
    [](const String& args) {
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      bool state = doc["state"];
      
      if (state == true) {
        manualLightControl = true;
        manualLightState = true;
        digitalWrite(LED_PIN, HIGH);
        lastLedState = true;
        ledStartTime = millis();
      } else {
        manualLightControl = false;  // Chuyển về tự động khi tắt
        manualLightState = false;
        digitalWrite(LED_PIN, LOW);
        lastLedState = false;
      }
      
      sendDataToFirebase();
      Serial.println("[MCP] Đèn hiên: " + String(state ? "BẬT" : "TẮT"));
      return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Đèn hiên đã " + String(state ? "bật" : "tắt") + "\"}");
    }
  );
  
  // Tool 2: Điều khiển quạt trần
  mcpClient.registerTool(
    "control_ceiling_fan",
    "Bật hoặc tắt quạt trần",
    "{\"type\":\"object\",\"properties\":{\"state\":{\"type\":\"boolean\"}},\"required\":[\"state\"]}",
    [](const String& args) {
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      bool state = doc["state"];
      
      manualCeilingFanControl = state;
      ceilingFanOn = state;
      digitalWrite(FAN_INA, state ? HIGH : LOW);
      lastCeilingFanState = state;
      
      sendDataToFirebase();
      Serial.println("[MCP] Quạt trần: " + String(state ? "BẬT" : "TẮT"));
      return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Quạt trần đã " + String(state ? "bật" : "tắt") + "\"}");
    }
  );
  
  // Tool 3: Điều khiển quạt hút (quạt thông gió)
  mcpClient.registerTool(
    "control_fan",
    "Bật hoặc tắt quạt hút thông gió",
    "{\"type\":\"object\",\"properties\":{\"state\":{\"type\":\"boolean\"}},\"required\":[\"state\"]}",
    [](const String& args) {
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      bool state = doc["state"];
      
      if (!gasAlarm && !tempAlarm) {
        manualFanOn = state;
        manualFanControl = state;
        digitalWrite(RELAY_PIN, state ? LOW : HIGH);
        lastFanState = state;
        
        sendDataToFirebase();
        Serial.println("[MCP] Quạt hút: " + String(state ? "BẬT" : "TẮT"));
        return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Quạt hút đã " + String(state ? "bật" : "tắt") + "\"}");
      } else {
        Serial.println("[MCP] Quạt hút: Không thể điều khiển (đang ở chế độ cảnh báo)");
        return WebSocketMCP::ToolResponse("{\"success\":false,\"message\":\"Quạt hút đang ở chế độ cảnh báo, không thể điều khiển\"}");
      }
    }
  );
  
  // Tool 4: Điều khiển cửa sổ
  mcpClient.registerTool(
    "control_window",
    "Mở hoặc đóng cửa sổ",
    "{\"type\":\"object\",\"properties\":{\"state\":{\"type\":\"boolean\"}},\"required\":[\"state\"]}",
    [](const String& args) {
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      bool state = doc["state"];
      
      if (!gasAlarm) {
        manualServoOpen = state;
        lastServoState = state;
        
        // Dùng moveServoSlow để di chuyển mượt mà
        int targetAngle = state ? 90 : 0;
        if (currentWindowPosition != targetAngle) {
          moveServoSlow(servoWindow, currentWindowPosition, targetAngle, 20);
          currentWindowPosition = targetAngle;
        }
        
        sendDataToFirebase();
        Serial.println("[MCP] Cửa sổ: " + String(state ? "MỞ" : "ĐÓNG"));
        return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Cửa sổ đã " + String(state ? "mở" : "đóng") + "\"}");
      } else {
        Serial.println("[MCP] Cửa sổ: Không thể điều khiển (đang ở chế độ cảnh báo gas)");
        return WebSocketMCP::ToolResponse("{\"success\":false,\"message\":\"Cửa sổ đang ở chế độ cảnh báo gas, không thể điều khiển\"}");
      }
    }
  );
  
  // Tool 5: Điều khiển cây phơi quần áo (cửa mưa)
  mcpClient.registerTool(
    "control_rain_door",
    "Mở hoặc đóng cây phơi quần áo (cửa mưa)",
    "{\"type\":\"object\",\"properties\":{\"state\":{\"type\":\"boolean\"}},\"required\":[\"state\"]}",
    [](const String& args) {
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      bool state = doc["state"];
      
      manualRainControl = true;  // Bật chế độ thủ công
      
      if (state == true) {
        // Mở (0 độ)
        if (currentRainPosition != 0) {
          moveServoSlow(servoRain, currentRainPosition, 0, 20);
          currentRainPosition = 0;
        }
        lastRainControl = 0;
        Serial.println("[MCP] Cây phơi quần áo: MỞ");
      } else {
        // Đóng (90 độ)
        if (currentRainPosition != 90) {
          moveServoSlow(servoRain, currentRainPosition, 90, 20);
          currentRainPosition = 90;
        }
        lastRainControl = 1;
        Serial.println("[MCP] Cây phơi quần áo: ĐÓNG");
      }
      
      sendDataToFirebase();
      return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Cây phơi quần áo đã " + String(state ? "mở" : "đóng") + "\"}");
    }
  );
  
  // Tool 6: Điều khiển cửa cổng
  mcpClient.registerTool(
    "control_door",
    "Mở hoặc đóng cửa cổng",
    "{\"type\":\"object\",\"properties\":{\"action\":{\"type\":\"string\",\"enum\":[\"open\",\"close\"]}},\"required\":[\"action\"]}",
    [](const String& args) {
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      String action = doc["action"];
      
      if (action == "open") {
        // Bật chế độ thủ công
        manualDoorControl = true;
        
        digitalWrite(BUZZER_PIN, HIGH);
        delay(1000);
        digitalWrite(BUZZER_PIN, LOW);
        
        // Mở cửa
        moveServoSlow(servoDoor, currentDoorPosition, 90, 40);
        currentDoorPosition = 90;
        
        Serial.println("[MCP] Cửa cổng: MỞ (Thủ công - không tự đóng)");
        sendDataToFirebase();
        return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Cửa cổng đã mở (thủ công)\"}");
      } else if (action == "close") {
        // Đóng cửa
        moveServoSlow(servoDoor, currentDoorPosition, 180, 40);
        currentDoorPosition = 180;
      
        Serial.println("[MCP] Cửa cổng: ĐÓNG");
        sendDataToFirebase();
        return WebSocketMCP::ToolResponse("{\"success\":true,\"message\":\"Cửa cổng đã đóng\"}");
      }
      
      return WebSocketMCP::ToolResponse("{\"success\":false,\"message\":\"Lệnh không hợp lệ\"}");
    }
  );
  
  // Tool 7: Đọc nhiệt độ và/hoặc độ ẩm
  mcpClient.registerTool(
    "read_temperature",
    "Đọc nhiệt độ hoặc độ ẩm hoặc cả hai. Tham số 'type' có thể là 'temperature', 'humidity', 'both' hoặc không có (mặc định là 'both')",
    "{\"type\":\"object\",\"properties\":{\"type\":{\"type\":\"string\",\"enum\":[\"temperature\",\"humidity\",\"both\"]}}}",
    [](const String& args) {
      if (!dhtInitialized) {
        return WebSocketMCP::ToolResponse("{\"success\":false,\"message\":\"Cảm biến DHT22 chưa sẵn sàng\"}");
      }
      
      DynamicJsonDocument doc(256);
      deserializeJson(doc, args);
      
      String readType = "both"; // Mặc định đọc cả hai
      if (doc.containsKey("type")) {
        readType = doc["type"].as<String>();
      }
      
      float temp = 0;
      float humid = 0;
      bool needTemp = (readType == "temperature" || readType == "both");
      bool needHumid = (readType == "humidity" || readType == "both");
      
      // Đọc nhiệt độ nếu cần
      if (needTemp) {
        temp = dht.readTemperature();
        if (isnan(temp)) {
          temp = lastValidTemp;
        }
      }
      
      // Đọc độ ẩm nếu cần
      if (needHumid) {
        humid = dht.readHumidity();
        if (isnan(humid)) {
          humid = lastValidHumid;
        }
      }
      
      // Tạo response JSON
      String response = "{\"success\":true";
      if (needTemp) {
        response += ",\"temperature\":" + String(temp);
      }
      if (needHumid) {
        response += ",\"humidity\":" + String(humid);
      }
      response += "}";
      
      // In log
      if (readType == "temperature") {
        Serial.println("[MCP] Nhiệt độ: " + String(temp) + "°C");
      } else if (readType == "humidity") {
        Serial.println("[MCP] Độ ẩm: " + String(humid) + "%");
      } else {
        Serial.println("[MCP] Nhiệt độ: " + String(temp) + "°C, Độ ẩm: " + String(humid) + "%");
      }
      
      return WebSocketMCP::ToolResponse(response);
    }
  );
  
  Serial.println("[MCP] Đã đăng ký tất cả tools:");
  Serial.println("  - control_light: Bật/tắt đèn hiên");
  Serial.println("  - control_ceiling_fan: Bật/tắt quạt trần");
  Serial.println("  - control_fan: Bật/tắt quạt hút");
  Serial.println("  - control_window: Mở/đóng cửa sổ");
  Serial.println("  - control_rain_door: Mở/đóng cây phơi quần áo");
  Serial.println("  - control_door: Mở/đóng cửa cổng");
  Serial.println("  - read_temperature: Đọc nhiệt độ hoặc độ ẩm hoặc cả hai");
}
// ======================================================

// ==================== HÀM HỖ TRỢ =============================
void moveServoSlow(Servo &servo, int fromAngle, int toAngle, int stepDelay) {
  // Debug: In thông tin servo
  String servoName = "Unknown";
  if (&servo == &servoRain) servoName = "RAIN";
  else if (&servo == &servoDoor) servoName = "DOOR";
  else if (&servo == &servoWindow) servoName = "WINDOW";
  
  Serial.println("*** SERVO " + servoName + ": Moving from " + String(fromAngle) + " to " + String(toAngle) + " ***");
  
  if (fromAngle < toAngle) {
    for (int pos = fromAngle; pos <= toAngle; pos++) {
      servo.write(pos);
      delay(stepDelay);
    }
  } else {
    for (int pos = fromAngle; pos >= toAngle; pos--) {
      servo.write(pos);
      delay(stepDelay);
    }
  }
  
  Serial.println("*** SERVO " + servoName + ": Movement completed ***");
  
  // Cập nhật vị trí cửa nếu là servo cửa
  if (&servo == &servoDoor) {
    currentDoorPosition = toAngle;
    Serial.println("Door position updated to: " + String(currentDoorPosition));
  }
  
  // Cập nhật vị trí cửa sổ nếu là servo cửa sổ
  if (&servo == &servoWindow) {
    currentWindowPosition = toAngle;
    Serial.println("Window position updated to: " + String(currentWindowPosition));
  }
}
