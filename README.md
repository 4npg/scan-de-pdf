# Quét Đề PDF

Ứng dụng Android xử lý trên thiết bị. Chụp hoặc nhập 1–20 ảnh, căn mép giấy, soát thứ tự và xuất một PDF.

## Sử dụng

1. Chọn **Chọn nhiều ảnh** để nhập cả bộ cùng lúc, hoặc chọn **Chụp ảnh**. Có thể dùng cả hai trong cùng bộ đề. Nếu dùng trình chọn tệp, nhấn giữ ảnh đầu tiên để chọn thêm ảnh.
2. Chạm vào một trang để chỉnh khung cắt, xoay, phóng to hoặc thay ảnh. Giữ nút ↕ để kéo trang. Chạm nút ↕ để chọn trực tiếp vị trí.
3. Chạm **Xem đề A4** để lật qua từng trang trước khi xuất. Ảnh tự căn giữa và vừa trang A4 dọc, giữ nguyên tỷ lệ.
4. Chạm **Xuất PDF**, sau đó mở, lưu hoặc chia sẻ file. Bản nháp lưu trên thiết bị. Chọn **Xóa bộ đề** khi muốn bắt đầu lại.

## Build

Cần JDK 17, Android SDK Platform 35 và Build Tools 34.0.0. Đặt đường dẫn SDK bằng `ANDROID_HOME` hoặc để Android Studio tạo `local.properties`.

```powershell
.\gradlew.bat :app:assembleDebug :app:coreChecks :app:lintDebug
```

APK debug ở `app/build/outputs/apk/debug/app-debug.apk` và cài được trên Android 9 trở lên. Chạy các trường hợp trong [bản thiết kế](docs/android-scan-to-pdf-design.md) trên thiết bị thật để đo thời gian và đối chiếu độ rõ của đề.
