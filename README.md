# Quét Đề PDF

Ứng dụng Android xử lý trên thiết bị. Chụp hoặc nhập 1–20 ảnh, căn mép giấy, soát thứ tự và xuất một PDF.

## Sử dụng

1. Chọn **Chọn nhiều ảnh** để nhập cả bộ cùng lúc, hoặc chọn **Chụp ảnh**. Có thể dùng cả hai trong cùng bộ đề. Nếu dùng trình chọn tệp, nhấn giữ ảnh đầu tiên để chọn thêm ảnh.
2. Sau khi nhập, app cân sáng theo từng vùng và mở bản xem đề. Vuốt ngang để lật trang và chọn **Chỉnh trang** để cắt mép, xoay, bật hoặc tắt làm rõ, hoặc thay ảnh. Có thể bật hoặc tắt làm rõ cho cả bộ trong danh sách trang.
3. Chọn trang trong lưới hoặc bấm **Xem đề A4** để mở lại bản xem. Ảnh tự căn giữa và vừa trang A4 dọc, giữ nguyên tỷ lệ. Giữ nút ↕ để kéo trang hoặc bấm nút này để chọn vị trí.
4. Chạm **Xuất PDF**, sau đó mở, lưu hoặc chia sẻ file. Bản nháp lưu trên thiết bị. Chọn **Xóa bộ đề** khi muốn bắt đầu lại.

## Build

Cần JDK 17, Android SDK Platform 35 và Build Tools 34.0.0. Đặt đường dẫn SDK bằng `ANDROID_HOME` hoặc để Android Studio tạo `local.properties`.

```powershell
.\gradlew.bat :app:assembleDebug :app:coreChecks :app:lintDebug
```

APK debug ở `app/build/outputs/apk/debug/app-debug.apk` và cài được trên Android 9 trở lên. Chạy các trường hợp trong [bản thiết kế](docs/android-scan-to-pdf-design.md) trên thiết bị thật để đo thời gian và đối chiếu độ rõ của đề.
